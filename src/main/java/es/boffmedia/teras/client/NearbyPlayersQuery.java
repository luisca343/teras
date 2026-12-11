package es.boffmedia.teras.client;

import es.boffmedia.teras.client.NearbyPlayers.Entry;
import es.boffmedia.teras.mcef.JsQueryCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.List;

/** The {@code getNearbyPlayers} mcefQuery handler; the rules live in {@link NearbyPlayers}. */
public final class NearbyPlayersQuery {
    private NearbyPlayersQuery() {}

    public static void handleGetNearbyPlayers(JsQueryCallback callback) {
        Minecraft.getInstance().execute(() -> {
            try {
                LocalPlayer self = Minecraft.getInstance().player;
                if (self == null || Minecraft.getInstance().level == null) {
                    callback.success("[]");
                    return;
                }
                List<Entry> candidates = new ArrayList<>();
                for (AbstractClientPlayer other : Minecraft.getInstance().level.players()) {
                    if (other == self || other.isSpectator() || other.isInvisible()) {
                        continue;
                    }
                    candidates.add(new Entry(other.getGameProfile().getName(), other.distanceTo(self)));
                }
                callback.success(NearbyPlayers.toJson(NearbyPlayers.select(candidates)));
            } catch (Exception e) {
                callback.failure(0, "getNearbyPlayers failed: " + e.getMessage());
            }
        });
    }
}
