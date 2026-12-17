package es.boffmedia.teras.client.roads;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static es.boffmedia.teras.client.roads.RoadNavigator.*;

/** RED-01, RED-03, GPS-02 and D1/D2 on the shared Wingull Roads test network (examples/red-ensayo.md in Roads). */
class RoadNetworkFixtureTest {
    static final String SHA256 = "80f5fbe8b559a7de5ab0487f769e9772b919b0d820adf737f739e0dc0ad6c5c0";
    static final String text = load();
    static final JsonObject fixture = JsonParser.parseString(text).getAsJsonObject();

    static String load() {
        try (InputStream in = RoadNetworkFixtureTest.class.getResourceAsStream("/roads/red-ensayo.json")) {
            return new String(Objects.requireNonNull(in).readAllBytes(), StandardCharsets.UTF_8).replace("\r\n","\n");
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    static Cell cell(JsonElement n) {
        var c = n.getAsJsonObject().getAsJsonObject("cell");
        return new Cell(c.get("x").getAsInt(), c.get("z").getAsInt());
    }
    static Set<Integer> ids(JsonObject o, String key) {
        var out = new HashSet<Integer>();
        if (o.has(key)) for (var e : o.getAsJsonArray(key)) out.add(e.getAsInt());
        return out;
    }
    // The isolated node is appended last, after the five nodes Roads projects.
    static MapData map(boolean pub, Set<Integer> closed, Set<Integer> broken) {
        var nodes = new ArrayList<Node>();
        var source = new ArrayList<JsonElement>();
        (pub ? fixture.getAsJsonArray("publicNodes") : fixture.getAsJsonObject("view").getAsJsonArray("nodes")).forEach(source::add);
        source.add(fixture.get("isolated"));
        for (var n : source) {
            var o = n.getAsJsonObject();
            nodes.add(new Node(cell(n), o.get("label").getAsString(), o.get("code").getAsString(), o.get("group").getAsString(),
                    o.get("junctionType").getAsString()));
        }
        var links = new ArrayList<Link>();
        var raw = fixture.getAsJsonObject("view").getAsJsonArray("links");
        for (int i = 0; i < raw.size(); i++) {
            var o = raw.get(i).getAsJsonObject();
            int[] path = new Gson().fromJson(o.get("path"), int[].class);
            links.add(new Link(o.get("a").getAsInt(), o.get("b").getAsInt(), o.get("length").getAsInt(),
                    closed.contains(i), broken.contains(i), path));
        }
        return new MapData("ensayo-1", nodes, links);
    }
    static int node(JsonElement ref) { return ref.isJsonPrimitive() && ref.getAsJsonPrimitive().isNumber() ? ref.getAsInt() : 5; }

    @Test void copyMatchesRoads() throws Exception {
        var hex = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        assertEquals(SHA256, hex, "Copy examples/red-ensayo.json from Wingull Roads again");
        assertEquals(2, fixture.get("fixtureVersion").getAsInt());
    }

    // P0.1 and RED-03: the operator and the player get the same cost and the same absence of route.
    @Test void tripsCostTheSameForOperatorAndPlayer() {
        for (boolean pub : new boolean[]{false, true})
            for (var s : fixture.getAsJsonArray("states")) {
                var state = s.getAsJsonObject();
                var map = map(pub, ids(state,"closed"), ids(state,"broken"));
                for (var t : state.getAsJsonArray("trips")) {
                    var trip = t.getAsJsonObject();
                    int from = node(trip.get("from")), to = node(trip.get("to"));
                    Cell origin = map.nodes().get(from).cell();
                    var guide = new RoadNavigator(map, map.nodes().get(to).cell()).guide(origin.x(), origin.z());
                    int expected = trip.get("distance").isJsonNull() ? -1 : trip.get("distance").getAsInt();
                    String where = (pub ? "public " : "admin ") + state.get("id") + " " + trip;
                    assertEquals(expected, guide.remaining(), where);
                    if (expected == 0) assertEquals("Has llegado", guide.instruction(), where);
                }
            }
    }

    // GPS-02 and D1: physical exits in the order of circulation, a closed or distant broken exit still counts,
    // and the player hears the same instruction as the operator.
    @Test void roundaboutExitsAreTheSameForOperatorAndPlayer() {
        for (boolean pub : new boolean[]{false, true})
            for (var c : fixture.getAsJsonObject("roundabout").getAsJsonArray("cases")) {
                var o = c.getAsJsonObject();
                var guide = guide(map(pub, ids(o,"closed"), ids(o,"broken")), o);
                String where = (pub ? "public " : "admin ") + o.get("id").getAsString();
                assertEquals(o.get("say").getAsString(), guide.instruction(), where);
                assertEquals(o.get("detail").getAsString(), guide.detail(), where);
                assertEquals(o.get("remaining").getAsInt(), guide.remaining(), where);
            }
    }

    // A server without junctionType: the operator still has the "circle" group, a player has nothing reliable.
    @Test void olderServerFallsBackToTheCircleGroupOrToNoExitNumber() {
        var compat = fixture.getAsJsonObject("roundabout").getAsJsonObject("compat").getAsJsonObject("villaWithoutData");
        var operator = guide(withoutJunctionType(map(false, Set.of(), Set.of())), compat);
        assertEquals("Rotonda · 2ª salida en 27 m", operator.instruction());
        var player = guide(withoutJunctionType(map(true, Set.of(), Set.of())), compat);
        assertEquals(compat.get("say").getAsString(), player.instruction());
        assertEquals(compat.get("detail").getAsString(), player.detail());
        assertEquals(compat.get("remaining").getAsInt(), player.remaining());
    }

    static Guide guide(MapData map, JsonObject o) {
        var at = o.getAsJsonArray("at");
        return new RoadNavigator(map, map.nodes().get(o.get("to").getAsInt()).cell()).guide(at.get(0).getAsInt(), at.get(1).getAsInt());
    }
    static MapData withoutJunctionType(MapData map) {
        return new MapData(map.version(), map.nodes().stream().map(n -> new Node(n.cell(), n.label(), n.code(), n.group())).toList(), map.links());
    }
}
