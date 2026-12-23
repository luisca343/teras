package es.boffmedia.teras.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Save just the trading player, using the same snapshot as logout. */
@Mixin(PlayerList.class)
public interface ShopPlayerSave {
    @Invoker("save")
    void teras$saveShopPlayer(ServerPlayer player);
}
