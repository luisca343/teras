package es.boffmedia.teras.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Half a block, standing up. It fills the half away from its front, and a second one completes it. */
public class LosaVertical extends Mueble {

    public static final BooleanProperty DOUBLE = BooleanProperty.create("double");

    public LosaVertical(Properties props) {
        super(props, 0, 0, 8, 16, 16, 16);
        registerDefaultState(defaultBlockState().setValue(DOUBLE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(DOUBLE);
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return !state.getValue(DOUBLE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(DOUBLE) ? Shapes.block() : super.getShape(state, level, pos, context);
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return !state.getValue(DOUBLE) && context.getItemInHand().is(asItem())
                && (!context.replacingClickedOnBlock() || context.getClickedFace() == state.getValue(FACING));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState there = context.getLevel().getBlockState(context.getClickedPos());
        return there.is(this) ? there.setValue(DOUBLE, true).setValue(WATERLOGGED, false)
                : super.getStateForPlacement(context);
    }
}
