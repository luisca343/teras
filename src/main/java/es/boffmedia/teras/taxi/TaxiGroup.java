package es.boffmedia.teras.taxi;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The group half of the taxi: who is standing near a driver, and moving a driver plus their
 * passengers in one go. <b>Server thread only</b> — every method reads or changes game state.
 *
 * <p>The driver travels first. If they cannot (offline, no safe arrival, in a dungeon run) nobody
 * moves, so the caller can charge nothing. Passengers are re-checked against the driver's position
 * <i>before</i> anyone moves, and each one is then moved through {@link TaxiTeleport#travel} with
 * the same safe-arrival rules as a solo trip. A passenger who is left behind never blocks the
 * others: the backend charges only for the ones reported {@code ok}.</p>
 */
public final class TaxiGroup {
    private TaxiGroup() {}

    /** A player standing near the driver. */
    public record Nearby(UUID uuid, String name, double distance) {}

    /** What happened to one passenger. */
    public enum PassengerOutcome {
        OK("ok"),
        OFFLINE("offline"),
        TOO_FAR("too_far"),
        UNSAFE("unsafe"),
        BUSY("busy");

        private final String wire;

        PassengerOutcome(String wire) {
            this.wire = wire;
        }

        public String wire() {
            return wire;
        }
    }

    public record PassengerResult(UUID uuid, PassengerOutcome outcome) {}

    /** The driver's own result and, only when the driver travelled, one entry per passenger. */
    public record GroupResult(TaxiTeleport.Result driver, List<PassengerResult> passengers) {}

    /**
     * Players in the driver's level within {@code radius} blocks (horizontal), excluding the driver.
     *
     * @return {@code null} when the driver is not on the server
     */
    public static List<Nearby> nearby(MinecraftServer mc, UUID driverUuid, double radius) {
        ServerPlayer driver = mc.getPlayerList().getPlayer(driverUuid);
        if (driver == null) {
            return null;
        }
        List<Nearby> out = new ArrayList<>();
        for (ServerPlayer other : mc.getPlayerList().getPlayers()) {
            if (other == driver || other.level() != driver.level()) {
                continue;
            }
            double distance = horizontal(driver, other);
            if (distance <= radius) {
                out.add(new Nearby(other.getUUID(), other.getGameProfile().getName(), distance));
            }
        }
        return out;
    }

    /**
     * Moves the driver, then every passenger still within {@code radius} of where the driver stood.
     * A non-{@code OK} driver result means nobody was moved and the passenger list is empty.
     */
    public static GroupResult travel(MinecraftServer mc, TaxiStop stop, UUID driverUuid,
                                     List<UUID> passengerUuids, double radius) {
        ServerPlayer driver = mc.getPlayerList().getPlayer(driverUuid);
        if (driver == null) {
            return new GroupResult(TaxiTeleport.Result.OFFLINE, List.of());
        }

        // Decide who is in range BEFORE the driver moves: afterwards everyone is "far away".
        List<PassengerResult> results = new ArrayList<>();
        List<ServerPlayer> inRange = new ArrayList<>();
        for (UUID id : passengerUuids) {
            ServerPlayer passenger = mc.getPlayerList().getPlayer(id);
            if (passenger == null) {
                results.add(new PassengerResult(id, PassengerOutcome.OFFLINE));
            } else if (passenger == driver || passenger.level() != driver.level()
                    || horizontal(driver, passenger) > radius) {
                results.add(new PassengerResult(id, PassengerOutcome.TOO_FAR));
            } else {
                inRange.add(passenger);
            }
        }

        TaxiTeleport.Result driverResult = TaxiTeleport.travel(driver, stop);
        if (driverResult != TaxiTeleport.Result.OK) {
            return new GroupResult(driverResult, List.of());
        }

        for (ServerPlayer passenger : inRange) {
            results.add(new PassengerResult(passenger.getUUID(), switch (TaxiTeleport.travel(passenger, stop)) {
                case OK -> PassengerOutcome.OK;
                case OFFLINE -> PassengerOutcome.OFFLINE;
                case UNSAFE -> PassengerOutcome.UNSAFE;
                case BUSY -> PassengerOutcome.BUSY;
            }));
        }
        return new GroupResult(driverResult, results);
    }

    private static double horizontal(ServerPlayer a, ServerPlayer b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }
}
