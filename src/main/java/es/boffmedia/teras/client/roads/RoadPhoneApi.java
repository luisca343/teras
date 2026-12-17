package es.boffmedia.teras.client.roads;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import es.boffmedia.teras.client.gui.PantallaSmartRotom;
import es.boffmedia.teras.karts.vehicle.RoadDrive;
import es.boffmedia.teras.client.roads.RoadNavigator.Cell;
import es.boffmedia.teras.client.roads.RoadNavigator.Guide;
import es.boffmedia.teras.client.roads.RoadNavigator.MapData;
import es.boffmedia.teras.client.roads.RoadNavigator.Node;
import es.boffmedia.teras.client.roads.RoadNavigator.Snap;
import es.boffmedia.teras.client.roads.RoadNavigator.State;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import java.security.SecureRandom;
import java.util.*;

/**
 * The client side of the SmartRotom garage and route contract (CONTRATO.md). Every method runs on the game
 * thread. Refusals are {@link Refused} with a stable code; nothing here exposes the mutable maps, and vehicle
 * references are random per session, never a UUID.
 */
public final class RoadPhoneApi {
    private RoadPhoneApi() {}

    /** A refusal the web receives as a 409 with this stable code. */
    public static final class Refused extends RuntimeException {
        public final String code;
        Refused(String code) {
            super(code, null, false, false);
            this.code = code;
        }
    }

    static final int LIST_LIMIT = 80;
    static final double WALK_REACH = 12, LINK_REACH = 48;

    private record Preview(String id, String version, RoadGps.Target target, UUID car) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<String, UUID> byRef = new HashMap<>();
    private static final Map<UUID, String> refOf = new HashMap<>();
    private static Preview preview;
    private static long previews;

    /** Clears the references and the pending preview. Called when the session ends (logout, dimension change). */
    static void forget() {
        byRef.clear();
        refOf.clear();
        preview = null;
    }

    // ---- guards ----

    /** Whether the SmartRotom phone is the open screen. A seam for tests; the game is the only production source. */
    static java.util.function.BooleanSupplier phoneOpen = () -> Minecraft.getInstance().screen instanceof PantallaSmartRotom;

    /** The player's X/Z, or null. A seam like {@link #phoneOpen}: unit tests run without Minecraft on the classpath. */
    static java.util.function.Supplier<double[]> playerXZ = () -> {
        try {
            var player = Minecraft.getInstance().player;
            return player == null ? null : new double[] {player.getX(), player.getZ()};
        } catch (LinkageError noGame) {
            return null;
        }
    };

    private static void requirePhone() {
        if (!phoneOpen.getAsBoolean()) throw new Refused("phone_closed");
    }

