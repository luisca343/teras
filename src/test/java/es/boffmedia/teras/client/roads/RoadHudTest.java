package es.boffmedia.teras.client.roads;

import org.junit.jupiter.api.Test;
import static es.boffmedia.teras.client.roads.RoadNavigator.*;
import static org.junit.jupiter.api.Assertions.*;

class RoadHudTest {
    @Test void gearChipShowsNeutralReverseAndGears() {
        assertEquals("N", RoadHud.gearText(0));
        assertEquals("R", RoadHud.gearText(-1));
        assertEquals("M3", RoadHud.gearText(3));
    }

    @Test void neutralHasNoLimitAndNoSpeed() {
        var neutral = RoadHud.sample("neutral");
        assertEquals(0, neutral.kmh());
        assertEquals(0, neutral.gear());
        assertEquals(0, neutral.limit(), "unknown limit is hidden");
        assertTrue(neutral.dashboard());
        assertFalse(neutral.guide());
    }

    @Test void reverseAndThreeDigitSpeedAreModelled() {
        assertEquals(-1, RoadHud.sample("reverse").gear());
        var fast = RoadHud.sample("fast");
        assertEquals(214, fast.kmh());
        assertTrue(fast.kmh() > fast.limit());
        assertEquals(70, fast.limit());
    }

    @Test void leftTurnSampleCarriesTheVisibleFields() {
        var left = RoadHud.sample("left");
        assertEquals(Maneuver.LEFT, left.maneuver());
        assertEquals(120, left.distance());
        assertEquals("W-34", left.road());
        assertEquals("Villa", left.destination());
        assertEquals(1800, left.remaining());
        assertEquals(3, left.gear());
        assertEquals(40, left.limit());
    }

    @Test void roundaboutAndArrivalSamples() {
        var roundabout = RoadHud.sample("roundabout");
        assertEquals(Maneuver.ROUNDABOUT, roundabout.maneuver());
        assertEquals(2, roundabout.exit());
        assertEquals(State.ARRIVED, RoadHud.sample("arrive").state());
    }

    @Test void noRouteAndWalkingAreModelled() {
        assertEquals(State.NO_ROUTE, RoadHud.sample("noroute").state());
        var walk = RoadHud.sample("walk");
        assertEquals(State.WALK, walk.state());
        assertFalse(walk.dashboard(), "no dashboard on foot");
        assertTrue(walk.guide());
        assertEquals(State.WAITING, RoadHud.sample("waiting").state());
    }

    @Test void unknownScenarioIsNull() {
        assertNull(RoadHud.sample("nope"));
    }

    @Test void noRouteAndNotDrivingDrawNothing() {
        var none = RoadHud.of(null, "", false, 0, 0, 0, 0);
        assertFalse(none.guide());
        assertFalse(none.dashboard());
    }

    @Test void distanceTextUsesMetresAndKilometres() {
        assertEquals("120 m", RoadHud.distanceText(120));
        assertEquals("1,8 km", RoadHud.distanceText(1800));
        assertEquals("—", RoadHud.distanceText(-1));
    }
}
