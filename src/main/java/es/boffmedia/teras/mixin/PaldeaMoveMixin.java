package es.boffmedia.teras.mixin;

import com.pixelmonmod.pixelmon.enums.TMType;
import com.pixelmonmod.pixelmon.enums.technicalmoves.ITechnicalMove;
import com.pixelmonmod.pixelmon.items.TechnicalMoveItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TechnicalMoveItem.class, remap = false)
abstract class PaldeaMoveMixin {
    // Only the TM9 migration branch writes the offset. Pixelmon 9.4.3 then
    // looks up the stale zero-based id, causing inventoryTick to reroll TM001.
    @Inject(method = "getMove", cancellable = true, at = @At(value = "INVOKE",
            target = "Lcom/pixelmonmod/pixelmon/items/helpers/ItemHelper;modifyTagIfPresent(Lnet/minecraft/world/item/ItemStack;Ljava/util/function/Consumer;)V",
            shift = At.Shift.AFTER))
    private static void teras$readMigratedMove(ItemStack stack, CallbackInfoReturnable<ITechnicalMove> result) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !stack.is(TMType.TM9.getItem())) return;
        var tag = data.copyTag();
        if (tag.getBoolean("Gen9Offset")) {
            result.setReturnValue(ITechnicalMove.getMoveFor(TMType.TM9, tag.getShort("tm")));
        }
    }
}
