package es.boffmedia.teras.karts.vehicle;

import com.google.gson.Gson;
import java.util.*;

public final class RoadGarage {
    private static final Gson JSON = new Gson();
    public record Entry(UUID owner, RoadDrive car) {}
    public record Spot(RoadDrive car, boolean live) {}
    private final Map<UUID, Entry> known = new LinkedHashMap<>();
    // Remove a stale sighting only after the old chunk has ticked without it for ten seconds.
    private final Map<UUID,Integer> missing = new HashMap<>();
    boolean expire(Set<UUID> live, java.util.function.Predicate<RoadDrive> ticking) {
        return known.entrySet().removeIf(row -> {
            UUID id = row.getKey();
            if (live.contains(id) || !ticking.test(row.getValue().car)) {
                missing.remove(id);
                return false;
            }
            if (missing.merge(id,1,Integer::sum) < 11) return false;
            missing.remove(id);
            return true;
        });
    }

    boolean reconcile(Map<UUID, Entry> loaded) {
        boolean changed = false;
        for (var entry : loaded.values()) {
            UUID id = entry.car.id();
            if (entry.owner == null) {
                missing.remove(id);
                changed |= known.remove(id) != null;
            }
            else changed |= !entry.equals(known.put(id, entry));
        }
        return changed;
    }

    List<Spot> owned(UUID owner, Set<UUID> live) {
        return known.values().stream().filter(e -> owner.equals(e.owner))
                .map(e -> new Spot(e.car, live.contains(e.car.id())))
                .sorted(Comparator.comparing(Spot::live).reversed()).limit(80).toList();
    }

    String serialize() { return JSON.toJson(known.values()); }
    static RoadGarage restore(String json) {
        var garage = new RoadGarage();
        for (Entry e : JSON.fromJson(json, Entry[].class))
            if (e != null && e.owner != null && e.car != null && e.car.id() != null)
                garage.known.put(e.car.id(), e);
        return garage;
    }

}
