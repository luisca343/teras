package es.boffmedia.teras.client.roads;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static es.boffmedia.teras.client.roads.RoadNavigator.*;

/**
 * Directional causes as Wingull Roads publishes them (causes[] per link, AB = travel from the a end to the b end),
 * and the legacy closed flag that stands for both directions when causes are absent.
 * Network: A(0,0) -- link 0 (100 blocks) -- B(100,0) -- link 1 (50 blocks) -- C(100,50); detour A -- link 2 (300) -- C.
 */
class RoadNavigatorCausesTest {
    private final Cell a = new Cell(0,0), b = new Cell(100,0), c = new Cell(100,50);
    private static final int[] AB_PATH = {0,0,100,0};
    private static final int[] BC_PATH = {100,0,100,50};
    private static final int[] DETOUR = {0,0,0,150,100,150,100,50};
    private static final String SEGMENT = "100,0/w>100,50/s";
    private static final String ACCESS_B = "100,0/w";

    private MapData network(Link bc) {
        return new MapData("v1", List.of(new Node(a,"A","",""), new Node(b,"B","",""), new Node(c,"C","","")),
            List.of(new Link(0,1,100,false,false,AB_PATH), bc, new Link(0,2,300,false,false,DETOUR)));
    }
    private static Cause cause(String key, String direction) {
        return new Cause(key, "cause:" + direction, "work", direction, "Firme");
    }

    @Test void openLinkIsTheBaseline() {
        assertEquals(150, new RoadNavigator(network(new Link(1,2,50,false,false,BC_PATH)), c).guide(0,0).remaining());
    }

    @Test void oneDirectionClosureRoutesTheOtherWay() {
        // AB refuses B to C, so the trip from A goes round by the detour instead of through B.
        var closedAb = new Link(1,2,50,true,false,BC_PATH,List.of(cause(SEGMENT,"AB")));
        var guide = new RoadNavigator(network(closedAb), c).guide(0,0);
        assertEquals(300, guide.remaining());
        assertEquals(State.READY, guide.state());
        // The same link is still walkable from C to B: BA is open, so the trip back to A goes through B.
        assertEquals(125, new RoadNavigator(network(closedAb), a).guide(100,25).remaining());
        assertEquals(State.READY, new RoadNavigator(network(closedAb), a).guide(100,25).state());
    }

    @Test void bothDirectionClosureRefusesBothWays() {
        var closedBoth = new Link(1,2,50,true,false,BC_PATH,List.of(cause(SEGMENT,"both")));
        assertEquals(300, new RoadNavigator(network(closedBoth), c).guide(0,0).remaining());
        assertEquals(State.CLOSED, new RoadNavigator(network(closedBoth), a).guide(100,25).state());
    }

    @Test void accessCauseClosesBothDirections() {
        // An access cause on B's end blocks the link whatever its direction field says.
        var access = new Link(1,2,50,true,false,BC_PATH,List.of(new Cause(ACCESS_B,"cause:p","work","both","")));
        assertEquals(State.CLOSED, new RoadNavigator(network(access), a).guide(100,25).state());
        assertEquals(300, new RoadNavigator(network(access), c).guide(0,0).remaining());
    }

    @Test void pointOnOneWayClosedLinkKeepsItsDirections() {
        // The split halves keep AB: B to the point is refused, C to the point is open, so the trip comes in from C.
        var closedAb = new Link(1,2,50,true,false,BC_PATH,List.of(cause(SEGMENT,"AB")));
        var point = RoadNavigator.atPoint(network(closedAb), 100, 25);
        assertEquals(325, point.guide(0,0).remaining());
    }

    @Test void legacyJsonWithoutCausesIsClosedBothWays() {
        String json = """
            {"version":"legacy-1","nodes":[
              {"cell":{"x":0,"z":0},"label":"A"},
              {"cell":{"x":100,"z":0},"label":"B"},
              {"cell":{"x":100,"z":50},"label":"C"}],
             "links":[
              {"a":0,"b":1,"length":100,"closed":false,"broken":false,"path":[0,0,100,0]},
              {"a":1,"b":2,"length":50,"closed":true,"broken":false,"path":[100,0,100,50]},
              {"a":0,"b":2,"length":300,"closed":false,"broken":false,"path":[0,0,0,150,100,150,100,50]}]}
            """;
        MapData legacy = new Gson().fromJson(json, MapData.class);
        assertNull(legacy.links().get(1).causes());
        assertEquals(300, new RoadNavigator(legacy, c).guide(0,0).remaining());
        assertEquals(State.CLOSED, new RoadNavigator(legacy, a).guide(100,25).state());
    }

    @Test void publishedJsonWithCausesIsReadDirectionally() {
        String json = """
            {"version":"v2","nodes":[
              {"cell":{"x":0,"z":0},"label":"A"},
              {"cell":{"x":100,"z":0},"label":"B"},
              {"cell":{"x":100,"z":50},"label":"C"}],
             "links":[
              {"a":0,"b":1,"length":100,"closed":false,"broken":false,"path":[0,0,100,0],"causes":[]},
              {"a":1,"b":2,"length":50,"closed":true,"broken":false,"path":[100,0,100,50],
               "causes":[{"key":"100,0/w>100,50/s","id":"cause:1","kind":"work","direction":"AB","reason":"Firme"}]},
              {"a":0,"b":2,"length":300,"closed":false,"broken":false,"path":[0,0,0,150,100,150,100,50],"causes":[]}],
             "revision":4}
            """;
        MapData published = new Gson().fromJson(json, MapData.class);
        assertEquals(1, published.links().get(1).causes().size());
        assertEquals(300, new RoadNavigator(published, c).guide(0,0).remaining());
        assertEquals(125, new RoadNavigator(published, a).guide(100,25).remaining());
    }
}
