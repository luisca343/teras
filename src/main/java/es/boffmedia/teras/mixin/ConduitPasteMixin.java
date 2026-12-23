package es.boffmedia.teras.mixin;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// EnderIO builds a conduit's network node in setLevel(), from the conduits it already holds. WorldEdit
// places the block first and loads its data second, so a pasted conduit never gets one and the server
// dies on the next tick, or when the chunk unloads. Loading data into a placed conduit now builds it.
@Pseudo
@Mixin(targets = "com.enderio.enderio.content.conduits.bundle.ConduitBundleBlockEntity", remap = false)
abstract class ConduitPasteMixin {
    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void teras$buildNodes(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        BlockEntity self = (BlockEntity) (Object) this;
        // Null while a chunk is loading: EnderIO calls setLevel() itself right after.
        if (self.getLevel() instanceof ServerLevel level) self.setLevel(level);
    }
}
