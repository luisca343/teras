package es.boffmedia.teras.storage.pixelmon;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CapturedAtStamperRuleTest {

    @Test
    void stampsWhenAbsent() {
        assertEquals(500L, CapturedAtStamper.Rule.next(null, 500L));
    }

    @Test
    void neverRestampsAnExistingStamp() {
        assertNull(CapturedAtStamper.Rule.next(100L, 500L));
    }

    @Test
    void evolutionIsNotAnArrival() {
        assertFalse(CapturedAtStamper.Rule.stampsOnCause("Evolution"));
        assertTrue(CapturedAtStamper.Rule.stampsOnCause("Trade"));
        assertTrue(CapturedAtStamper.Rule.stampsOnCause("PokeBall"));
    }
}