    private static MapData overworldNetwork() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.level.dimension() != Level.OVERWORLD) throw new Refused("not_overworld");
        MapData net = RoadGps.network;
        if (net == null) throw new Refused("no_network");
        return net;
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    private static int integer(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new Refused("bad_request");
        return e.getAsInt();
    }

    private static JsonObject object(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        if (e == null || !e.isJsonObject()) throw new Refused("bad_request");
        return e.getAsJsonObject();
    }

    // ---- references ----

    static String refFor(UUID id) {
        return refOf.computeIfAbsent(id, k -> {
            String ref;
            do {
                byte[] bytes = new byte[12];
                RANDOM.nextBytes(bytes);
                ref = java.util.HexFormat.of().formatHex(bytes);
            } while (byRef.containsKey(ref));
            byRef.put(ref, k);
            return ref;
        });
    }

    /** The owned car behind a reference. Unknown, revoked, foreign or no-longer-owned refs are refused alike. */
    static RoadDrive ownedByRef(String ref) {
        UUID id = ref == null ? null : byRef.get(ref);
        if (id == null || !RoadParking.owned(id)) throw new Refused("unknown_vehicle");
        return RoadParking.ownedCar(id);
    }

    // ---- operations ----

    public static JsonObject capabilities() {
        requirePhone();
        JsonObject out = new JsonObject();
        out.addProperty("contract", 1);
        out.addProperty("garage", true);
        out.addProperty("navigation", true);
        out.addProperty("marker", RoadParking.markAvailable());
        return out;
    }

    public static JsonObject garage() {
        requirePhone();
        var player = Minecraft.getInstance().player;
        if (player == null) throw new Refused("no_network");
        JsonObject out = new JsonObject();
        out.addProperty("revision", RoadParking.revision);
        if (!RoadParking.synced()) {
            out.addProperty("synced", false);
            out.addProperty("truncated", false);
            out.add("vehicles", new JsonArray());
            return out;
        }
        RoadDrive driving = RoadParking.current();
        List<RoadDrive> all = RoadParking.ownedCars();
        JsonArray vehicles = new JsonArray();
        for (RoadDrive car : visible(all, driving == null ? null : driving.id(), RoadParking::live)) {
            JsonObject v = new JsonObject();
            v.addProperty("ref", refFor(car.id()));
            v.addProperty("model", car.model());
            v.addProperty("live", RoadParking.live(car.id()));
            v.addProperty("driving", driving != null && driving.id().equals(car.id()));
            v.addProperty("marked", RoadParking.marked(car.id()));
            v.addProperty("pinned", RoadParking.pinned(car.id()));
            v.addProperty("x", Math.round(car.x()));
            v.addProperty("z", Math.round(car.z()));
            v.addProperty("distance", Math.round(Math.hypot(car.x() - player.getX(), car.z() - player.getZ())));
            vehicles.add(v);
        }
        out.addProperty("synced", true);
        out.addProperty("truncated", all.size() > LIST_LIMIT);
        out.add("vehicles", vehicles);
        return out;
    }

    public static JsonObject markSet(JsonObject payload) {
        requirePhone();
        RoadDrive car = ownedByRef(text(payload, "ref"));
        if (payload.get("marked") == null || !payload.get("marked").isJsonPrimitive()
                || !payload.get("marked").getAsJsonPrimitive().isBoolean()) throw new Refused("bad_request");
        if (integer(payload, "revision") != RoadParking.revision) throw new Refused("stale_revision");
        RoadParking.mark(car.id(), payload.get("marked").getAsBoolean());
        JsonObject out = new JsonObject();
        out.addProperty("ref", refFor(car.id()));
        out.addProperty("marked", RoadParking.marked(car.id()));
        out.addProperty("pinned", RoadParking.pinned(car.id()));
        out.addProperty("revision", RoadParking.revision);
        return out;
    }

    public static JsonObject preview(JsonObject payload) {
        requirePhone();
        MapData net = overworldNetwork();
        var player = Minecraft.getInstance().player;
        JsonObject d = object(payload, "destination");
        String kind = text(d, "kind");
        RoadGps.Target target;
        UUID carId = null;
        if ("node".equals(kind)) {
            if (!net.version().equals(text(d, "version"))) throw new Refused("stale_network");
            int index = integer(d, "index");
            if (index < 0 || index >= net.nodes().size()) throw new Refused("bad_request");
            Node node = net.nodes().get(index);
            String label = Objects.toString(node.label(), "");
            if (label.isBlank()) label = Objects.toString(node.code(), "");
            target = RoadGps.Target.node(label.isBlank() ? "Destino" : label, node.cell());
        } else if ("vehicle".equals(kind)) {
            RoadDrive car = ownedByRef(text(d, "ref"));
            Snap onRoad = RoadNavigator.snap(net, car.x(), car.z(), true);
            if (onRoad == null || onRoad.distance() > LINK_REACH) throw new Refused("no_access");
            target = RoadGps.Target.vehicle(car.model(), onRoad.px(), onRoad.pz(), car.x(), car.z());
            carId = car.id();
        } else throw new Refused("bad_request");

        reachable(net, player.getX(), player.getZ());
        RoadNavigator route = plan(net, target, player.getX(), player.getZ());
        Guide guide = route.guide(player.getX(), player.getZ());
        List<Cell> cells = route.trace(player.getX(), player.getZ());

        String id = Long.toString(++previews, 36);
        preview = new Preview(id, net.version(), target, carId);
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("version", net.version());
        JsonObject dest = new JsonObject();
        dest.addProperty("kind", target.kind());
        dest.addProperty("label", target.label());
        out.add("destination", dest);
        out.addProperty("from", guide.toward());
        out.addProperty("distance", guide.remaining());
        JsonArray path = new JsonArray();
        if (cells.isEmpty()) {
            path.add(Math.round(player.getX()));
            path.add(Math.round(player.getZ()));
        }
        for (Cell c : cells) {
            path.add(c.x());
            path.add(c.z());
        }
        out.add("path", path);
        if (carId != null) {
            JsonObject walk = new JsonObject();
            walk.addProperty("x", Math.round(target.walkX()));
            walk.addProperty("z", Math.round(target.walkZ()));
            walk.addProperty("distance", Math.round(Math.hypot(target.walkX() - target.x(), target.walkZ() - target.z())));
            out.add("walk", walk);
        }
        return out;
    }

    public static JsonObject start(JsonObject payload) {
        requirePhone();
        Preview pending = preview;
        String id = text(payload, "id");
        if (pending == null || id == null || !pending.id().equals(id)) throw new Refused("stale_preview");
        MapData net = overworldNetwork();
        if (!net.version().equals(pending.version())) throw new Refused("stale_network");
        if (pending.car() != null && !RoadParking.owned(pending.car())) throw new Refused("unknown_vehicle");
        var player = Minecraft.getInstance().player;
        reachable(net, player.getX(), player.getZ());
        plan(net, pending.target(), player.getX(), player.getZ());
        // Validated: the old trip stays active until this line, and the phone closes only after the answer.
        long trip = RoadGps.start(pending.target(), player.getX(), player.getZ());
        preview = null;
        JsonObject out = new JsonObject();
        out.addProperty("trip", trip);
        JsonObject dest = new JsonObject();
        dest.addProperty("kind", pending.target().kind());
        dest.addProperty("label", pending.target().label());
        out.add("destination", dest);
        return out;
    }

    public static JsonObject routeState() {
        requirePhone();
        JsonObject out = new JsonObject();
        if (!RoadGps.active()) {
            out.addProperty("active", false);
            return out;
        }
        RoadGps.Target goal = RoadGps.goal();
        Guide guide = RoadGps.guide() != null ? RoadGps.guide() : Guide.of("", -1, "", State.READY);
        out.addProperty("active", true);
        out.addProperty("trip", RoadGps.trip());
        JsonObject dest = new JsonObject();
        dest.addProperty("kind", goal.kind());
        dest.addProperty("label", goal.label());
        out.add("destination", dest);
        out.add("guide", wire(guide));
        // Additive (contract v1.1): the phone redraws the active route without asking for a new preview.
        double[] at = playerXZ.get();
        if (at != null) {
            JsonArray path = new JsonArray();
            for (var c : RoadGps.remaining(at[0], at[1])) { path.add(c.x()); path.add(c.z()); }
            out.add("path", path);
            JsonObject target = new JsonObject();
            boolean vehicle = goal.cell() == null;
            target.addProperty("x", vehicle ? Math.round(goal.walkX()) : goal.cell().x());
            target.addProperty("z", vehicle ? Math.round(goal.walkZ()) : goal.cell().z());
            out.add("target", target);
        }
        return out;
    }

    public static JsonObject stop(JsonObject payload) {
        requirePhone();
        long trip = integer(payload, "trip");
        boolean stopped = RoadGps.active() && trip == RoadGps.trip();
        if (stopped) RoadGps.stop();
        JsonObject out = new JsonObject();
        out.addProperty("stopped", stopped);
        return out;
    }

    /**
     * The garage rows in display order: the car being driven, then live cars, then the rest. The order inside each
     * group is the server order (List.sort is stable). At most LIST_LIMIT rows.
     */
    static List<RoadDrive> visible(List<RoadDrive> cars, UUID driving, java.util.function.Predicate<UUID> live) {
        var sorted = new ArrayList<>(cars);
        sorted.sort(Comparator.comparing((RoadDrive c) -> driving == null || !driving.equals(c.id()))
                .thenComparing((RoadDrive c) -> !live.test(c.id())));
        return List.copyOf(sorted.subList(0, Math.min(LIST_LIMIT, sorted.size())));
    }

    // ---- routing helpers ----

    private static void reachable(MapData net, double x, double z) {
        Snap near = RoadNavigator.snap(net, x, z, false);
        if (near == null || near.distance() > WALK_REACH) throw new Refused("off_road");
    }

    /** The navigator for the target, after checking the route is not closed or cut off from the player. */
    private static RoadNavigator plan(MapData net, RoadGps.Target target, double x, double z) {
        RoadNavigator route;
        try {
            route = target.navigator(net);
        } catch (IllegalArgumentException gone) {
            throw new Refused("unreachable");
        }
        State state = route.guide(x, z).state();
        if (state == State.NO_ROUTE || state == State.CLOSED) throw new Refused("unreachable");
        return route;
    }

    static JsonObject wire(Guide g) {
        JsonObject o = new JsonObject();
        o.addProperty("state", g.state().wire);
        if (g.maneuver() != null) o.addProperty("maneuver", g.maneuver().wire);
        if (g.exit() > 0) o.addProperty("exit", g.exit());
        if (g.distance() >= 0) o.addProperty("distance", g.distance());
        if (g.remaining() >= 0) o.addProperty("remaining", g.remaining());
        if (g.road() != null && !g.road().isBlank()) o.addProperty("road", g.road());
        if (g.toward() != null && !g.toward().isBlank()) o.addProperty("toward", g.toward());
        return o;
    }
}
