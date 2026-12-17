package es.boffmedia.teras.client.roads;

import es.boffmedia.teras.karts.vehicle.RoadDrive;
import es.boffmedia.teras.karts.vehicle.RoadVehicles;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import java.nio.file.Path;
import java.util.UUID;

/** The client-tick side of the garage: reads the car the player is in and the speed-limit signs. Minecraft-facing. */
final class RoadTicker {
    private RoadTicker() {}

    private static double lastX, lastZ, lastHeadingX, lastHeadingZ;
    private static int clock;

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.level.dimension() != Level.OVERWORLD) {
            if (RoadParking.isOpen()) RoadParking.reset();
            return;
        }
        if (!RoadParking.isOpen()) RoadParking.open(garageFile(mc));
        var car = RoadVehicles.read(mc.player);
        if (RoadParking.observe(car, mc.isPaused())) {
            clock = 0;
            lastHeadingX = lastHeadingZ = 0;
        }
        if (car != null && clock++ % 5 == 0) readSigns(mc, car);
    }

    private static Path garageFile(Minecraft mc) {
        String server = mc.getCurrentServer() == null ? String.valueOf(mc.getSingleplayerServer() == null
            ? mc.level : mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT))
            : mc.getCurrentServer().ip;
        UUID key = UUID.nameUUIDFromBytes((mc.player.getUUID() + "@" + server).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return mc.gameDirectory.toPath().resolve("teras/garage").resolve(key + ".json");
    }

    // The sign faces oncoming traffic. Ignore parallel traffic and the far side of the road.
    private static void readSigns(Minecraft mc, RoadDrive car) {
        double dx = car.x() - lastX, dz = car.z() - lastZ;
        if (dx * dx + dz * dz > 225 || car.forwardX() * lastHeadingX + car.forwardZ() * lastHeadingZ < 0) RoadParking.setLimit(0);
        lastX = car.x(); lastZ = car.z();
        if (car.gear() < 0 || car.kmh() < 1) return;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        int y = mc.player.getBlockY(), x = (int) Math.floor(car.x()), z = (int) Math.floor(car.z());
        var facing = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        double closest = Double.POSITIVE_INFINITY;
        for (int i = -14; i <= 14; i++) for (int j = -14; j <= 14; j++) {
            double rx = x + i + .5 - car.x(), rz = z + j + .5 - car.z();
            double along = rx * car.forwardX() + rz * car.forwardZ();
            double right = rz * car.forwardX() - rx * car.forwardZ();
            if (right < .5 || right > 14 || along > 1.5 || along < -5 || Math.abs(along) >= closest) continue;
            for (int k = -1; k <= 5; k++) {
                pos.set(x + i, y + k, z + j);
                var state = mc.level.getBlockState(pos);
                if (state.isAir() || !state.hasProperty(facing)) continue;
                var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
                if (!key.getNamespace().equals("wingullroads")) continue;
                int value = switch (key.getPath()) { case "sign_40" -> 40; case "sign_70" -> 70; default -> 0; };
                var face = state.getValue(facing);
                if (value == 0 || face.getStepX() * car.forwardX() + face.getStepZ() * car.forwardZ() > -.48) continue;
                closest = Math.abs(along);
                RoadParking.setLimit(value);
                lastHeadingX = car.forwardX(); lastHeadingZ = car.forwardZ();
            }
        }
    }
}
