package es.boffmedia.teras.client.roads;

import com.google.gson.Gson;
import es.boffmedia.teras.Teras;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import java.util.List;
import java.util.function.BiConsumer;
import static es.boffmedia.teras.client.roads.RoadNavigator.*;

@EventBusSubscriber(modid = Teras.MOD_ID, value = Dist.CLIENT)
public final class RoadGps {
    /**
     * Where a route ends: a node, or a point on a road that stands for a car. For a point the trip ends on foot
     * at (walkX, walkZ); the walk leg is {@link State#WALK} until the player is within four blocks of it.
     */
    public record Target(String kind, String label, Cell cell, double x, double z, double walkX, double walkZ) {
        public static Target node(String label, Cell cell) { return new Target("node", label, cell, 0, 0, 0, 0); }
        public static Target vehicle(String label, double x, double z, double carX, double carZ) {
            return new Target("vehicle", label, null, x, z, carX, carZ);
        }
        RoadNavigator navigator(MapData data) {
            return cell != null ? new RoadNavigator(data, cell) : RoadNavigator.atPoint(data, x, z);
        }
    }

    private static final Gson JSON = new Gson();
    static MapData network;
    static String status = "";
    private static Target goal;
    private static RoadNavigator navigator;
    private static Guide guide;
    private static boolean waiting, walking;
    private static int epoch, tick, refreshAt, arrivedAt;
    private static long trips, trip;
    private RoadGps() {}

    private static final List<Runnable> pending = new java.util.ArrayList<>();

    /**
     * Runs {@code then} on the game thread once a network is loaded, refreshing first when there is none or when
     * {@code version} names another one. The phone asks for previews without any route active, so it cannot rely on
     * the tick refresh. {@code then} always runs exactly once; it re-checks the network itself.
     */
    public static void withNetwork(String version, Runnable then) {
        if (network != null && (version == null || version.equals(network.version()))) { then.run(); return; }
        pending.add(then);
        if (!waiting) refresh();
    }

    private static void flushPending() {
        var ready = new java.util.ArrayList<>(pending);
        pending.clear();
        ready.forEach(Runnable::run);
    }

    static void refresh() {
        if (waiting) return;
        waiting = true;
        status = "Consultando la red…";
        int request = epoch;
        BiConsumer<String,String> callback = (raw,error) -> {
            if (request != epoch) { flushPending(); return; }
            waiting = false;
            refreshAt = tick + 200;
            try {
                if (error != null) throw new IllegalStateException(error);
                MapData data = JSON.fromJson(raw, MapData.class);
                if (data == null || data.nodes() == null || data.links() == null) throw new IllegalStateException();
                network = data;
                status = data.nodes().isEmpty() ? "Sin destinos registrados" : "";
                if (goal != null) reroute(data);
            } catch (RuntimeException invalid) {
                network = null;
                navigator = null; overlay.accept(List.of());
                status = error == null ? "Red no disponible" : error;
                guide = Guide.of("GPS en espera", -1, status, State.WAITING);
            }
            flushPending();
        };
        RoadNetwork.request("", raw -> callback.accept(raw,null), (status,error) -> callback.accept(null,error));
    }

    private static void reroute(MapData data) {
        try {
            navigator = goal.navigator(data);
        } catch (IllegalArgumentException gone) {
            stop();
            status = "El destino ya no existe";
        }
    }

    private static java.util.function.Consumer<List<Cell>> overlay = path -> {};
    public static void onRoute(java.util.function.Consumer<List<Cell>> listener) { overlay = listener; }
    public static boolean active() { return goal != null; }
    static Target goal() { return goal; }
    static Guide guide() { return guide; }
    static long trip() { return trip; }
    /** What is left of the active route from (x, z), oriented towards the destination; empty without a route. */
    static List<Cell> remaining(double x, double z) {
        return navigator == null ? List.of() : navigator.trace(x, z);
    }

    /** Starts a trip and returns its id. Throws when the network cannot route the target. */
    static long start(Target target, double x, double z) {
        navigator = target.navigator(network);
        goal = target;
        walking = false;
        arrivedAt = 0;
        guide = compute(x, z);
        trip = ++trips;
        return trip;
    }

    public static void stop() {
        overlay.accept(List.of());
        goal = null; navigator = null; guide = null;
        walking = false; arrivedAt = 0; trip = 0;
    }

    /** Whether the arrival notice has been shown for the ten seconds that end a route (decision E). */
    static boolean arrivalOver(int arrivedAt, int tick) {
        return tick - arrivedAt >= 200;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        RoadParking.reset();
        epoch++;
        waiting = false;
        network = null;
        stop();
        flushPending();
    }

    @SubscribeEvent
    public static void update(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        tick++;
        RoadTicker.tick(mc);

        if (mc.level == null || mc.level.dimension() != Level.OVERWORLD) {
            if (goal != null || network != null || waiting) {
                epoch++;
                waiting = false;
                network = null;
                stop();
            }
            return;
        }
        if (goal == null || mc.player == null) return;
        if (tick % 5 == 0) {
            if (tick >= refreshAt) refresh();
            if (navigator != null) {
                guide = compute(mc.player.getX(), mc.player.getZ());
                if (tick % 20 == 0) overlay.accept(navigator.trace(mc.player.getX(), mc.player.getZ()));
            }
        }
        // Has llegado stays on screen for ten seconds, then the route ends (decision E).
        if (guide != null && guide.state() == State.ARRIVED) {
            if (arrivedAt == 0) arrivedAt = tick;
            if (arrivalOver(arrivedAt, tick)) stop();
        } else arrivedAt = 0;
    }

    private static Guide compute(double x, double z) {
        Guide route = navigator.guide(x, z);
        if (goal.cell() == null && (walking || route.state() == State.WALK)) {
            walking = true;
            long metres = Math.round(Math.hypot(x - goal.walkX(), z - goal.walkZ()));
            if (metres <= 4) return new Guide("Has llegado", 0, goal.label(), State.ARRIVED, Maneuver.ARRIVE, 0, 0, "", "");
            return new Guide("Continúa a pie", (int) metres, "", State.WALK, Maneuver.ARRIVE, 0, (int) metres, "", "");
        }
        return route;
    }
}
