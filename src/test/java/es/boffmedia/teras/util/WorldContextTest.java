package es.boffmedia.teras.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class WorldContextTest {
    @Test
    void weatherLabels() {
        assertEquals("CLEAR", WorldContext.weather(false, false));
        assertEquals("RAIN", WorldContext.weather(true, false));
        assertEquals("STORM", WorldContext.weather(true, true));
        assertEquals("STORM", WorldContext.weather(false, true));
    }

    @Test
    void dayTimeIsFoldedIntoOneDay() {
        assertEquals(0, WorldContext.normalizeDayTime(0));
        assertEquals(23999, WorldContext.normalizeDayTime(23999));
        assertEquals(0, WorldContext.normalizeDayTime(24000));
        assertEquals(1000, WorldContext.normalizeDayTime(24000L * 50 + 1000));
        assertEquals(23999, WorldContext.normalizeDayTime(-1));
        assertEquals(23000, WorldContext.normalizeDayTime(-1000));
    }

    @Test
    void slotNamesBecomeArrayInOrder() {
        assertEquals("[\"DAWN\",\"MORNING\"]", WorldContext.toArray(List.of("DAWN", "MORNING")).toString());
        assertEquals("[]", WorldContext.toArray(List.of()).toString());
    }
}
