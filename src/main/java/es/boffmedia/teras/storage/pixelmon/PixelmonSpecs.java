package es.boffmedia.teras.storage.pixelmon;

import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import es.boffmedia.teras.storage.model.StoredMon;

import java.util.List;

/**
 * Writes a stored Pokémon back as Pixelmon {@code PokemonSpec} text, for {@code /takepokemon}: the
 * result is replayed into {@code /givepokemon} for the buyer.
 *
 * <p>Carries species, form, palette, nature, ability, level, gender, IVs, EVs and a one-word nickname
 * — everything the custody key hashes plus what a buyer sees. Moves and held item are not carried;
 * the caller verifies the spec reproduces the custody key before removing anything.</p>
 */
final class PixelmonSpecs {
    private PixelmonSpecs() {}

    private static final String[] IV_KEYS = {"ivhp", "ivatk", "ivdef", "ivspatk", "ivspdef", "ivspeed"};
    private static final String[] EV_KEYS = {"evhp", "evatk", "evdef", "evspatk", "evspdef", "evspeed"};

    static String of(Pokemon pokemon, StoredMon mon) {
        StringBuilder spec = new StringBuilder(mon.species());
        if (!mon.form().isEmpty()) {
            spec.append(" form:").append(mon.form());
        }
        if (mon.palette() != null && !mon.palette().isEmpty() && !"none".equals(mon.palette())) {
            spec.append(" palette:").append(mon.palette());
        }
        if (mon.nature() != null && !mon.nature().isEmpty()) {
            spec.append(" nature:").append(mon.nature().toLowerCase());
        }
        if (mon.ability() != null && !mon.ability().isEmpty()) {
            spec.append(" ability:").append(mon.ability());
        }
        spec.append(" lvl:").append(mon.level());
        if (mon.gender() != null && !"none".equals(mon.gender())) {
            spec.append(" gender:").append(mon.gender());
        }
        append(spec, IV_KEYS, mon.ivs());
        append(spec, EV_KEYS, mon.evs());
        String nickname = pokemon.getNickname() != null ? pokemon.getNickname().getString() : "";
        if (!nickname.isEmpty() && nickname.chars().noneMatch(Character::isWhitespace)) {
            spec.append(" nickname:").append(nickname);
        }
        return spec.toString();
    }

    private static void append(StringBuilder spec, String[] keys, List<Integer> values) {
        for (int i = 0; i < keys.length && values != null && i < values.size(); i++) {
            spec.append(' ').append(keys[i]).append(':').append(values.get(i));
        }
    }
}
