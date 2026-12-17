package es.boffmedia.teras.client.roads;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import es.boffmedia.teras.karts.vehicle.RoadDrive;
import es.boffmedia.teras.client.roads.RoadNavigator.Guide;
import es.boffmedia.teras.client.roads.RoadNavigator.Maneuver;
import es.boffmedia.teras.client.roads.RoadNavigator.State;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

/** The SmartRotom contract facade, exercised without a running game (the phone check is a seam). */
class RoadPhoneApiTest {
    static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    static final BooleanSupplier ORIGINAL = RoadPhoneApi.phoneOpen;

    static RoadDrive car(UUID id) {
        return new RoadDrive(id, "camaro", 1, 10, 0, 1, 2, 0, 0, 1);
    }

    static void garage(UUID... ids) {
        RoadParking.receive("[" + Arrays.stream(ids).map(id -> RoadParkingMarksTest.row(id)).collect(Collectors.joining(",")) + "]");
    }

    static JsonObject json(String text) { return JsonParser.parseString(text).getAsJsonObject(); }

    static void assertRefused(String code, Runnable call) {
        var refused = assertThrows(RoadPhoneApi.Refused.class, call::run);
        assertEquals(code, refused.code);
    }

    @BeforeEach void open() {
        RoadPhoneApi.phoneOpen = () -> true;
        RoadParking.onMarker(car -> false);
        RoadParking.mark(A, false);
        RoadParking.mark(B, false);
        RoadParking.receive("[]");
        garage(A, B);
        RoadPhoneApi.forget();
    }

    @AfterEach void restore() {
        RoadPhoneApi.phoneOpen = ORIGINAL;
        RoadPhoneApi.forget();
    }

    @Test void everyOperationNeedsThePhoneOpen() {
        RoadPhoneApi.phoneOpen = () -> false;
        assertRefused("phone_closed", () -> RoadPhoneApi.capabilities());
        assertRefused("phone_closed", () -> RoadPhoneApi.routeState());
        assertRefused("phone_closed", () -> RoadPhoneApi.stop(json("{\"trip\":1}")));
        assertRefused("phone_closed", () -> RoadPhoneApi.preview(json("{}")));
        assertRefused("phone_closed", () -> RoadPhoneApi.start(json("{\"id\":\"1\"}")));
        assertRefused("phone_closed", () -> RoadPhoneApi.markSet(json("{}")));
    }

    @Test void referencesAreOpaqueAndStable() {
        String ref = RoadPhoneApi.refFor(A);
        assertTrue(ref.matches("[0-9a-f]{24}"), ref);
        assertFalse(ref.contains(A.toString().replace("-", "")) || ref.contains(A.toString()));
        assertEquals(ref, RoadPhoneApi.refFor(A));
        assertNotEquals(ref, RoadPhoneApi.refFor(B));
        assertEquals(A, RoadPhoneApi.ownedByRef(ref).id());
    }

    @Test void unknownRefsAreRefused() {
        assertRefused("unknown_vehicle", () -> RoadPhoneApi.ownedByRef("00000000000000000000000f"));
        assertRefused("unknown_vehicle", () -> RoadPhoneApi.ownedByRef(null));
    }

    @Test void referencesDieWithTheSession() {
        String ref = RoadPhoneApi.refFor(A);
        RoadPhoneApi.forget();
        assertRefused("unknown_vehicle", () -> RoadPhoneApi.ownedByRef(ref));
    }

    @Test void onlyTheOwnersCarsAreReachable() {
        UUID stranger = UUID.fromString("00000000-0000-0000-0000-0000000000ff");
        garage(A);
        assertRefused("unknown_vehicle", () -> RoadPhoneApi.ownedByRef(RoadPhoneApi.refFor(B)));
        assertRefused("unknown_vehicle", () -> RoadPhoneApi.ownedByRef(RoadPhoneApi.refFor(stranger)));
    }

    @Test void markIsIdempotentAndAnswersState() {
        RoadParking.onMarker(car -> true);
        String ref = RoadPhoneApi.refFor(A);
        String payload = "{\"ref\":\"" + ref + "\",\"marked\":true,\"revision\":" + RoadParking.revision + "}";
        JsonObject first = RoadPhoneApi.markSet(json(payload));
        JsonObject second = RoadPhoneApi.markSet(json(payload));
        assertEquals(first, second);
        assertTrue(first.get("marked").getAsBoolean());
        assertTrue(first.get("pinned").getAsBoolean());
    }

    @Test void staleRevisionIsRefused() {
        String ref = RoadPhoneApi.refFor(A);
        assertRefused("stale_revision", () -> RoadPhoneApi.markSet(
                json("{\"ref\":\"" + ref + "\",\"marked\":true,\"revision\":" + (RoadParking.revision + 1) + "}")));
    }

    @Test void markNeedsABooleanAndAKnownRef() {
        String ref = RoadPhoneApi.refFor(A);
        assertRefused("bad_request", () -> RoadPhoneApi.markSet(json("{\"ref\":\"" + ref + "\",\"revision\":" + RoadParking.revision + "}")));
        assertRefused("unknown_vehicle", () -> RoadPhoneApi.markSet(json("{\"ref\":\"nope\",\"marked\":true,\"revision\":" + RoadParking.revision + "}")));
    }

    @Test void startWithoutAPreviewIsStale() {
        assertRefused("stale_preview", () -> RoadPhoneApi.start(json("{\"id\":\"1\"}")));
    }

    @Test void stopOfAnOldTripDoesNothing() {
        JsonObject answer = RoadPhoneApi.stop(json("{\"trip\":5}"));
        assertFalse(answer.get("stopped").getAsBoolean());
    }

    @Test void routeStateWithoutRouteIsInactive() {
        assertFalse(RoadPhoneApi.routeState().get("active").getAsBoolean());
    }

    @Test void listIsOrderedAndCapped() {
        List<RoadDrive> cars = new ArrayList<>();
        for (int i = 0; i < 90; i++) cars.add(car(UUID.nameUUIDFromBytes(("c" + i).getBytes())));
        UUID driving = cars.get(40).id();
        UUID live = cars.get(7).id();
        List<RoadDrive> shown = RoadPhoneApi.visible(cars, driving, id -> id.equals(live));
        assertEquals(RoadPhoneApi.LIST_LIMIT, shown.size(), "the list stops at 80");
        assertEquals(driving, shown.get(0).id(), "the car being driven comes first");
        assertEquals(live, shown.get(1).id(), "then the live cars");
        assertEquals(cars.get(0).id(), shown.get(2).id(), "then the rest in server order");
    }

    @Test void routeStateWireUsesContractNames() {
        var guide = new Guide("Continúa a pie", 0, "", State.WALK, Maneuver.ARRIVE, 0, 0, "", "");
        JsonObject wire = RoadPhoneApi.wire(guide);
        assertEquals("walk", wire.get("state").getAsString());
        assertEquals("arrive", wire.get("maneuver").getAsString());
        assertFalse(wire.has("exit"));
        var turn = new Guide("Rotonda · 2ª salida en 27 m", 100, "Hacia Villa", State.READY, Maneuver.ROUNDABOUT, 2, 27, "W-34", "Villa");
        JsonObject roundabout = RoadPhoneApi.wire(turn);
        assertEquals("roundabout", roundabout.get("maneuver").getAsString());
        assertEquals(2, roundabout.get("exit").getAsInt());
        assertEquals("W-34", roundabout.get("road").getAsString());
        assertTrue(Pattern.compile("[a-z]+").matcher(roundabout.get("state").getAsString()).matches());
    }
}
