package es.boffmedia.teras.blocks;

import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** A log or bark block an axe can strip. Vanilla's own list of pairs is not open to mods. */
public class TroncoPelable extends RotatedPillarBlock {

    private final Supplier<? extends Block> stripped;

    public TroncoPelable(Properties props, Supplier<? extends Block> stripped) {
        super(props);
        this.stripped = stripped;
    }

    @Override
    public @Nullable BlockState getToolModifiedState(BlockState state, UseOnContext context,
                                                     ItemAbility ability, boolean simulate) {
        return ability == ItemAbilities.AXE_STRIP
                ? stripped.get().defaultBlockState().setValue(AXIS, state.getValue(AXIS))
                : super.getToolModifiedState(state, context, ability, simulate);
    }
}
