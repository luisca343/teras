package es.boffmedia.teras.util.net;

import es.boffmedia.teras.model.world.CajaGrant;
import es.boffmedia.teras.model.world.ObjetoMC;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
    void anIncompleteSkinIsNoSkin() {
        CajaGrant grant = SmartRotomService.parseGrant(
                "{\"objetos\":[{\"id\":\"armourers_workshop:skin\",\"cantidad\":1,\"skin\":{\"id\":\"ws:/x\"}}]}");
        assertNotNull(grant);
        assertEquals(null, grant.objetos().get(0).skin());
    }
}
