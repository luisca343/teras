package es.boffmedia.teras.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds WorldEditCUI's client tick until the mod has finished setting itself up.
 *
 * <p>WorldEditCUI 1.21.1+01 creates its controller in {@code FMLClientSetupEvent}, which runs inside
 * the first resource reload, but its tick handler dereferences it unconditionally. The game already
 * ticks behind the loading screen, so whichever comes first wins: with enough mods generating
 * resources at startup the tick does, and the game dies before the title screen.</p>
 *
 * <p>The flag is raised when {@code onGameInitDone} returns rather than when the controller is
 * assigned, because the method still initialises it afterwards. It is volatile because setup runs on
 * a loading worker and the tick on the render thread. The skipped ticks have no player, so nothing
 * is lost.</p>
 *
 * <p>Targeted by name: Teras does not compile against WorldEditCUI. {@link TerasMixinPlugin} skips
 * this when it is not installed.</p>
 */
@Pseudo
@Mixin(targets = "org.enginehub.worldeditcui.neoforge.NeoForgeModWorldEditCUI", remap = false)
public abstract class WorldEditCuiReadyMixin {

    @Unique
    private volatile boolean teras$ready;

    @Inject(method = "onGameInitDone", at = @At("RETURN"), remap = false)
    private void teras$markReady(Minecraft minecraft, CallbackInfo ci) {
        teras$ready = true;
    }

    @Inject(method = "onTick", at = @At("HEAD"), cancellable = true, remap = false)
    private void teras$waitUntilReady(Minecraft minecraft, CallbackInfo ci) {
        if (!teras$ready) {
            ci.cancel();
        }
    }
}
