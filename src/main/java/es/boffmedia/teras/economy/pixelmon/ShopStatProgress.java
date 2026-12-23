package es.boffmedia.teras.economy.pixelmon;

import java.util.UUID;

/**
 * A single outstanding stat update per player, saved with the settled inventory.
 * The player file and the statistics file are written separately. A target value
 * makes a second attempt harmless even if the statistics file was already saved.
 */
record ShopStatProgress(UUID operation, boolean buy, int target) {
    static ShopStatProgress forOrder(UUID operation, boolean buy, int current, int count) {
        return new ShopStatProgress(operation, buy, (int) Math.min(Integer.MAX_VALUE, (long) current + count));
    }

    int missing(int current) {
        return current >= target ? 0 : target - current;
    }
}
