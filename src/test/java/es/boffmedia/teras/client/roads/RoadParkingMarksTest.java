package es.boffmedia.teras.client.roads;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

/** Marks and the single JourneyMap pin rule. Only owned cars can be marked from the phone. */
class RoadParkingMarksTest {
    static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    static String row(UUID id) {
        return "{\"car\":{\"id\":\"" + id + "\",\"model\":\"camaro\",\"gear\":1,\"fuel\":10,\"damage\":0,"
                + "\"x\":1,\"z\":2,\"kmh\":0,\"forwardX\":0,\"forwardZ\":1},\"live\":true}";
    }

    static void garage(UUID... ids) {
        RoadParking.receive("[" + Arrays.stream(ids).map(RoadParkingMarksTest::row).collect(Collectors.joining(",")) + "]");
    }

    @BeforeEach void clean() {
        RoadParking.onMarker(car -> false);
        RoadParking.receive("[]");
        RoadParking.mark(A, false);
        RoadParking.mark(B, false);
        RoadParking.mark(C, false);
        garage(A, B);
    }

    @AfterEach void restore() {
        RoadParking.onMarker(car -> false);
    }

    @Test void markingPinsThatCar() {
        RoadParking.onMarker(car -> true);
        RoadParking.mark(A, true);
        assertTrue(RoadParking.pinned(A));
        RoadParking.mark(B, true);
        assertTrue(RoadParking.pinned(B));
        assertFalse(RoadParking.pinned(A), "one JourneyMap marker: the newest mark owns it");
        assertTrue(RoadParking.marked(A) && RoadParking.marked(B));
    }

    @Test void markingIsIdempotent() {
        RoadParking.onMarker(car -> true);
        RoadParking.mark(A, true);
        RoadParking.mark(A, true);
        assertTrue(RoadParking.marked(A));
        assertTrue(RoadParking.pinned(A));
    }

    @Test void unmarkingThePinnedCarMovesThePinToAnotherMark() {
        RoadParking.onMarker(car -> true);
        RoadParking.mark(A, true);
        RoadParking.mark(B, true);
        RoadParking.mark(B, false);
        assertFalse(RoadParking.marked(B));
        assertTrue(RoadParking.pinned(A));
    }

    @Test void unmarkingTheLastMarkClearsThePin() {
        RoadParking.onMarker(car -> true);
        RoadParking.mark(A, true);
        RoadParking.mark(A, false);
        assertFalse(RoadParking.pinned(A));
        assertFalse(RoadParking.marked(A));
    }

    @Test void withoutJourneyMapNothingIsPinned() {
        RoadParking.onMarker(car -> false);
        RoadParking.mark(A, true);
        assertTrue(RoadParking.marked(A));
        assertFalse(RoadParking.pinned(A));
    }

    @Test void onlyOwnedCarsPin() {
        RoadParking.onMarker(car -> true);
        RoadParking.mark(C, true);
        assertFalse(RoadParking.pinned(C), "C is not in the owner's set, so it has no road position to pin");
    }
}
