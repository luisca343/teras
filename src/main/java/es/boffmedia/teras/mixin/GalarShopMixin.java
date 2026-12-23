package es.boffmedia.teras.mixin;

import com.pixelmonmod.pixelmon.api.shop.ShopItem;
import com.pixelmonmod.pixelmon.enums.TMType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ShopItem.class, remap = false)
abstract class GalarShopMixin {
    @Shadow public abstract ItemStack itemStack();

    // Pixelmon 9.4.3 omits Gen9Offset on recorded Galar TMs. The number
    // already matches the shop (00-99). Supply only the missing marker on
    // a comparison copy, keeping the original stack for settlement and retry.
    @ModifyVariable(method = "canSell", at = @At("HEAD"), argsOnly = true)
    private ItemStack teras$compareRecordedGalarTm(ItemStack held) {
        var offer = itemStack();
        if (!ItemStack.isSameItem(offer, held) || !held.is(TMType.TM8.getItem())) return held;
        var actual = held.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (actual.contains("Gen9Offset") || !actual.contains("tm", Tag.TAG_SHORT)) return held;
        short number = actual.getShort("tm");
        if (number < 0 || number > 99) return held;

        var expected = offer.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!expected.contains("Gen9Offset", Tag.TAG_BYTE) || expected.getByte("Gen9Offset") != 1
                || !expected.contains("tm", Tag.TAG_SHORT) || expected.getShort("tm") != number) return held;

        actual.putBoolean("Gen9Offset", true);
        var copy = held.copy();
        copy.set(DataComponents.CUSTOM_DATA, CustomData.of(actual));
        return copy;
    }
}
