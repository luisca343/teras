package es.boffmedia.teras.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A crafting table in another wood. Vanilla's menu closes itself unless the block is vanilla's own. */
public class MesaTrabajo extends CraftingTableBlock {

    private static final Component TITLE = Component.translatable("container.crafting");

    public MesaTrabajo(Properties props) {
        super(props);
    }

    @Override
    protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        ContainerLevelAccess access = ContainerLevelAccess.create(level, pos);
        return new SimpleMenuProvider((id, inventory, owner) -> new CraftingMenu(id, inventory, access) {
            @Override
            public boolean stillValid(Player player) {
                return stillValid(access, player, MesaTrabajo.this);
            }
        }, TITLE);
    }
}
