package es.boffmedia.teras.gobierno;

import es.boffmedia.teras.plot.model.PlotTransaction;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuctionCloserTest {

    private static final UUID WINNER = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");
    private static final String BASE = "http://api/smartrotom/gobierno/urbanismo/subastas";

    /** Canned API: list answers by status, settle answers by auction id. */
    private static final class FakeApi implements AuctionCloser.Api {
        String live = list();
        String closed = list();
        final java.util.Map<String, String> settle = new java.util.HashMap<>();
        final List<String> posts = new ArrayList<>();

        @Override
        public String get(String url) {
            if (url.contains("status=live")) return live;
            if (url.contains("status=closed")) return closed;
            return null;
        }

        @Override
        public String post(String url, String jsonBody) {
            posts.add(url + " " + jsonBody);
            return settle.get(url);
        }
    }

    private static final class Applied {
        final List<String> calls = new ArrayList<>();
        AuctionCloser.Applied result = AuctionCloser.Applied.CHANGED;

        AuctionCloser.Applied apply(String region, UUID owner, PlotTransaction.Kind kind, long price) {
            calls.add(region + ":" + owner + ":" + kind + ":" + price);
            return result;
        }
    }

    private static AuctionCloser closer(FakeApi api, Applied applied) {
        return new AuctionCloser(api, "http://api", applied::apply, () -> NOW);
    }

    private static final String SETTLE_TRUE = "{\"success\":true,\"statusCode\":201,\"data\":{\"status\":\"closed\","
            + "\"winnerUuid\":\"" + WINNER + "\",\"regionId\":\"plot_1\",\"amount\":5500,\"transfer\":true,"
            + "\"alreadySettled\":true}}";

    private static String item(int id, String endsAt, String updatedAt) {
        return "{\"id\":" + id + ",\"endsAt\":\"" + endsAt + "\",\"updatedAt\":\"" + updatedAt + "\"}";
    }

    private static String list(String... items) {
        return "{\"success\":true,\"statusCode\":200,\"data\":{\"items\":[" + String.join(",", items)
                + "],\"total\":" + items.length + ",\"page\":1,\"pageSize\":100}}";
    }

    @Test
    void parsesASettleResponse() {
        var s = AuctionCloser.parseSettle("{\"status\":\"closed\",\"winnerUuid\":\"" + WINNER
                + "\",\"regionId\":\"plot_1\",\"amount\":5500,\"transfer\":true,\"alreadySettled\":false}");
        assertNotNull(s);
        assertEquals("closed", s.status());
        assertEquals(WINNER, s.winner());
        assertEquals("plot_1", s.regionId());
        assertEquals(5500, s.amount());
        assertTrue(s.transfer());
        assertFalse(s.alreadySettled());
    }

    @Test
    void parsesNullWinnerAndRejectsGarbage() {
        var s = AuctionCloser.parseSettle("{\"status\":\"closed\",\"winnerUuid\":null,\"regionId\":\"p\","
                + "\"amount\":0,\"transfer\":true,\"alreadySettled\":true}");
        assertNotNull(s);
        assertNull(s.winner());
        assertTrue(s.alreadySettled());
        assertNull(AuctionCloser.parseSettle(null));
        assertNull(AuctionCloser.parseSettle("not json"));
        assertNull(AuctionCloser.parseSettle("{\"status\":\"closed\"}"));
        assertNull(AuctionCloser.parseSettle("{\"status\":\"closed\",\"transfer\":true,\"winnerUuid\":\"bad\"}"));
    }

    @Test
    void settlesOnlyDueLiveAuctionsWithNoServerField() {
        FakeApi api = new FakeApi();
        api.live = list(item(1, "2026-12-14T11:00:00Z", "2026-12-14T10:00:00Z"),
                item(2, "2026-12-14T13:00:00Z", "2026-12-14T10:00:00Z"));
        api.settle.put(BASE + "/1/settle", "{\"status\":\"closed\",\"winnerUuid\":\"" + WINNER
                + "\",\"regionId\":\"plot_1\",\"amount\":5500,\"transfer\":true,\"alreadySettled\":false}");
        Applied applied = new Applied();
        assertTrue(closer(api, applied).tick());
        assertEquals(List.of(BASE + "/1/settle {}"), api.posts);
        assertEquals(List.of("plot_1:" + WINNER + ":PURCHASE:5500"), applied.calls);
    }

    @Test
    void skipsTransferFalse() {
        FakeApi api = new FakeApi();
        api.live = list(item(1, "2026-12-14T11:00:00Z", "2026-12-14T10:00:00Z"));
        api.settle.put(BASE + "/1/settle", "{\"status\":\"closed\",\"winnerUuid\":null,\"regionId\":\"plot_1\","
                + "\"amount\":0,\"transfer\":false,\"alreadySettled\":true}");
        Applied applied = new Applied();
        assertTrue(closer(api, applied).tick());
        assertEquals(1, api.posts.size());
        assertTrue(applied.calls.isEmpty());
    }

    @Test
    void transferTrueWithoutWinnerVacatesThePlot() {
        FakeApi api = new FakeApi();
        api.live = list(item(1, "2026-12-14T11:00:00Z", "2026-12-14T10:00:00Z"));
        api.settle.put(BASE + "/1/settle", "{\"status\":\"closed\",\"winnerUuid\":null,\"regionId\":\"plot_1\","
                + "\"amount\":0,\"transfer\":true,\"alreadySettled\":false}");
        Applied applied = new Applied();
        closer(api, applied).tick();
        assertEquals(List.of("plot_1:null:REVOKE:0"), applied.calls);
    }

    @Test
    void failedHandOverIsRetriedNextTickWithoutResettling() {
        FakeApi api = new FakeApi();
        api.live = list(item(1, "2026-12-14T11:00:00Z", "2026-12-14T10:00:00Z"));
        api.settle.put(BASE + "/1/settle", "{\"status\":\"closed\",\"winnerUuid\":\"" + WINNER
                + "\",\"regionId\":\"plot_1\",\"amount\":5500,\"transfer\":true,\"alreadySettled\":false}");
        Applied applied = new Applied();
        applied.result = AuctionCloser.Applied.UNAVAILABLE;
        AuctionCloser closer = closer(api, applied);
        closer.tick();
        api.live = list();
        applied.result = AuctionCloser.Applied.CHANGED;
        closer.tick();
        assertEquals(2, applied.calls.size());
        assertEquals(applied.calls.get(0), applied.calls.get(1));
        closer.tick();
        assertEquals(2, applied.calls.size(), "applied once it succeeded");
    }

    @Test
    void reconcileOnlyTouchesAuctionsClosedInTheLastSevenDays() {
        FakeApi api = new FakeApi();
        api.closed = list(item(1, "2026-12-13T11:00:00Z", "2026-12-13T11:05:00Z"),
                item(2, "2026-11-01T11:00:00Z", "2026-11-01T11:05:00Z"));
        api.settle.put(BASE + "/1/settle", "{\"status\":\"closed\",\"winnerUuid\":\"" + WINNER
                + "\",\"regionId\":\"plot_1\",\"amount\":5500,\"transfer\":true,\"alreadySettled\":true}");
        Applied applied = new Applied();
        assertTrue(closer(api, applied).reconcile());
        assertEquals(List.of(BASE + "/1/settle {}"), api.posts);
        assertEquals(1, applied.calls.size());
    }

    @Test
    void unreadableListMakesTheCycleReportFailure() {
        FakeApi api = new FakeApi();
        api.live = null;
        assertFalse(closer(api, new Applied()).tick());
    }

    @Test
    void readsTheBareListShapeToo() {
        FakeApi api = new FakeApi();
        api.live = "{\"items\":[" + item(1, "2026-12-14T11:00:00Z", "2026-12-14T10:00:00Z") + "],\"total\":1}";
        api.settle.put(BASE + "/1/settle", "{\"status\":\"closed\",\"winnerUuid\":null,\"regionId\":\"p\","
                + "\"amount\":0,\"transfer\":false,\"alreadySettled\":true}");
        assertTrue(closer(api, new Applied()).tick());
        assertEquals(1, api.posts.size());
    }

    @Test
    void envelopedSettleAnswerIsApplied() {
        FakeApi api = new FakeApi();
        api.live = list(item(1, "2026-12-14T11:00:00Z", "2026-12-14T10:00:00Z"));
        api.settle.put(BASE + "/1/settle", SETTLE_TRUE);
        Applied applied = new Applied();
        closer(api, applied).tick();
        assertEquals(List.of("plot_1:" + WINNER + ":PURCHASE:5500"), applied.calls);
    }

    @Test
    void periodicReconcileRunsEveryTenMinutesOverTheLast24Hours() {
        FakeApi api = new FakeApi();
        api.closed = list(item(1, "2026-12-14T08:00:00Z", "2026-12-14T08:05:00Z"),
                item(2, "2026-12-12T11:00:00Z", "2026-12-12T11:05:00Z"));
        api.settle.put(BASE + "/1/settle", SETTLE_TRUE);
        Applied applied = new Applied();
        Instant[] now = {NOW};
        AuctionCloser c = new AuctionCloser(api, "http://api", applied::apply, () -> now[0]);
        assertTrue(c.periodicReconcile());
        assertEquals(List.of(BASE + "/1/settle {}"), api.posts, "only the auction closed within 24 h");
        now[0] = NOW.plusSeconds(9 * 60);
        c.periodicReconcile();
        assertEquals(1, api.posts.size(), "not before 10 minutes");
        now[0] = NOW.plusSeconds(10 * 60);
        c.periodicReconcile();
        assertEquals(2, api.posts.size());
    }

    @Test
    void reconcileSkipsWhenAnInGameChangeIsNewerThanTheClose() {
        FakeApi api = new FakeApi();
        api.closed = list(item(1, "2026-12-14T08:00:00Z", "2026-12-14T08:05:00Z"));
        api.settle.put(BASE + "/1/settle", SETTLE_TRUE);
        Applied applied = new Applied();
        long close = Instant.parse("2026-12-14T08:05:00Z").toEpochMilli();
        AuctionCloser c = new AuctionCloser(api, "http://api", applied::apply, () -> NOW, r -> close + 1);
        assertTrue(c.reconcile());
        assertEquals(1, api.posts.size());
        assertTrue(applied.calls.isEmpty(), "later in-game change is left alone");
    }

    @Test
    void reconcileAppliesWhenThePlotLastChangedBeforeTheClose() {
        FakeApi api = new FakeApi();
        api.closed = list(item(1, "2026-12-14T08:00:00Z", "2026-12-14T08:05:00Z"));
        api.settle.put(BASE + "/1/settle", SETTLE_TRUE);
        Applied applied = new Applied();
        long close = Instant.parse("2026-12-14T08:05:00Z").toEpochMilli();
        AuctionCloser c = new AuctionCloser(api, "http://api", applied::apply, () -> NOW, r -> close - 1);
        assertTrue(c.reconcile());
        assertEquals(1, applied.calls.size());
    }

    @Test
    void dueSettleIgnoresTheInGameChangeGuard() {
        FakeApi api = new FakeApi();
        api.live = list(item(1, "2026-12-14T11:00:00Z", "2026-12-14T10:00:00Z"));
        api.settle.put(BASE + "/1/settle", SETTLE_TRUE);
        Applied applied = new Applied();
        AuctionCloser c = new AuctionCloser(api, "http://api", applied::apply, () -> NOW, r -> Long.MAX_VALUE);
        c.tick();
        assertEquals(1, applied.calls.size());
    }
}
