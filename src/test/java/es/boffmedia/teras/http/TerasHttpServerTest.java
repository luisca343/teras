package es.boffmedia.teras.http;

import es.boffmedia.teras.gobierno.AuctionCloser;
import es.boffmedia.teras.plot.PlotStore;
import es.boffmedia.teras.plot.model.PlotOwnership;
import es.boffmedia.teras.plot.model.PlotTransaction;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the HTTP API's routing and auth primitives. These are the security-critical parts — an
 * over-permissive path parse or a sloppy bearer check would expose player data — and they need no
 * Minecraft runtime, so they run in plain JUnit.
 */
class TerasHttpServerTest {

    private static final String UUID_STR = "069a79f4-44e9-4726-a5be-fca90e38aaf5";

    // ---- parseUuidFromPath ----

    @Test
    void parsesAValidQuestsUserPath() {
        assertEquals(UUID.fromString(UUID_STR),
                TerasHttpServer.parseUuidFromPath("/quests/user/" + UUID_STR));
    }

    @Test
    void rejectsMalformedUuid() {
        assertNull(TerasHttpServer.parseUuidFromPath("/quests/user/not-a-uuid"));
        assertNull(TerasHttpServer.parseUuidFromPath("/quests/user/123"));
    }

    @Test
    void rejectsMissingUuid() {
        assertNull(TerasHttpServer.parseUuidFromPath("/quests/user/"));
        assertNull(TerasHttpServer.parseUuidFromPath("/quests/user"));
    }

    @Test
    void rejectsExtraPathSegments() {
        // /quests/user/{uuid}/admin must not be read as a bare uuid.
        assertNull(TerasHttpServer.parseUuidFromPath("/quests/user/" + UUID_STR + "/extra"));
        assertNull(TerasHttpServer.parseUuidFromPath("/quests/user/" + UUID_STR + "/"));
    }

    @Test
    void rejectsForeignPaths() {
        assertNull(TerasHttpServer.parseUuidFromPath("/other/" + UUID_STR));
        assertNull(TerasHttpServer.parseUuidFromPath("/"));
        assertNull(TerasHttpServer.parseUuidFromPath(null));
    }

    @Test
    void doesNotTraverseOutOfItsPrefix() {
        // A traversal attempt is not a uuid, so it can never reach the handler body.
        assertNull(TerasHttpServer.parseUuidFromPath("/quests/user/../../etc/passwd"));
    }

    // ---- isTokenValid ----

    @Test
    void acceptsTheExactBearerToken() {
        assertTrue(TerasHttpServer.isTokenValid("Bearer s3cret", "s3cret"));
    }

    @Test
    void rejectsWrongOrTruncatedTokens() {
        assertFalse(TerasHttpServer.isTokenValid("Bearer wrong", "s3cret"));
        assertFalse(TerasHttpServer.isTokenValid("Bearer s3cre", "s3cret"));
        assertFalse(TerasHttpServer.isTokenValid("Bearer s3crets", "s3cret"));
    }

    @Test
    void rejectsMissingOrMalformedHeader() {
        assertFalse(TerasHttpServer.isTokenValid(null, "s3cret"));
        assertFalse(TerasHttpServer.isTokenValid("", "s3cret"));
        assertFalse(TerasHttpServer.isTokenValid("s3cret", "s3cret"), "must require the Bearer scheme");
        assertFalse(TerasHttpServer.isTokenValid("Basic s3cret", "s3cret"));
    }

    @Test
    void isCaseSensitiveOnTheToken() {
        assertFalse(TerasHttpServer.isTokenValid("Bearer S3CRET", "s3cret"));
    }

    @Test
    void blankConfiguredTokenMeansNoAuth() {
        // Deliberate, and the one place this API is fail-OPEN. Wungill's WINGULL_API was
        // unauthenticated and the SmartRotom backend still sends no Authorization header, so requiring
        // a token by default would 401 the entire live pipeline. Blank token => everything passes;
        // TerasHttpServer logs a warning at startup, louder if the bind is public.
        assertTrue(TerasHttpServer.isTokenValid(null, ""));
        assertTrue(TerasHttpServer.isTokenValid("Bearer anything", ""));
        assertTrue(TerasHttpServer.isTokenValid(null, "   "));
        assertTrue(TerasHttpServer.isTokenValid(null, null));
    }

    @Test
    void aConfiguredTokenIsEnforced() {
        // ...and the moment a token IS set, the door shuts — including for callers sending nothing.
        assertFalse(TerasHttpServer.isTokenValid(null, "s3cret"));
        assertTrue(TerasHttpServer.isTokenValid("Bearer s3cret", "s3cret"));
    }

    // ---- applyTeamUpdate ----

    private static final class FakeTeams implements TerasHttpServer.TeamOps {
        String calls = "";
        boolean result = true;

        @Override public boolean clear(String team, int slot) {
            calls += "clear:" + team + ":" + slot;
            return result;
        }

        @Override public boolean update(String team, int slot, int box, int src) {
            calls += "update:" + team + ":" + slot + ":" + box + ":" + src;
            return result;
        }
    }

    private static com.google.gson.JsonObject json(String raw) {
        return com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
    }

    @Test
    void nullPokemonClearsTheSlot() throws Exception {
        FakeTeams teams = new FakeTeams();
        int status = TerasHttpServer.applyTeamUpdate(teams,
                json("{\"name\":\"a\",\"teamSlot\":2,\"pokemon\":null}"));
        assertEquals(200, status);
        assertEquals("clear:a:2", teams.calls);
    }

