package es.boffmedia.teras.economy.pixelmon;

import com.pixelmonmod.pixelmon.Pixelmon;
import com.pixelmonmod.pixelmon.api.events.ShopEvent;
import com.pixelmonmod.pixelmon.api.pokemon.item.pokeball.PokeBallRegistry;
import com.pixelmonmod.pixelmon.api.shop.ShopBuilder;
import com.pixelmonmod.pixelmon.api.shop.ShopItem;
import com.pixelmonmod.pixelmon.init.registry.PixelmonStatisticsRegistry;
import com.pixelmonmod.pixelmon.items.PokeBallPart;
import es.boffmedia.teras.Teras;
import es.boffmedia.teras.economy.EconomyStore;
import es.boffmedia.teras.mixin.ShopPlayerSave;
import es.boffmedia.teras.util.net.SmartRotomService;
import es.boffmedia.teras.util.net.SmartRotomService.ShopReceipt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * One pending order per player, kept in the same save as the inventory. Only
 * the HTTP call runs off-thread. The volatile session is disposable on logout:
 * replaying the saved operation recovers the original decision from Starbank.
 */
public final class ShopSettlement {
    private static final String KEY = "teras:starbank_shop";
    private static final String STAT_KEY = "teras:starbank_shop_stat";
    private static final Map<UUID, ShopSettlement> ACTIVE = new HashMap<>();
    private final UUID operation;
    private final ShopBuilder shop;
    private final ShopItem row;
    private CompletableFuture<ShopReceipt> response;
    private EconomyStore.ShopAttempt attempt;
    private int delay;
    private int backoff = 40;
    private boolean notified;

    private ShopSettlement(UUID operation, ShopBuilder shop, ShopItem row) {
        this.operation = operation;
        this.shop = shop;
        this.row = row;
    }

