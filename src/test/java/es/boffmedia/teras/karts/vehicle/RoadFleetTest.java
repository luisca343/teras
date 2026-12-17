package es.boffmedia.teras.karts.vehicle;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoadFleetTest {
    @Test void validatesInstalledBuildsWithoutRejectingExtraAccessories() {
        assertEquals(3, RoadFleet.PRESETS.size());
        for (var entry : RoadFleet.PRESETS.entrySet()) {
            var car = entry.getValue();
            assertEquals(entry.getKey().equals("hippo") ? 11 : 9, car.parts().size());
            for (int i = 0; i < 4; i++) assertEquals("wheelsport", car.parts().get(i).systemName());
            assertTrue(car.parts().get(4).systemName().startsWith("engine"));
            assertTrue(car.parts().get(5).systemName().endsWith("seat"));
            assertFalse(RoadFleet.matches(car, KartLoadout.of(car.model())));
            assertFalse(RoadFleet.matches(car, car.withPart(4, car.parts().get(5))));
            assertTrue(RoadFleet.matches(car, car.withPart(20, KartSpec.of("test", "radio"))));
        }
    }
}
