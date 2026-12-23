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
abstract class PaldeaShopMixin {
    @Shadow public abstract ItemStack itemStack();

    // Both the screen and the server call canSell. Match the offer's numeric
    // type on a temporary copy so Pixelmon still checks all other components.
    @ModifyVariable(method = "canSell", at = @At("HEAD"), argsOnly = true)
    private ItemStack teras$comparePaldeaNumber(ItemStack held) {
        var offer = itemStack();
        if (!ItemStack.isSameItem(offer, held) || !held.is(TMType.TM9.getItem())) return held;
        var expected = offer.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var actual = held.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!expected.contains("Gen9Offset", Tag.TAG_BYTE) || expected.getByte("Gen9Offset") != 1
                || !actual.contains("Gen9Offset", Tag.TAG_BYTE) || actual.getByte("Gen9Offset") != 1) return held;
        boolean mixed = expected.contains("tm", Tag.TAG_BYTE) && actual.contains("tm", Tag.TAG_SHORT)
                || expected.contains("tm", Tag.TAG_SHORT) && actual.contains("tm", Tag.TAG_BYTE);
        if (!mixed || actual.getShort("tm") < 1 || actual.getShort("tm") != expected.getShort("tm")) return held;

        actual.put("tm", expected.get("tm"));
        var copy = held.copy();
        copy.set(DataComponents.CUSTOM_DATA, CustomData.of(actual));
        return copy;
    }
}
