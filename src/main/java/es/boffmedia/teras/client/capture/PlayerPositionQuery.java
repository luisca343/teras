package es.boffmedia.teras.client.capture;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import es.boffmedia.teras.mcef.JsQueryCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Serves {@code getPlayerPosition}: the player's feet block and dimension, for the Notes quick capture.
 * Hops to the client thread because the query arrives on a CEF thread.
 */
public final class PlayerPositionQuery {
    private PlayerPositionQuery() {}

    private static final Gson GSON = new Gson();

    public static void handle(JsQueryCallback callback) {
        Minecraft.getInstance().execute(() -> {
            try {
                LocalPlayer player = Minecraft.getInstance().player;
                if (player == null) {
                    callback.failure(0, "No player in a world");
                    return;
                }
                JsonObject response = new JsonObject();
                response.addProperty("x", player.blockPosition().getX());
                response.addProperty("y", player.blockPosition().getY());
                response.addProperty("z", player.blockPosition().getZ());
                response.addProperty("dimension", player.level().dimension().location().toString());
                callback.success(GSON.toJson(response));
            } catch (Exception e) {
                callback.failure(0, "Error getting player position: " + e.getMessage());
            }
        });
    }
}
