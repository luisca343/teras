package es.boffmedia.teras.http;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The bodies of {@code POST /takepokemon} and {@code POST /takeitems} — the backend's
 * {@code PokemonTakeRequestDto} / {@code ItemsTakeRequestDto}, field names included.
 */
final class TakeRequests {
    private TakeRequests() {}

    record PokemonTake(UUID uuid, int box, int index, String expectedKey) {}

    record TakeItem(String id, int amount) {}

    record ItemsTake(UUID uuid, List<TakeItem> items) {}

    static PokemonTake parsePokemon(String body) {
        JsonObject json = JsonBody.object(body);
        UUID uuid = JsonBody.uuid(json);
        int box = JsonBody.integer(json, "box");
        int index = JsonBody.integer(json, "index");
        if (box < 0 || index < 0) {
            throw new JsonBody.BadRequest("'box' and 'index' must be 0 or more");
        }
        String key = JsonBody.string(json, "expectedKey");
        if (key == null || key.isBlank()) {
            throw new JsonBody.BadRequest("'expectedKey' is required");
        }
        return new PokemonTake(uuid, box, index, key);
    }

    static ItemsTake parseItems(String body) {
        JsonObject json = JsonBody.object(body);
        UUID uuid = JsonBody.uuid(json);
        JsonElement raw = json.get("items");
        if (raw == null || !raw.isJsonArray() || raw.getAsJsonArray().isEmpty()) {
            throw new JsonBody.BadRequest("'items' is required and cannot be empty");
        }
        List<TakeItem> items = new ArrayList<>();
        for (JsonElement element : raw.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                throw new JsonBody.BadRequest("'items' entries must be objects");
            }
            JsonObject entry = element.getAsJsonObject();
            String id = JsonBody.string(entry, "id");
            if (id == null || id.isBlank()) {
                throw new JsonBody.BadRequest("every item needs an 'id'");
            }
            int amount = JsonBody.integer(entry, "amount");
            if (amount < 1) {
                throw new JsonBody.BadRequest("item '" + id + "' needs an 'amount' of at least 1");
            }
            items.add(new TakeItem(id, amount));
        }
        return new ItemsTake(uuid, items);
    }
}
