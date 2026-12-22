package es.boffmedia.teras.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A park bench. Benches side by side and facing one way are a single long one, and only its two
 * ends carry the iron legs. {@code left} and {@code right} are the bench's own: one facing north has
 * its left to the west.
 */
public class BancoParque extends Mueble {

    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");

    public BancoParque(Properties props) {
        super(props, 0, 0, 1, 16, 9, 14);
        registerDefaultState(defaultBlockState().setValue(LEFT, false).setValue(RIGHT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LEFT, RIGHT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return join(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour,
                                     LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return join(super.updateShape(state, direction, neighbour, level, pos, neighbourPos), level, pos);
    }

    private BlockState join(BlockState state, BlockGetter level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        return state.setValue(LEFT, continues(level, pos.relative(facing.getCounterClockWise()), facing))
                .setValue(RIGHT, continues(level, pos.relative(facing.getClockWise()), facing));
    }

    private boolean continues(BlockGetter level, BlockPos pos, Direction facing) {
        BlockState neighbour = level.getBlockState(pos);
        return neighbour.is(this) && neighbour.getValue(FACING) == facing;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        return Asiento.sit(level, pos, player, state.getValue(FACING));
    }
}