    @Test
    void missingPokemonIsA400AndTouchesNothing() throws Exception {
        FakeTeams teams = new FakeTeams();
        int status = TerasHttpServer.applyTeamUpdate(teams,
                json("{\"name\":\"a\",\"teamSlot\":2}"));
        assertEquals(400, status);
        assertEquals("", teams.calls);
    }

    @Test
    void objectPokemonStillSaves() throws Exception {
        FakeTeams teams = new FakeTeams();
        int status = TerasHttpServer.applyTeamUpdate(teams,
                json("{\"teamSlot\":0,\"pokemon\":{\"box\":-1,\"slot\":3}}"));
        assertEquals(200, status);
        assertEquals("update:battleteam:0:-1:3", teams.calls);
    }

    @Test
    void clearingWhereNothingExistsIsA409() throws Exception {
        FakeTeams teams = new FakeTeams();
        teams.result = false;
        assertEquals(409, TerasHttpServer.applyTeamUpdate(teams,
                json("{\"name\":\"a\",\"teamSlot\":2,\"pokemon\":null}")));
    }

    // ---- POST /plotOwner ----

    private static final UUID OWNER_A = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
    private static final UUID OWNER_B = UUID.fromString("11111111-2222-3333-4444-555555555555");

    /** An in-memory plot store with one plot, "plot_1", owned by OWNER_A. */
    private static final class FakePlots implements AuctionCloser.PlotOwners {
        boolean available = true;
        UUID owner = OWNER_A;
        String lastCall = "";

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public PlotOwnership get(String regionName) {
            return "plot_1".equals(regionName)
                    ? new PlotOwnership("plot_1", "minecraft:overworld", owner, 1L, null, null) : null;
        }

        @Override
        public PlotStore.Result set(String regionName, String dimension, UUID newOwner,
                                    PlotTransaction.Kind kind, UUID seller, long price) {
            lastCall = regionName + ":" + dimension + ":" + newOwner + ":" + kind + ":" + seller + ":" + price;
            owner = newOwner;
            return PlotStore.Result.CHANGED;
        }
    }

    private static TerasHttpServer.PlotOwnerReply plotOwner(FakePlots plots, String body) {
        return TerasHttpServer.applyPlotOwner(json(body), (region, owner, kind, price) ->
                AuctionCloser.applyOwner(plots, region, owner, kind, price));
    }

    @Test
    void plotOwnerUnknownRegionIs404() {
        FakePlots plots = new FakePlots();
        var reply = plotOwner(plots,
                "{\"regionId\":\"nope\",\"ownerUuid\":\"" + OWNER_B + "\",\"kind\":\"auction\",\"price\":100}");
        assertEquals(404, reply.status());
        assertEquals("", plots.lastCall);
    }

    @Test
    void plotOwnerSameOwnerIs200ChangedFalseAndWritesNothing() {
        FakePlots plots = new FakePlots();
        var reply = plotOwner(plots,
                "{\"regionId\":\"plot_1\",\"ownerUuid\":\"" + OWNER_A + "\",\"kind\":\"auction\",\"price\":100}");
        assertEquals(200, reply.status());
        assertFalse(reply.changed());
        assertEquals("", plots.lastCall);
    }

    @Test
    void plotOwnerSetsTheOwnerWithPreviousOwnerAsSellerAndPrice() {
        FakePlots plots = new FakePlots();
        var reply = plotOwner(plots,
                "{\"regionId\":\"plot_1\",\"ownerUuid\":\"" + OWNER_B + "\",\"kind\":\"auction\",\"price\":5500}");
        assertEquals(200, reply.status());
        assertTrue(reply.changed());
        assertEquals("plot_1:minecraft:overworld:" + OWNER_B + ":PURCHASE:" + OWNER_A + ":5500", plots.lastCall);
    }

    @Test
    void plotOwnerRevokeClearsTheOwner() {
        FakePlots plots = new FakePlots();
        var reply = plotOwner(plots, "{\"regionId\":\"plot_1\",\"ownerUuid\":null,\"kind\":\"revoke\",\"price\":0}");
        assertEquals(200, reply.status());
        assertTrue(reply.changed());
        assertEquals("plot_1:minecraft:overworld:null:REVOKE:" + OWNER_A + ":0", plots.lastCall);
    }

    @Test
    void plotOwnerStoreUnavailableIs503() {
        FakePlots plots = new FakePlots();
        plots.available = false;
        var reply = plotOwner(plots,
                "{\"regionId\":\"plot_1\",\"ownerUuid\":\"" + OWNER_B + "\",\"kind\":\"grant\",\"price\":0}");
        assertEquals(503, reply.status());
    }

    @Test
    void plotOwnerRejectsBadBodies() {
        FakePlots plots = new FakePlots();
        assertThrows(JsonBody.BadRequest.class, () -> plotOwner(plots, "{\"kind\":\"auction\"}"));
        assertThrows(JsonBody.BadRequest.class, () -> plotOwner(plots,
                "{\"regionId\":\"plot_1\",\"ownerUuid\":\"x\",\"kind\":\"auction\"}"));
        assertThrows(JsonBody.BadRequest.class, () -> plotOwner(plots,
                "{\"regionId\":\"plot_1\",\"ownerUuid\":null,\"kind\":\"sell\"}"));
        assertThrows(JsonBody.BadRequest.class, () -> plotOwner(plots,
                "{\"regionId\":\"plot_1\",\"ownerUuid\":null,\"kind\":\"grant\"}"));
    }
}
