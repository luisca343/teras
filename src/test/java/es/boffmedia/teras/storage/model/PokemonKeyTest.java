package es.boffmedia.teras.storage.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Vectors computed with the web's pokemonKey.ts (node); the Java port must match byte for byte. */
class PokemonKeyTest {

    @Test
    void matchesTheWebHash() {
        assertEquals("27nnk010617", PokemonKey.of(25, "none", "Adamant", "Static", List.of(31, 31, 31, 31, 31, 31)));
        assertEquals("2bzvhgkpjqn", PokemonKey.of(6, "Shiny", "Timid", "Blaze", List.of(0, 1, 2, 3, 4, 5)));
    }

    @Test
    void absentFieldsHashLikeTheWeb() {
        // web: dex 1, palette "" kept, nature "Hardy", ability "", no ivs -> "1||Hardy||"
        assertEquals("1z5wtslm3v8", PokemonKey.of(1, "", "Hardy", null, null));
    }

    @Test
    void absentPaletteIsNone() {
        assertEquals(PokemonKey.of(25, "none", "Adamant", "Static", List.of(1)),
                PokemonKey.of(25, null, "Adamant", "Static", List.of(1)));
    }
}
