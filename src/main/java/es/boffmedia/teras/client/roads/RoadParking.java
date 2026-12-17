package es.boffmedia.teras.client.roads;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import es.boffmedia.teras.Teras;
import es.boffmedia.teras.karts.vehicle.RoadDrive;
import es.boffmedia.teras.karts.vehicle.RoadMeter;
import java.nio.file.*;
import java.util.*;

/**
 * Garage state: the car being driven, the saved history, the owner's cars from the server, marks and the
 * JourneyMap pin. Holds no Minecraft types; {@link RoadTicker} feeds it from the client tick.
 */
public final class RoadParking {
    public static double steering(double rate) {
        return current == null ? rate : RoadMeter.steering(rate, current.kmh());
    }
    private static final Map<UUID,RoadDrive> parked = new LinkedHashMap<>();
    private static RoadDrive current, pin;
    private static Path file;
    private static RoadMeter meter;
    private static int limit;
    private static final Gson JSON = new Gson();
    private RoadParking() {}

    private static final Map<UUID, RoadDrive> owned = new LinkedHashMap<>();
    private static final Set<UUID> live = new HashSet<>();
    /** Cars the player marked in the garage. Saved with the history; a mark on the pinned car is the JourneyMap pin. */
    private static final Set<UUID> marks = new LinkedHashSet<>();
    private static boolean synced;
    private static boolean markerReady;
    static int revision;

    public static void receive(String json) {
        var rows = JSON.fromJson(json, es.boffmedia.teras.karts.vehicle.RoadGarage.Spot[].class);
        var previous = Set.copyOf(owned.keySet());
        owned.clear();
        live.clear();
        for (var row : rows) {
            owned.put(row.car().id(), row.car());
            if (row.live()) live.add(row.car().id());
        }
        synced = true;
        revision++;
        if (pin != null && (previous.contains(pin.id()) || owned.containsKey(pin.id()))) {
            var next = owned.get(pin.id());
            if (!pin.equals(next)) pin(next);
        }
    }
    static boolean synced() { return synced; }
    static boolean owned(UUID id) { return owned.containsKey(id); }
    static RoadDrive ownedCar(UUID id) { return owned.get(id); }
    static List<RoadDrive> ownedCars() { return List.copyOf(owned.values()); }
    static boolean live(UUID id) { return live.contains(id); }
    static boolean marked(UUID id) { return marks.contains(id); }
    static boolean pinned(UUID id) { return pin != null && pin.id().equals(id); }
    static boolean markAvailable() { return markerReady; }
    static RoadDrive current() { return current; }
    static int limit() { return limit; }
    static void setLimit(int value) { limit = value; }
    static double metres() { return meter == null ? 0 : meter.metres(); }
    static boolean isOpen() { return file != null; }

    static List<RoadDrive> list() {
        var all = new LinkedHashMap<>(owned);
        parked.forEach(all::putIfAbsent);
        if (current != null) all.remove(current.id());
        return List.copyOf(all.values());
    }
    private static java.util.function.Predicate<RoadDrive> marker = car -> false;

    public static void onMarker(java.util.function.Predicate<RoadDrive> listener) {
        marker = listener;
        markerReady = true;
    }

    static boolean pin(RoadDrive car) {
        boolean shown = marker.test(car);
        pin = shown ? car : null;
        return shown;
    }

    /** Marks or unmarks an owned car. Marking pins it; unmarking the pinned car moves the pin to another mark, or none. */
    static void mark(UUID id, boolean on) {
        if (on) {
            marks.add(id);
            RoadDrive car = owned.get(id);
            if (car != null) pin(car);
        } else {
            marks.remove(id);
            if (pinned(id)) {
                pin(null);
                for (UUID other : marks) {
                    RoadDrive next = owned.get(other);
                    if (next != null && pin(next)) break;
                }
            }
        }
        save();
    }

    /** Opens the saved garage file of this player and server. */
    static void open(Path path) {
        file = path;
        load();
    }

    private static void load() {
        if (!Files.exists(file)) return;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file));
            // Old files are a bare array of cars; the current form wraps it with the marks.
            JsonElement cars = root.isJsonObject() ? root.getAsJsonObject().get("parked") : root;
            if (cars != null && cars.isJsonArray())
                for (RoadDrive car : JSON.fromJson(cars, RoadDrive[].class))
                    if (car != null && car.id() != null) parked.put(car.id(), car);
            if (root.isJsonObject() && root.getAsJsonObject().has("marks"))
                for (JsonElement id : root.getAsJsonObject().getAsJsonArray("marks")) marks.add(UUID.fromString(id.getAsString()));
        } catch (Exception e) { Teras.LOGGER.warn("Could not read parking",e); }
    }

    private static void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(),"park",".tmp");
            // Without marks the file stays in the old array form, so an older client still reads it.
            Object body = marks.isEmpty() ? parked.values() : Map.of("parked", parked.values(), "marks", marks);
            Files.writeString(temp,JSON.toJson(body));
            Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) { Teras.LOGGER.warn("Could not save parking",e); }
    }

    static void reset() {
        if (current != null) { parked.put(current.id(),current); save(); }
        if (pin != null) pin(null);
        current = null;
        parked.clear();
        owned.clear();
        live.clear();
        marks.clear();
        synced = false;
        revision++;
        file = null;
        RoadPhoneApi.forget();
    }

    /**
     * The car the player is in now, or null. Returns true when it is a different car from the last tick, so the
     * meter and sign reading restart. Parks the previous car and drops this one from the history it re-enters.
     */
    static boolean observe(RoadDrive car, boolean paused) {
        if (current != null && (car == null || !car.id().equals(current.id()))) {
            parked.put(current.id(),current);
            revision++;
            save();
            current = null;
        }
        if (car == null) return false;
        boolean fresh = current == null;
        if (fresh) {
            if (parked.remove(car.id()) != null) save();
            if (pin != null && pin.id().equals(car.id())) pin(null);
            revision++;
            meter = new RoadMeter();
            limit = 0;
        }
        current = car;
        if (!paused) meter.motion(car.kmh());
        return fresh;
    }

    static void forget(RoadDrive car) {
        if (pin != null && car.id().equals(pin.id())) pin(null);
        parked.remove(car.id());
        save();
    }
}