    private static CompoundTag persisted(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static void save(ServerPlayer player) {
        ((ShopPlayerSave) player.server.getPlayerList()).teras$saveShopPlayer(player);
    }

    private static String label(String value) {
        return value.substring(0, value.offsetByCodePoints(0, Math.min(96, value.codePointCount(0, value.length()))));
    }

    static void start(ServerPlayer player, ShopBuilder shop, ItemStack stack, boolean buy, long price, String npc) {
        var id = player.getUUID();
        CompoundTag root = persisted(player);
        if (root.contains(KEY) || !EconomyStore.isLoaded(id)) {
            player.sendSystemMessage(Component.literal("Espera a que Starbank confirme tu saldo."));
            return;
        }
        ShopItem row = shop.items().stream().filter(r -> buy
                ? r.isPurchasable() && ItemStack.isSameItemSameComponents(r.itemStack(), stack)
                : r.canSell(stack)).findFirst().orElseThrow();
        Inventory inventory = player.getInventory();
        int count = stack.getCount();
        ListTag items = new ListTag();
        Map<Integer, Integer> reserved = new HashMap<>();
        if (buy) {
            count = Math.min(count, capacity(inventory, stack));
            if (count == 0 || !EconomyStore.has(id, BigDecimal.valueOf(price * count))) {
                player.sendSystemMessage(Component.literal("Falta espacio en el inventario o saldo para la compra."));
                return;
            }
            items.add(pack(player, stack, count));
            if (count >= 10 && PokeBallPart.getPokeBall(stack)
                    .filter(ball -> PokeBallRegistry.POKE_BALL.getValueUnsafe().is(ball)).isPresent()) {
                items.add(pack(player, PokeBallRegistry.PREMIER_BALL.getValueUnsafe().getBallItem(), 1));
            }
        } else {
            // Escrow the actual components of every stack, including equipped items.
            int left = count;
            for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
                ItemStack held = inventory.getItem(i);
                if (held.isEmpty() || !row.canSell(held)) continue;
                int take = Math.min(left, held.getCount());
                reserved.put(i, take);
                items.add(pack(player, held, take));
                left -= take;
            }
            if (left != 0) return;
        }

        UUID operation = UUID.randomUUID();
        CompoundTag order = new CompoundTag();
        order.putUUID("operation", operation);
        order.putBoolean("buy", buy);
        order.putString("npc", label(npc));
        order.putString("item", label(stack.getHoverName().getString()));
        order.putLong("price", price);
        order.putInt("count", count);
        order.put("items", items);
        if (!EconomyStore.lockShop(id, operation, false)) return;
        reserved.forEach((slot, amount) -> inventory.removeItem(slot, amount));
        root.put(KEY, order);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, root);
        player.inventoryMenu.broadcastChanges();
        save(player);
        ShopSettlement state = new ShopSettlement(operation, shop, row);
        ACTIVE.put(id, state);
        state.send(id, order);
    }

    private static CompoundTag pack(ServerPlayer player, ItemStack stack, int count) {
        CompoundTag item = new CompoundTag();
        item.put("stack", stack.copyWithCount(1).save(player.registryAccess()));
        item.putInt("remaining", count);
        return item;
    }

    private static int room(ItemStack held, ItemStack item) {
        if (held.isEmpty()) return item.getMaxStackSize();
        if (!ItemStack.isSameItemSameComponents(held, item)) return 0;
        return Math.max(0, held.getMaxStackSize() - held.getCount());
    }

    private static int capacity(Inventory inventory, ItemStack item) {
        return inventory.items.stream().mapToInt(held -> room(held, item)).sum();
    }

    /** Keep any remainder in player data. Never drop it or let creative mode void it. */
    private static boolean deliver(ServerPlayer player, ListTag items) {
        Inventory inv = player.getInventory();
        while (!items.isEmpty()) {
            CompoundTag entry = items.getCompound(0);
            var decoded = ItemStack.parse(player.registryAccess(), entry.get("stack"));
            if (decoded.isEmpty()) return false;
            ItemStack item = decoded.get();
            int left = entry.getInt("remaining");
            for (int pass = 0; pass < 2 && left > 0; pass++) {
                for (int i = 0; i < inv.items.size() && left > 0; i++) {
                    ItemStack held = inv.getItem(i);
                    if (held.isEmpty() != (pass == 1)) continue;
                    int move = Math.min(left, room(held, item));
                    if (move == 0) continue;
                    inv.setItem(i, item.copyWithCount(held.getCount() + move));
                    left -= move;
                    entry.putInt("remaining", left);
                }
            }
            if (left > 0) return false;
            items.remove(0);
        }
        return true;
    }

    private void send(UUID id, CompoundTag order) {
        String item = order.getString("item");
        String npc = order.getString("npc");
        boolean buy = order.getBoolean("buy");
        long price = order.getLong("price");
        int count = order.getInt("count");
        attempt = EconomyStore.shopAttempt(id);
        response = CompletableFuture.supplyAsync(() ->
                SmartRotomService.settleShop(operation, id, buy, npc, item, price, count),
                EconomyStore::runOrdered).exceptionally(error -> null);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) resume(player);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) resume(player);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && ACTIVE.containsKey(player.getUUID())) {
            resume(player);
        }
    }

    static void resume(ServerPlayer player) {
        CompoundTag root = persisted(player);
        ShopStatProgress pending = pendingStat(root);
        if (pending != null) reconcileStat(player, root, pending);
        if (!root.contains(KEY)) return;
        CompoundTag order = root.getCompound(KEY);
        UUID id = player.getUUID();
        UUID key = order.getUUID("operation");
        if (!EconomyStore.lockShop(id, key, true)) return;
        ShopSettlement state = ACTIVE.computeIfAbsent(id, ignored -> new ShopSettlement(key, null, null));
        if (!player.isAlive() || !state.operation.equals(key)) return;
        if (state.delay > 0) {
            state.delay--;
            return;
        }
        if (state.response == null) {
            state.send(id, order);
            return;
        }
        if (!state.response.isDone()) return;
        ShopReceipt receipt = state.response.join();
        // An external balance push could be newer than the receipt. Replay to
        // obtain a current balance without touching the ledger again.
        if (receipt == null || EconomyStore.shopAttempt(id) != state.attempt) {
            state.response = null;
            state.delay = state.backoff;
            state.backoff = Math.min(600, state.backoff * 2);
            if (!state.notified) {
                player.sendSystemMessage(Component.literal("Starbank pendiente. Tu operación se recuperará automáticamente."));
                state.notified = true;
            }
            return;
        }
        boolean buy = order.getBoolean("buy");
        // Accepted purchase or rejected sale: release the saved items to the player.
        if (receipt.accepted() == buy) {
            boolean done = deliver(player, order.getList("items", Tag.TAG_COMPOUND));
            player.inventoryMenu.broadcastChanges();
            if (!done) {
                if (!order.getBoolean("waiting")) {
                    player.sendSystemMessage(Component.literal("Libera espacio para recibir los objetos pendientes."));
                    order.putBoolean("waiting", true);
                    save(player);
                }
                state.delay = 20;
                return;
            }
        }
        // A push during delivery invalidates this receipt too. Delivered stacks
        // have already been removed from the saved list and cannot be granted twice.
        if (!EconomyStore.finishShop(id, state.attempt, receipt.balance())) {
            state.response = null;
            return;
        }
        root.remove(KEY);
        ACTIVE.remove(id);
        if (!receipt.accepted()) {
            save(player);
            player.sendSystemMessage(Component.literal("Starbank ha rechazado la operación. No se ha realizado el intercambio."));
            return;
        }
        // Only paid units count. The items list may also have included a free Premier Ball.
        int count = order.getInt("count");
        int current = player.getStats().getValue(Stats.CUSTOM, statId(buy));
        ShopStatProgress progress = ShopStatProgress.forOrder(key, buy, current, count);
        stageStat(root, progress);
        save(player);
        // Pixelmon normally credits the stat in its Post listener. A restored order has
        // no live shop: never recreate its callbacks or issue another reward.
        if (state.shop != null) state.post(player, buy, count);
        reconcileStat(player, root, progress);
    }

    private static void stageStat(CompoundTag root, ShopStatProgress progress) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("operation", progress.operation());
        tag.putBoolean("buy", progress.buy());
        tag.putInt("target", progress.target());
        root.put(STAT_KEY, tag);
    }

    private static ShopStatProgress pendingStat(CompoundTag root) {
        if (!root.contains(STAT_KEY, Tag.TAG_COMPOUND)) return null;
        CompoundTag tag = root.getCompound(STAT_KEY);
        if (!tag.hasUUID("operation") || !tag.contains("buy", Tag.TAG_BYTE)
                || !tag.contains("target", Tag.TAG_INT)) return null;
        return new ShopStatProgress(tag.getUUID("operation"), tag.getBoolean("buy"), tag.getInt("target"));
    }

    private static ResourceLocation statId(boolean buy) {
        return (buy ? PixelmonStatisticsRegistry.ITEMS_PURCHASED : PixelmonStatisticsRegistry.ITEMS_SOLD).get();
    }

    private static void reconcileStat(ServerPlayer player, CompoundTag root, ShopStatProgress progress) {
        ResourceLocation stat = statId(progress.buy());
        int missing = progress.missing(player.getStats().getValue(Stats.CUSTOM, stat));
        if (missing > 0) player.awardStat(stat, missing);
        // Persist the counter before a later player save can retire the checkpoint.
        player.getStats().save();
        if (progress.equals(pendingStat(root))) root.remove(STAT_KEY);
    }

    private void post(ServerPlayer player, boolean buy, int count) {
        try {
            var handler = buy ? shop.purchaseHandler() : shop.sellHandler();
            if (handler != null) handler.accept(player, row);
            ItemStack item = row.itemStack().copyWithCount(count);
            if (buy) Pixelmon.EVENT_BUS.post(new ShopEvent.Purchase.Post(player, shop, item));
            else Pixelmon.EVENT_BUS.post(new ShopEvent.Sell.Post(player, shop, item));
        } catch (RuntimeException error) {
            Teras.LOGGER.warn("Post-shop callback failed after confirming {}", operation, error);
        }
    }
}
