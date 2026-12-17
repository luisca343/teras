package es.boffmedia.teras.karts.vehicle;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RoadGarageTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), id = UUID.randomUUID();
    private RoadDrive car(double x) { return new RoadDrive(id,"Camaro",2,500,0,x,-1446,29,-1,0); }
    private Map<UUID,RoadGarage.Entry> scan(UUID owner,double x) {
        return Map.of(id,new RoadGarage.Entry(owner,car(x)));
    }

    @Test void onlyKeyOwnerSeesRemoteMovement() {
        var g = new RoadGarage();
        assertFalse(g.reconcile(scan(null,0)));
        assertTrue(g.reconcile(scan(a,1)));
        assertFalse(g.reconcile(scan(a,1)));
        assertTrue(g.owned(b,Set.of(id)).isEmpty());
        assertTrue(g.reconcile(scan(a,2)));
        assertEquals(List.of(new RoadGarage.Spot(car(2),true)),g.owned(a,Set.of(id)));
    }

    @Test void persistsAcrossUnloadAndRestartThenRevokesOldOwner() {
        var g = new RoadGarage();
        g.reconcile(scan(a,1));
        g.reconcile(Map.of());
        var restored = RoadGarage.restore(g.serialize());
        assertEquals(List.of(new RoadGarage.Spot(car(1),false)),restored.owned(a,Set.of()));
        restored.reconcile(scan(b,2));
        assertTrue(restored.owned(a,Set.of(id)).isEmpty());
        assertEquals(1,restored.owned(b,Set.of(id)).size());
        restored.reconcile(scan(null,3));
        assertTrue(restored.owned(b,Set.of()).isEmpty());
    }

    @Test void onlyExpiresAfterContinuousChunkActivity() {
        var g = new RoadGarage();
        g.reconcile(scan(a,1));
        for (int i=0;i<30;i++) assertFalse(g.expire(Set.of(),car -> false));
        for (int i=0;i<10;i++) assertFalse(g.expire(Set.of(),car -> true));
        assertFalse(g.expire(Set.of(id),car -> true));
        for (int i=0;i<10;i++) assertFalse(g.expire(Set.of(),car -> true));
        assertTrue(g.expire(Set.of(),car -> true));
        assertTrue(g.owned(a,Set.of()).isEmpty());
    }

    @Test void miradorDisplacementDoesNotCountAsEngineTravel() {
        var meter = new RoadMeter();
        for (int i=0;i<10;i++) meter.motion(28.8);
        assertEquals(4,meter.metres(),1e-8);
        assertEquals(28.8,meter.peak());
    }

    @Test void keyboardKeepsLowSpeedLockAndFineControlAtSpeed() {
        assertEquals(2,RoadMeter.steering(2,8));
        assertEquals(1.316,RoadMeter.steering(2,29),1e-8);
        assertEquals(1.1,RoadMeter.steering(2,70),1e-8);
    }
}
