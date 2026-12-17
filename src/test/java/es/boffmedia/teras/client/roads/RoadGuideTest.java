package es.boffmedia.teras.client.roads;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static es.boffmedia.teras.client.roads.RoadNavigator.*;
import static org.junit.jupiter.api.Assertions.*;

/** Semantic guide fields over the red-ensayo fixture: maneuver, exit, distances, closed and point targets. */
class RoadGuideTest {
    private static final Cell SUR = new Cell(0, 40), VILLA = new Cell(0, -60);

    @Test void surToVillaTakesTheSecondRoundaboutExit() {
        var map = RoadNetworkFixtureTest.map(false, Set.of(), Set.of());
        Guide g = new RoadNavigator(map, VILLA).guide(SUR.x(), SUR.z());
        assertEquals(State.READY, g.state());
        assertEquals(Maneuver.ROUNDABOUT, g.maneuver());
        assertEquals(2, g.exit());
        assertEquals(27, g.distance(), "40 m to the roundabout, less the 13 m approach");
        assertEquals(100, g.remaining());
        assertEquals("Villa", g.toward());
        assertEquals("Rotonda · 2ª salida en 27 m", g.instruction(), "Spanish text kept for RoadPhone");
    }

    @Test void villaToSurTakesTheFirstRoundaboutExit() {
        var map = RoadNetworkFixtureTest.map(false, Set.of(), Set.of());
        Guide g = new RoadNavigator(map, SUR).guide(VILLA.x(), VILLA.z());
        assertEquals(Maneuver.ROUNDABOUT, g.maneuver());
        assertEquals(1, g.exit());
        assertEquals(100, g.remaining());
    }

    @Test void closedRoadIsItsOwnState() {
        var map = RoadNetworkFixtureTest.map(false, Set.of(0), Set.of());
        Guide g = new RoadNavigator(map, VILLA).guide(0, 20);
        assertEquals(State.CLOSED, g.state());
        assertEquals(-1, g.remaining());
    }

    @Test void brokenRoadNeverGivesTheDirectRoute() {
        var map = RoadNetworkFixtureTest.map(false, Set.of(), Set.of(2));
        Guide g = new RoadNavigator(map, VILLA).guide(SUR.x(), SUR.z());
        assertNotEquals(100, g.remaining(), "the Cruce-Villa link is broken; no 100 m route may survive");
    }

    @Test void pointTargetEndsOnTheRoadAndThenOnFoot() {
        var map = RoadNetworkFixtureTest.map(false, Set.of(), Set.of());
        var point = RoadNavigator.atPoint(map, 0, 20);
        assertEquals(20, point.guide(SUR.x(), SUR.z()).remaining());
        Guide there = point.guide(0, 20);
        assertEquals(State.WALK, there.state());
        assertEquals("Continúa a pie", there.instruction());
        assertEquals(0, there.remaining());
    }

    @Test void snapMeasuresTheDistanceToTheNearestOpenRoad() {
        var map = RoadNetworkFixtureTest.map(false, Set.of(), Set.of());
        assertEquals(0, RoadNavigator.snap(map, 0, 20, true).distance(), 1e-9);
        assertTrue(RoadNavigator.snap(map, 300, 300, true).distance() > 48);
    }

    @Test void arrivalEndsAfterTenSeconds() {
        assertFalse(RoadGps.arrivalOver(100, 299));
        assertTrue(RoadGps.arrivalOver(100, 300));
    }
}
