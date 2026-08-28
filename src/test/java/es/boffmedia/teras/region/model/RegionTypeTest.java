package es.boffmedia.teras.region.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegionTypeTest {

    @Nested
    @DisplayName("fromName — the legacy convention, in one place")
    class FromName {

        @Test
        @DisplayName("a parcela inside a town is NOT the town")
        void subregionBeatsPrefix() {
            // The bug this column exists to fix: every parcela is prefixed with its town, so a
            // plain startsWith("pueblo_") test classified all of them as towns. That made
            // RegionMapDrawer paint parcelas as towns and PlotCommand hide every one of them
            // from the purchasable list.
            assertEquals(RegionType.PARCELA, RegionType.fromName("pueblo_mizu__parcela_1"));
            assertTrue("pueblo_mizu__parcela_1".startsWith("pueblo_"),
                    "the naming convention that caused it must still hold, or this test proves nothing");
        }

        @Test
        @DisplayName("a town is a town")
        void town() {
            assertEquals(RegionType.PUEBLO, RegionType.fromName("pueblo_mizu"));
        }

        @Test
        @DisplayName("a road is a road")
        void road() {
            assertEquals(RegionType.CARRETERA, RegionType.fromName("carretera_norte"));
        }

        @Test
        @DisplayName("sub-region types other than parcela are recognised")
        void otherSubregionTypes() {
            assertEquals(RegionType.TIENDA, RegionType.fromName("pueblo_mizu__tienda_3"));
            assertEquals(RegionType.PUBLICO, RegionType.fromName("pueblo_mizu__publico_plaza"));
        }

        @Test
        @DisplayName("a sub-region with no trailing number still classifies")
        void subregionWithoutNumber() {
            assertEquals(RegionType.PUBLICO, RegionType.fromName("pueblo_mizu__publico"));
        }

        @Test
        @DisplayName("unrecognised names land in ESPECIAL rather than guessing")
        void unknown() {
            assertEquals(RegionType.ESPECIAL, RegionType.fromName("arena_evento"));
            assertEquals(RegionType.ESPECIAL, RegionType.fromName("pueblo_mizu__almacen"));
            assertEquals(RegionType.ESPECIAL, RegionType.fromName(""));
            assertEquals(RegionType.ESPECIAL, RegionType.fromName(null));
        }
    }

    @Nested
    @DisplayName("ownability")
    class Ownable {

        @Test
        @DisplayName("only parcelas and shops can be owned")
        void onlyPurchasableTypes() {
            assertTrue(RegionType.PARCELA.isOwnable());
            assertTrue(RegionType.TIENDA.isOwnable());
            // A public space with an owner would make a NULL owner_uuid ambiguous — the whole
            // reason teras_plot holds ownership only.
            assertFalse(RegionType.PUBLICO.isOwnable());
            assertFalse(RegionType.PUEBLO.isOwnable());
            assertFalse(RegionType.CARRETERA.isOwnable());
            assertFalse(RegionType.ESPECIAL.isOwnable());
        }
    }

    @Nested
    @DisplayName("storage form")
    class Keys {

        @Test
        @DisplayName("every key round-trips")
        void roundTrip() {
            for (RegionType type : RegionType.values()) {
                assertEquals(type, RegionType.fromKey(type.key()));
            }
        }

        @Test
        @DisplayName("an unknown key is null, not a default")
        void unknownKey() {
            // read() relies on this: null means "let normalize() re-derive from the name",
            // which is a better answer than silently pinning it to some default.
            assertNull(RegionType.fromKey("granja"));
        }

        @Test
        @DisplayName("the CHECK list covers exactly the enum")
        void checkListMatchesEnum() {
            String list = RegionType.sqlKeyList();
            for (RegionType type : RegionType.values()) {
                assertTrue(list.contains("'" + type.key() + "'"),
                        "CHECK constraint would reject a value the enum can produce: " + type.key());
            }
            assertEquals(RegionType.values().length, list.split(",").length,
                    "the CHECK list and the enum have drifted");
        }
    }
}
