package es.boffmedia.teras.karts.command;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.karts.vehicle.KartVehicles;
import es.boffmedia.teras.karts.vehicle.RoadMeter;
import es.boffmedia.teras.karts.vehicle.RoadFleet;
import es.boffmedia.teras.karts.vehicle.VehicleRef;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = Teras.MOD_ID)
public final class RoadMeterHud {
    private RoadMeterHud() {}
    private record Run(VehicleRef vehicle, RoadMeter meter, int limit) {}
    private static final Map<UUID, Run> active = new HashMap<>();

    static int start(ServerPlayer player, int limit) {
        var id = player.getUUID();
        if (limit == 0) {
            KartVehicles.get().vehicleOf(player).ifPresent(ref -> active.put(id, new Run(ref, new RoadMeter(), 0)));
            player.displayClientMessage(Component.literal("Medición detenida."), true);
            return 1;
        }
        var vehicle = KartVehicles.get().vehicleOf(player);
        if (vehicle.isEmpty()) {
            player.sendSystemMessage(Component.literal("Sube al vehículo de prueba para comenzar."));
            return 0;
        }
        active.put(id, new Run(vehicle.get(), new RoadMeter(), limit));
        return 1;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        int tick = event.getServer().getTickCount();
        if (tick % 5 != 0) return;
        var service = KartVehicles.get();
        if (!service.available()) return;
        // Automatic display moved to the minimap. Keep explicit diagnostic runs.
        active.entrySet().removeIf(entry -> {
            var player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            var run = entry.getValue();
            if (player == null
                    || !service.vehicleOf(player).filter(run.vehicle()::equals).isPresent()) return true;
            if (run.limit() == 0) return false;
            var point = service.positionOf(run.vehicle()).orElse(null);
            if (point == null) return true;
            var meter = run.meter();
            long speed = Math.round(meter.sample(point.x, point.z, tick));
            player.displayClientMessage(Component.literal(speed + " / " + run.limit() + " km/h  ·  "
                    + Math.round(meter.metres()) + " m  ·  Máx. " + Math.round(meter.peak()) + " km/h")
                    .withStyle(speed > run.limit() ? net.minecraft.ChatFormatting.GOLD : net.minecraft.ChatFormatting.WHITE), true);
            return false;
        });
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) { active.clear(); }
}
