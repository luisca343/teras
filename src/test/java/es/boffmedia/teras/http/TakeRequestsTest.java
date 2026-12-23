package es.boffmedia.teras.http;

import es.boffmedia.teras.http.JsonBody.BadRequest;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Parsing of the take bodies; the shapes are the backend's PokemonTakeRequestDto / ItemsTakeRequestDto. */
class TakeRequestsTest {

    private static final String U = "67d9b543-5ac9-41e1-a8a5-20d7689e24a4";

    @Test
    void parsesAPokemonTake() {
        TakeRequests.PokemonTake req = TakeRequests.parsePokemon(
                "{\"uuid\":\"" + U + "\",\"box\":2,\"index\":5,\"expectedKey\":\"1k3j9fz\"}");
        assertEquals(UUID.fromString(U), req.uuid());
        assertEquals(2, req.box());
        assertEquals(5, req.index());
        assertEquals("1k3j9fz", req.expectedKey());
    }

    @Test
    void rejectsBadPokemonTakes() {
        assertThrows(BadRequest.class, () -> TakeRequests.parsePokemon("{\"uuid\":\"" + U + "\",\"box\":0,\"index\":0}"));
        assertThrows(BadRequest.class, () -> TakeRequests.parsePokemon(
                "{\"uuid\":\"" + U + "\",\"box\":-1,\"index\":0,\"expectedKey\":\"x\"}"));
        assertThrows(BadRequest.class, () -> TakeRequests.parsePokemon("{\"box\":0,\"index\":0,\"expectedKey\":\"x\"}"));
    }

    @Test
    void parsesItemsTake() {
        TakeRequests.ItemsTake req = TakeRequests.parseItems("{\"uuid\":\"" + U
                + "\",\"items\":[{\"id\":\"pixelmon:master_ball\",\"amount\":3}]}");
        assertEquals(1, req.items().size());
        assertEquals("pixelmon:master_ball", req.items().get(0).id());
        assertEquals(3, req.items().get(0).amount());
    }

    @Test
    void rejectsBadItemsTakes() {
        assertThrows(BadRequest.class, () -> TakeRequests.parseItems("{\"uuid\":\"" + U + "\",\"items\":[]}"));
        assertThrows(BadRequest.class, () -> TakeRequests.parseItems(
                "{\"uuid\":\"" + U + "\",\"items\":[{\"id\":\"a:b\",\"amount\":0}]}"));
        assertThrows(BadRequest.class, () -> TakeRequests.parseItems(
                "{\"uuid\":\"" + U + "\",\"items\":[{\"amount\":1}]}"));
    }
}
