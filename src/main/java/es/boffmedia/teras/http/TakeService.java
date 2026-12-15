package es.boffmedia.teras.http;

import es.boffmedia.teras.util.ItemResolver;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Server-thread removal for {@code /takeitems}. Must run on the server thread — inventories are game
 * state. Online players only, like {@link GiveService}: an offline player's inventory is not here to
 * remove from, and the backend treats a refusal as "not taken".
 */
final class TakeService {
    private TakeService() {}

    /**
     * Removes every requested item, <b>all or nothing</b>. Returns what was removed (the request, with
     * repeated ids merged), or {@code null} if the player is offline, an id is unknown, or the player
     * lacks any of it — in which case nothing was removed. Matches on item type; the main inventory
     * and offhand count, worn armor does not.
     */
    static List<TakeRequests.TakeItem> takeItems(MinecraftServer mc, TakeRequests.ItemsTake req) {
        ServerPlayer player = mc.getPlayerList().getPlayer(req.uuid());
        if (player == null) {
            return null;
        }
        Map<Item, Integer> wanted = new LinkedHashMap<>();
        Map<Item, String> ids = new LinkedHashMap<>();
        for (TakeRequests.TakeItem item : req.items()) {
            ItemStack probe = ItemResolver.resolve(item.id(), 1);
            if (probe == null) {
                return null;
            }
            wanted.merge(probe.getItem(), item.amount(), Integer::sum);
            ids.putIfAbsent(probe.getItem(), item.id());
        }
        List<ItemStack> slots = new ArrayList<>(player.getInventory().items);
        slots.addAll(player.getInventory().offhand);
        for (Map.Entry<Item, Integer> entry : wanted.entrySet()) {
            long held = 0;
            for (ItemStack stack : slots) {
                if (stack.is(entry.getKey())) {
                    held += stack.getCount();
                }
            }
            if (held < entry.getValue()) {
                return null;
            }
        }
        List<TakeRequests.TakeItem> taken = new ArrayList<>();
        for (Map.Entry<Item, Integer> entry : wanted.entrySet()) {
            int left = entry.getValue();
            for (ItemStack stack : slots) {
                if (left > 0 && stack.is(entry.getKey())) {
                    int used = Math.min(left, stack.getCount());
                    stack.shrink(used);
                    left -= used;
                }
            }
            taken.add(new TakeRequests.TakeItem(ids.get(entry.getKey()), entry.getValue()));
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        return taken;
    }
}
