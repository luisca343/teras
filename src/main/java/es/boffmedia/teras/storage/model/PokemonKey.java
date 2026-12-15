package es.boffmedia.teras.storage.model;

import java.util.List;

/**
 * The content hash the SmartRotom PC and the backend call {@code pokemonKey}: a Java port of
 * {@code apps/web/.../pc/_utils/pokemonKey.ts} (and its API twin {@code pokemon-key.util.ts}). The
 * three MUST agree byte for byte — the backend sends the key it computed when the seller listed the
 * Pokémon, and {@code /takepokemon} refuses the take unless the slot still hashes to it.
 *
 * <p>Input is dex, palette ({@code "none"} when absent), nature, ability and the six IVs, joined with
 * {@code |}; hashed with cyrb53 and written in base 36. Engine-free so it can be unit tested.</p>
 */
public final class PokemonKey {
    private PokemonKey() {}

    public static String of(StoredMon mon) {
        return of(mon.dex(), mon.palette(), mon.nature(), mon.ability(), mon.ivs());
    }

    public static String of(int dex, String palette, String nature, String ability, List<Integer> ivs) {
        StringBuilder ivText = new StringBuilder();
        if (ivs != null) {
            for (int i = 0; i < ivs.size(); i++) {
                if (i > 0) {
                    ivText.append(',');
                }
                ivText.append(ivs.get(i));
            }
        }
        String joined = dex + "|" + (palette == null ? "none" : palette) + "|"
                + (nature == null ? "" : nature) + "|" + (ability == null ? "" : ability) + "|" + ivText;
        return Long.toString(cyrb53(joined), 36);
    }

    /** cyrb53, with JS's {@code Math.imul} / {@code >>>} semantics: Java int arithmetic wraps the same way. */
    static long cyrb53(String str) {
        int h1 = 0xdeadbeef;
        int h2 = 0x41c6ce57;
        for (int i = 0; i < str.length(); i++) {
            int ch = str.charAt(i);
            h1 = (h1 ^ ch) * (int) 2654435761L;
            h2 = (h2 ^ ch) * 1597334677;
        }
        h1 = ((h1 ^ (h1 >>> 16)) * (int) 2246822507L) ^ ((h2 ^ (h2 >>> 13)) * (int) 3266489909L);
        h2 = ((h2 ^ (h2 >>> 16)) * (int) 2246822507L) ^ ((h1 ^ (h1 >>> 13)) * (int) 3266489909L);
        return ((long) (h2 & 2097151) << 32) + (h1 & 0xFFFFFFFFL);
    }
}
