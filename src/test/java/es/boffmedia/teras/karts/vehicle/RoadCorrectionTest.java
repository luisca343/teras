package es.boffmedia.teras.karts.vehicle;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoadCorrectionTest {
    @Test void leavesSmallAndZeroCorrectionsAlone() {
        assertEquals(1, RoadCorrection.scale(0,0));
        assertEquals(1, RoadCorrection.scale(.12,-.12));
    }
    @Test void capsVectorWithoutChangingDirection() {
        assertEquals(.18, Math.hypot(3,-4)*RoadCorrection.scale(3,-4),1e-12);
    }
    @Test void burstConvergesWithoutLosingDistance() {
        double client = 0, server = 0;
        for (int tick=0; tick<300; tick++) {
            double previous = client;
            client -= .4;
            if (tick >= 38) server = -.4*(tick+1);
            double error=server-client;
            double fix=Math.clamp(.04*error*Math.abs(error),-5,5);
            client += fix*RoadCorrection.scale(fix,0);
            assertTrue(Math.abs(client-previous)<=.580001);
        }
        assertEquals(server,client,.15);
    }
}
