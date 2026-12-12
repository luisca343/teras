package es.boffmedia.teras.storage.pixelmon;

import com.pixelmonmod.pixelmon.api.events.EggHatchEvent;
import com.pixelmonmod.pixelmon.api.events.PokemonReceivedEvent;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.SubscribeEvent;

/**
 * Stamps the moment a Pokémon arrives with a player (capture, trade, gift, hatch) into its
 * persistent data, so the SmartRotom PC can tell what is new. Pixelmon keeps no such date itself.
 *
 * <p>Evolution is not an arrival: the Pokémon already was the player's. Pokémon from before this
 * listener existed carry no stamp and are never given one.</p>
 */
public final class CapturedAtStamper {
    private CapturedAtStamper() {}

    /** Persistent-data key, epoch ms as a long. */
    public static final String KEY = "teras_captured_at";

    @SubscribeEvent
    public static void onReceived(PokemonReceivedEvent event) {
        if (event.isCanceled() || !Rule.stampsOnCause(event.getCause())) {
            return;
        }
        stamp(event.getPokemon());
    }

    @SubscribeEvent
    public static void onHatched(EggHatchEvent.Post event) {
        stamp(event.getPokemon());
    }

    private static void stamp(Pokemon pokemon) {
        if (pokemon == null) {
            return;
        }
        CompoundTag data = pokemon.getPersistentData();
        Long stamp = Rule.next(data.contains(KEY, 4) ? data.getLong(KEY) : null, System.currentTimeMillis());
        if (stamp != null) {
            data.putLong(KEY, stamp);
        }
    }

    /** Minecraft-free decisions, kept apart so the test classpath can load them. */
    static final class Rule {
        private Rule() {}

        /** Evolution keeps the Pokémon the player already had. */
        static boolean stampsOnCause(String cause) {
            return !"Evolution".equals(cause);
        }

        /** The new stamp, or null when one exists already (moves and re-adds never re-stamp). */
        static Long next(Long existing, long now) {
            return existing == null ? Long.valueOf(now) : null;
        }
    }
}
