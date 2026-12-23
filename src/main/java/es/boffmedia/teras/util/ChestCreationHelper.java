package es.boffmedia.teras.util;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.dungeon.gear.GearSkins;
import es.boffmedia.teras.model.world.ObjetoMC;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Packs a darCaja grant into named chest items and gives them to a player. Port of the 1.16.5
 * {@code util.ChestCreationHelper}.
 *
 * <p>1.16.5 wrote the contents as a {@code BlockEntityTag} NBT compound. 1.21.1 carries them as
 * {@link DataComponents#CONTAINER}, which {@code BaseContainerBlockEntity} copies into the chest when
 * it is placed — so the chest still arrives full.</p>
 *
 * <p>Entries are validated for shape only. <b>Entitlement is the backend's call</b>: 1.16.5 took the
 * item list from the client and granted it, so any modified client could mint items. Nothing here
 * re-establishes that trust — the caller must have obtained this list from the backend.</p>
 */
public final class ChestCreationHelper {
    private ChestCreationHelper() {}

    /** Slots in one chest; a grant spanning more is split across several. */
    private static final int CHEST_SLOTS = 27;

    /** Ten chests' worth — a cap on how much one grant can spawn. */
    private static final int MAX_TOTAL_ITEMS = CHEST_SLOTS * 10;

    /**
     * Gives the chests to {@code uuidString} if that player is online, and logs a warning if not.
     *
     * <p>Resolving by uuid rather than holding a {@link ServerPlayer} is what the async grant path
     * needs: the backend call happens off-thread, and the player may be gone by the time it answers.
     * A grant lost that way is spent backend-side and is not redelivered — see {@code §7} of the
     * darCaja spec.</p>
     */
    public static void createAndGiveChests(String uuidString, List<ObjetoMC> objetos) {
        if (uuidString == null || uuidString.isEmpty() || objetos == null || objetos.isEmpty()) {
            Teras.LOGGER.warn("DarCaja: invalid uuid or empty object list");
            return;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(uuidString);
        } catch (IllegalArgumentException e) {
            Teras.LOGGER.error("DarCaja: invalid uuid '{}'", uuidString);
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            Teras.LOGGER.error("DarCaja: no server instance; cannot give chests to {}", uuid);
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(uuid);
        if (player == null) {
            Teras.LOGGER.warn("DarCaja: player {} is offline; {} item(s) not delivered", uuid, objetos.size());
            return;
        }
        createAndGiveChests(player, objetos);
    }

    /**
     * Gives {@code player} the chests holding {@code objetos}, silently doing nothing if none resolve.
     *
     * @return false when an object that must carry a skin could not be delivered whole: its skin is
     *         incomplete, it could not be stamped, or its stacks fall past the {@value #MAX_TOTAL_ITEMS}
     *         cap. Then NOTHING was given (every stack is checked and built before the first chest is
     *         handed over), so the caller leaves the claim unconfirmed and no paid piece is lost.
     */
    public static boolean createAndGiveChests(ServerPlayer player, List<ObjetoMC> objetos) {
        if (player == null || objetos == null || objetos.isEmpty()) {
            return true;
        }
        List<ItemStack> stacks = toStacks(objetos);
        if (stacks == null) {
            return false;
        }
        for (int from = 0; from < stacks.size(); from += CHEST_SLOTS) {
            List<ItemStack> caja = stacks.subList(from, Math.min(from + CHEST_SLOTS, stacks.size()));
            ItemHandlerHelper.giveItemToPlayer(player, createChestWithItems(caja));
        }
        return true;
    }

    /**
     * Resolves each entry to a stack via the shared {@link ItemResolver}, dropping ids it can't
     * resolve and capping the total at {@value #MAX_TOTAL_ITEMS} entries. Returns {@code null} when a
     * skin object could not be delivered whole with its skin (see {@link ObjetoMC#skinnedRefusal}).
     */
    private static List<ItemStack> toStacks(List<ObjetoMC> objetos) {
        String refusal = ObjetoMC.skinnedRefusal(objetos, ChestCreationHelper::stacksOf, MAX_TOTAL_ITEMS);
        if (refusal != null) {
            Teras.LOGGER.error("DarCaja: {}; delivery aborted, nothing given", refusal);
            return null;
        }
        List<ItemStack> stacks = new ArrayList<>();
        for (ObjetoMC objeto : objetos) {
            if (stacks.size() >= MAX_TOTAL_ITEMS) {
                Teras.LOGGER.warn("DarCaja payload exceeded {} items; truncating", MAX_TOTAL_ITEMS);
                break;
            }
            if (objeto == null) {
                continue;
            }
            if (objeto.skin() != null) {
                if (!addSkinned(stacks, objeto)) {
                    return null;
                }
                continue;
            }
            ItemStack stack = ItemResolver.resolve(objeto.id(), objeto.cantidad());
            if (stack != null) {
                ItemResolver.applyDisplay(stack, objeto.name(), null);
                stacks.add(stack);
            }
        }
        return stacks;
    }

    /**
     * Stacks an object becomes: a plain item one (none when unresolvable, it is dropped), a skin its
     * stack split. A skin is never counted as zero, so one sitting right at the cap is refused rather
     * than skipped by the truncation.
     */
    private static int stacksOf(ObjetoMC objeto) {
        Item item = ItemResolver.item(objeto.id());
        if (objeto.skin() == null) {
            return item == null ? 0 : 1;
        }
        return item == null ? 1 : ObjetoMC.splitCounts(objeto.cantidad(), item.getDefaultMaxStackSize()).size();
    }

    /**
     * The carrier item split by its own max stack size, each stack stamped with the skin. An
     * unresolvable carrier or a stamp that fails (AW absent, unknown type) fails the whole object:
     * a plain carrier without its skin would be a spent, worthless item.
     */
    private static boolean addSkinned(List<ItemStack> stacks, ObjetoMC objeto) {
        if (!objeto.skin().complete()) {
            return false;
        }
        Item item = ItemResolver.item(objeto.id());
        if (item == null) {
            return false;
        }
        for (int n : ObjetoMC.splitCounts(objeto.cantidad(), item.getDefaultMaxStackSize())) {
            if (stacks.size() >= MAX_TOTAL_ITEMS) {
                // ObjetoMC.skinnedRefusal already refused this grant; never confirm a truncated skin delivery.
                Teras.LOGGER.error("DarCaja: skin '{}' past the {}-stack cap; delivery aborted",
                        objeto.skin().id(), MAX_TOTAL_ITEMS);
                return false;
            }
            ItemStack stack = new ItemStack(item, n);
            if (!GearSkins.applySkin(stack, objeto.skin().id(), objeto.skin().type())) {
                Teras.LOGGER.error("DarCaja: could not stamp skin '{}' ({}); delivery aborted",
                        objeto.skin().id(), objeto.skin().type());
                return false;
            }
            ItemResolver.applyDisplay(stack, objeto.name(), null);
            stacks.add(stack);
        }
        return true;
    }

    /** A chest holding {@code items}, named so the player can tell it apart from a plain chest. */
    private static ItemStack createChestWithItems(List<ItemStack> items) {
        ItemStack chest = new ItemStack(Items.CHEST);
        chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        chest.set(DataComponents.CUSTOM_NAME,
                Component.literal("Paquete").withStyle(ChatFormatting.AQUA));
        return chest;
    }
}
