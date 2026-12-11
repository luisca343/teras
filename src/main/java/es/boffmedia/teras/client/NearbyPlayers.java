package es.boffmedia.teras.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Selection and JSON for {@code getNearbyPlayers} (Starbank's "Cerca de ti"): up to {@value #MAX_RESULTS} other
 * players within {@value #RADIUS} blocks, nearest first, as {@code [{name, distance}]}.
 *
 * <p>Kept free of Minecraft classes so it is unit-testable; {@link NearbyPlayersQuery} feeds it. Client-side, so the candidates are the players in the client's level — only those inside the
 * server's entity tracking range (at most the render distance), which is also the only set of
 * players the local player could actually see. The level is the local player's own, so other
 * dimensions are excluded by construction. Spectators and invisible players are skipped. No uuids
 * and no coordinates leave the client.</p>
 */
public final class NearbyPlayers {
    private NearbyPlayers() {}

    public static final double RADIUS = 32.0;
    public static final int MAX_RESULTS = 8;

    private static final Gson GSON = new Gson();

    /** A candidate reduced to what the page may learn. */
    public record Entry(String name, double distance) {}

    /** Within-radius entries, nearest first, capped. Pure so it can be tested without a client. */
    public static List<Entry> select(List<Entry> candidates) {
        List<Entry> inRange = new ArrayList<>();
        for (Entry entry : candidates) {
            if (entry.distance() <= RADIUS) {
                inRange.add(entry);
            }
        }
        inRange.sort(Comparator.comparingDouble(Entry::distance));
        return inRange.size() > MAX_RESULTS ? new ArrayList<>(inRange.subList(0, MAX_RESULTS)) : inRange;
    }

    /** JSON array text: {@code [{"name":..,"distance":<int>}]}. */
    public static String toJson(List<Entry> entries) {
        JsonArray array = new JsonArray();
        for (Entry entry : entries) {
            JsonObject item = new JsonObject();
            item.addProperty("name", entry.name());
            item.addProperty("distance", (int) Math.round(entry.distance()));
            array.add(item);
        }
        return GSON.toJson(array);
    }
}
