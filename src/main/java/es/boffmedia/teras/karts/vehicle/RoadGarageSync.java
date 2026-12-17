package es.boffmedia.teras.karts.vehicle;

import com.google.gson.Gson;
import es.boffmedia.teras.Teras;
import es.boffmedia.teras.karts.vehicle.iv.IvKartVehicleService;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

/** World-scoped last sightings. No chunk loads, vehicle creation or client-supplied ownership. */
@EventBusSubscriber(modid = Teras.MOD_ID)
public final class RoadGarageSync {
    private static final Gson JSON = new Gson();
    public record Update(String json) implements CustomPacketPayload {
        public static final Type<Update> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Teras.MOD_ID,"owned_cars"));
        public static final StreamCodec<io.netty.buffer.ByteBuf, Update> CODEC =
                StreamCodec.composite(ByteBufCodecs.stringUtf8(32767), Update::json, Update::new);
        public Type<Update> type() { return TYPE; }
    }

    private static final class Data extends SavedData {
        final RoadGarage garage;
        final Map<UUID,String> last = new HashMap<>();
        Data(RoadGarage garage) { this.garage = garage; }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putByteArray("cars", garage.serialize().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return tag;
        }
    }

    @SubscribeEvent
    public static void sync(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 20 != 0 || !KartVehicles.isImmersiveVehiclesLoaded()) return;
        var level = server.overworld();
        var data = level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(
                () -> new Data(new RoadGarage()),
                (tag, provider) -> new Data(RoadGarage.restore(new String(tag.getByteArray("cars"), java.nio.charset.StandardCharsets.UTF_8)))), "teras_road_garage");
        var loaded = IvKartVehicleService.loadedCars(level);
        if (data.garage.reconcile(loaded)) data.setDirty();
        if (data.garage.expire(loaded.keySet(), car -> level.isPositionEntityTicking(
                net.minecraft.core.BlockPos.containing(car.x(),64,car.z())))) data.setDirty();
        Set<UUID> online = new HashSet<>();
        for (var player : level.players()) {
            if (!player.connection.hasChannel(Update.TYPE)) continue;
            UUID id = player.getUUID();
            online.add(id);
            String json = JSON.toJson(data.garage.owned(id, loaded.keySet()));
            if (!json.equals(data.last.put(id,json)) || server.getTickCount() % 200 == 0)
                PacketDistributor.sendToPlayer(player,new Update(json));
        }
        data.last.keySet().retainAll(online);
    }
}
