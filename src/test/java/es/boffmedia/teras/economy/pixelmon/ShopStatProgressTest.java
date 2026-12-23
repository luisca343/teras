package es.boffmedia.teras.economy.pixelmon;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShopStatProgressTest {
    private final UUID operation = UUID.randomUUID();

    @Test
    void purchaseAfterInventorySaveRestoresOnlyPaidUnits() {
        var staged = ShopStatProgress.forOrder(operation, true, 37, 10);
        assertTrue(staged.buy());
        assertEquals(10, staged.missing(37));
        assertEquals(47, staged.target());
    }

    @Test
    void crashAfterStatsSaveAndOrdinaryPostCannotCountTwice() {
        var staged = ShopStatProgress.forOrder(operation, false, 9, 3);
        assertFalse(staged.buy());
        assertEquals(3, staged.missing(9));
        assertEquals(0, staged.missing(12));
        assertEquals(0, staged.missing(15));
        assertEquals(1, staged.missing(11));
    }

    @Test
    void checkpointsWithSameTargetButDifferentOrderAreDistinct() {
        var first = ShopStatProgress.forOrder(operation, true, 0, 1);
        var second = ShopStatProgress.forOrder(UUID.randomUUID(), true, 0, 1);
        assertNotEquals(first, second);
        assertNotEquals(first, ShopStatProgress.forOrder(operation, false, 0, 1));
    }

    @Test
    void saturatesLikeMinecraftAtTheCounterLimit() {
        var progress = ShopStatProgress.forOrder(operation, true, Integer.MAX_VALUE - 1, 10);
        assertEquals(1, progress.missing(Integer.MAX_VALUE - 1));
        assertEquals(0, progress.missing(Integer.MAX_VALUE));
    }
}
