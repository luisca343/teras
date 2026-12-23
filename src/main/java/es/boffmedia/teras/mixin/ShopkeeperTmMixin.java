package es.boffmedia.teras.mixin;

import com.pixelmonmod.pixelmon.api.shop.ShopItem;
import com.pixelmonmod.pixelmon.client.gui.npc.ShopkeeperScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.ArrayList;
import java.util.List;

/** Pixelmon 9.4.3 narrows Galar TM numbers to bytes in shop packets.
 * The client's canSell check compares NBT types. Restore the original short
 * on display copies only, before the screen groups sellable rows.
 */
@Mixin(value = ShopkeeperScreen.class, remap = false)
abstract class ShopkeeperTmMixin {
    @ModifyArg(method = "<init>", index = 0, at = @At(value = "INVOKE",
            target = "Lcom/pixelmonmod/pixelmon/client/gui/npc/AbstractShopScreen;<init>(Ljava/util/List;Z)V"))
    private static List<ShopItem> teras$galarRows(List<ShopItem> rows) {
        List<ShopItem> display = null;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            var stack = row.itemStack();
            if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("pixelmon:tm_gen8")) continue;
            var data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null) continue;
            var tag = data.copyTag();
            if (!tag.contains("tm", Tag.TAG_BYTE) || !tag.getBoolean("Gen9Offset")) continue;
            short number = tag.getShort("tm");
            if (number < 0 || number > 99) continue;
            tag.putShort("tm", number);
            var copy = stack.copy();
            copy.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            if (display == null) display = new ArrayList<>(rows);
            display.set(i, new ShopItem(row.uuid(), copy, row.buyPrice(), row.sellPrice()));
        }
        return display == null ? rows : display;
    }
}
