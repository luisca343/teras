package es.boffmedia.teras.util.net;

import es.boffmedia.teras.model.world.CajaGrant;
import es.boffmedia.teras.model.world.ObjetoMC;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The optional {@code skin {id,type}} and {@code name} on a darCaja objeto. */
class SmartRotomServiceSkinTest {

    @Test
    void parsesSkinAndName() {
        CajaGrant grant = SmartRotomService.parseGrant(
                "{\"objetos\":[{\"id\":\"armourers_workshop:skin\",\"cantidad\":2,"
                        + "\"skin\":{\"id\":\"ws:/bidkea/sofa\",\"type\":\"block_multi\"},\"name\":\"Sofa\"}],\"pokemon\":[]}");
        assertNotNull(grant);
        assertEquals(List.of(new ObjetoMC("armourers_workshop:skin", 2,
                new ObjetoMC.SkinRef("ws:/bidkea/sofa", "block_multi"), "Sofa")), grant.objetos());
    }

    @Test
    void parsesDbIdsToo() {
        CajaGrant grant = SmartRotomService.parseGrant(
                "{\"objetos\":[{\"id\":\"armourers_workshop:skin\",\"cantidad\":1,"
                        + "\"skin\":{\"id\":\"db:abc123\",\"type\":\"head\"}}]}");
        assertNotNull(grant);
        assertEquals("db:abc123", grant.objetos().get(0).skin().id());
        assertEquals(null, grant.objetos().get(0).name());
    }

    @Test
    void anObjetoWithoutSkinOrNameIsUnchanged() {
        CajaGrant grant = SmartRotomService.parseGrant(
                "{\"objetos\":[{\"id\":\"minecraft:diamond\",\"cantidad\":5}]}");
        assertNotNull(grant);
        assertEquals(List.of(new ObjetoMC("minecraft:diamond", 5)), grant.objetos());
    }

    @Test
    void anIncompleteSkinIsKeptAsIncompleteNotDropped() {
        // Read as "no skin", the carrier would be handed over blank and the Caja would confirm it.
        CajaGrant grant = SmartRotomService.parseGrant(
                "{\"objetos\":[{\"id\":\"armourers_workshop:skin\",\"cantidad\":1,\"skin\":{\"id\":\"ws:/x\"}},"
                        + "{\"id\":\"armourers_workshop:skin\",\"cantidad\":1,\"skin\":{\"type\":\"block\",\"id\":\" \"}},"
                        + "{\"id\":\"armourers_workshop:skin\",\"cantidad\":1,\"skin\":\"ws:/y\"}]}");
        assertNotNull(grant);
        assertEquals(new ObjetoMC.SkinRef("ws:/x", ""), grant.objetos().get(0).skin());
        assertEquals(new ObjetoMC.SkinRef("", "block"), grant.objetos().get(1).skin());
        assertEquals(new ObjetoMC.SkinRef("", ""), grant.objetos().get(2).skin());
        for (ObjetoMC objeto : grant.objetos()) {
            assertFalse(objeto.skin().complete());
        }
    }

    @Test
    void anAbsentOrNullSkinIsNoSkin() {
        CajaGrant grant = SmartRotomService.parseGrant(
                "{\"objetos\":[{\"id\":\"minecraft:diamond\",\"cantidad\":1,\"skin\":null}]}");
        assertNotNull(grant);
        assertEquals(null, grant.objetos().get(0).skin());
    }

    @Test
    void aCompleteSkinIsComplete() {
        assertTrue(new ObjetoMC.SkinRef("ws:/bidkea/sofa", "block").complete());
    }
}
