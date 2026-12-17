package es.boffmedia.teras.karts.vehicle;

import java.util.UUID;
import es.boffmedia.teras.Teras;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import es.boffmedia.teras.karts.vehicle.iv.IvKartVehicleService;

@EventBusSubscriber(modid = Teras.MOD_ID)
public final class RoadVehicles {
    @SubscribeEvent
    public static void load(LevelEvent.Load event) {
        if (KartVehicles.isImmersiveVehiclesLoaded()) IvKartVehicleService.tuneRoadEngine();
    }
    public static RoadDrive read(net.minecraft.world.entity.Entity rider) {
        return rider.isPassenger() && KartVehicles.isImmersiveVehiclesLoaded()
            ? IvKartVehicleService.snapshot(rider) : null;
    }
}
