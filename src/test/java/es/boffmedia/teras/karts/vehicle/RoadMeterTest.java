package es.boffmedia.teras.karts.vehicle;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RoadMeterTest {
    @Test void tracksGameSpeedAndSkipsTeleportsAndPauses() {
        var meter = new RoadMeter();
        assertEquals(0, meter.sample(-690, -1540, 0));
        assertEquals(72, meter.sample(-687, -1536, 5));
        assertEquals(0, meter.sample(3000, 0, 10));
        assertEquals(0, meter.sample(3000, 16, 50));
        assertEquals(36, meter.sample(3000, 21, 60));
        assertEquals(10, meter.metres());
        assertEquals(72, meter.peak());
    }
}
