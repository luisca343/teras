package es.boffmedia.teras.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import es.boffmedia.teras.Teras;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Where and when the player is, for GET_USER_DATA: {@code biome}, {@code dayTime}, {@code timeSlots},
 * {@code weather}. All additive and optional; a failure here must never cost the caller its
 * existing fields, so {@link #addTo} swallows and logs.
 *
 * <p>The static helpers are game-free so they are unit-testable. Time slots come from Pixelmon's own
 * {@code WorldTime.getCurrent(Level)} (the same names its spawn data uses); Pixelmon is guarded by
 * ModList and kept in a nested class so it is never classloaded when absent.
 */
public final class WorldContext {
    private static final int DAY_LENGTH = 24000;

    private WorldContext() {}

    public static void addTo(JsonObject json, ServerPlayer sp) {
        try {
            Level level = sp.level();
            sp.level().getBiome(sp.blockPosition()).unwrapKey()
                    .ifPresent(k -> json.addProperty("biome", k.location().toString()));
            json.addProperty("dayTime", normalizeDayTime(level.getDayTime()));
            json.addProperty("weather", weather(level.isRaining(), level.isThundering()));
            if (net.neoforged.fml.ModList.get().isLoaded("pixelmon")) {
                json.add("timeSlots", toArray(PixelmonTime.slots(level)));
            }
        } catch (Throwable t) {
            Teras.LOGGER.warn("Could not add world context to user data", t);
        }
    }

    /** Level.getDayTime() folded into 0..23999 (negative and over-a-day values included). */
    public static long normalizeDayTime(long dayTime) {
        return Math.floorMod(dayTime, (long) DAY_LENGTH);
    }

    /** Label only: thundering wins over raining. */
    public static String weather(boolean raining, boolean thundering) {
        if (thundering) return "STORM";
        return raining ? "RAIN" : "CLEAR";
    }

    static JsonArray toArray(List<String> names) {
        JsonArray arr = new JsonArray();
        names.forEach(arr::add);
        return arr;
    }

    private static final class PixelmonTime {
        static List<String> slots(Level level) {
            return com.pixelmonmod.pixelmon.api.world.WorldTime.getCurrent(level).stream()
                    .map(Enum::name).toList();
        }
    }
}
