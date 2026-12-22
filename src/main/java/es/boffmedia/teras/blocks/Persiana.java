package es.boffmedia.teras.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A slatted blind. It hangs against the wall behind it and never swings: opening it only tilts the
 * slats. A column of them is one blind, so all of it tilts at once and only the top one has a rail.
 */
public class Persiana extends Mueble {

    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    /** Whether there is more of the same blind above. */
    public static final BooleanProperty EXTENSION = BooleanProperty.create("extension");

    public Persiana(Properties props) {
        super(props, 0, 0, 13, 16, 16, 16);
        registerDefaultState(defaultBlockState().setValue(OPEN, false).setValue(EXTENSION, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN, EXTENSION);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        for (Direction vertical : Direction.Plane.VERTICAL) {
            BlockPos next = context.getClickedPos().relative(vertical);
            if (continues(context.getLevel(), next, state)) {
                state = state.setValue(OPEN, context.getLevel().getBlockState(next).getValue(OPEN));
            }
        }
        return state.setValue(EXTENSION, continues(context.getLevel(), context.getClickedPos().above(), state));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return super.updateShape(state, direction, neighbour, level, pos, neighbourPos)
                .setValue(EXTENSION, continues(level, pos.above(), state));
    }

    private boolean continues(LevelReader level, BlockPos pos, BlockState state) {
        BlockState other = level.getBlockState(pos);
        return other.is(this) && other.getValue(FACING) == state.getValue(FACING);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!level.isClientSide) {
            boolean open = !state.getValue(OPEN);
            BlockPos top = pos;
            while (continues(level, top.above(), state)) {
                top = top.above();
            }
            for (BlockPos at = top; continues(level, at, state); at = at.below()) {
                level.setBlock(at, level.getBlockState(at).setValue(OPEN, open), Block.UPDATE_ALL);
            }
            level.playSound(null, pos, open ? SoundEvents.BAMBOO_WOOD_TRAPDOOR_OPEN
                    : SoundEvents.BAMBOO_WOOD_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 1.2F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
