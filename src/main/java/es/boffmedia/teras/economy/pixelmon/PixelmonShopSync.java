package es.boffmedia.teras.economy.pixelmon;

import com.pixelmonmod.pixelmon.Pixelmon;
import com.pixelmonmod.pixelmon.api.events.ShopEvent;
import com.pixelmonmod.pixelmon.api.shop.ShopBuilder;
import com.pixelmonmod.pixelmon.api.shop.ShopItem;
import es.boffmedia.teras.Teras;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;

/** Take ownership before Pixelmon changes either inventory or balance. */
public final class PixelmonShopSync {
    private PixelmonShopSync() {}

    private static boolean registered;

    public static void install() {
        if (registered) {
            return;
        }
        registered = true;
        NeoForge.EVENT_BUS.register(ShopSettlement.class);
        Pixelmon.EVENT_BUS.register(PixelmonShopSync.class);
        Teras.LOGGER.info("Teras shop sync installed (pixelmon)");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPurchasePre(ShopEvent.Purchase.Pre event) {
        prepare(event, event.getItem(), true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSellPre(ShopEvent.Sell.Pre event) {
        prepare(event, event.getItem(), false);
    }

    private static <E extends ShopEvent & ICancellableEvent> void prepare(E event, ItemStack item, boolean buy) {
        ServerPlayer player = event.getPlayer();
        if (player == null || event.isCanceled()) {
            return;
        }
        // Never allow the native optimistic transfer, even on invalid/ambiguous prices.
        event.setCanceled(true);
        double price = unitPrice(event.getShop(), item, buy);
        if (price <= 0 || price != Math.rint(price) || price > 9007199254740991L / item.getCount()) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal("No se pudo verificar el precio."));
            return;
        }
        String npc = event.getEntity() == null ? "Tienda" : event.getEntity().getName().getString();
        ShopSettlement.start(player, event.getShop(), item, buy, (long) price, npc);
    }

    /** Count is independent of the variant. A conflicting duplicate cannot identify a price. */
    private static double unitPrice(ShopBuilder shop, ItemStack item, boolean buy) {
        if (shop == null || item == null || item.isEmpty() || (!buy && !shop.sellable())) {
            return 0;
        }
        double result = 0;
        for (ShopItem row : shop.items()) {
            if (row == null || row.itemStack() == null || row.itemStack().isEmpty()) {
                continue;
            }
            if (buy ? !row.isPurchasable() || !ItemStack.isSameItemSameComponents(row.itemStack(), item)
                    : !row.canSell(item)) {
                continue;
            }
            double price = buy ? row.buyPrice() : row.sellPrice();
            if (!Double.isFinite(price) || price <= 0 || (result != 0 && result != price)) {
                return 0;
            }
            result = price;
        }
        return result;
    }
}
