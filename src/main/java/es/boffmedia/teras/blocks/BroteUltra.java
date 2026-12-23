package es.boffmedia.teras.blocks;

import es.boffmedia.teras.init.ArbolesUltra;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A sapling that only becomes a tree in Ultra Space. Anywhere else it can be planted, and stays a
 * sapling: these woods are not to be seen growing in the overworld.
 *
 * <p>It asks for no light, because Ultra Space has no sky light to give.</p>
 */
public class BroteUltra extends SaplingBlock {

    private static final int SLOWNESS = 7;

    public BroteUltra(TreeGrower grower, Properties props) {
        super(grower, props);
    }

    public TreeGrower grower() {
        return treeGrower;
    }

    public static boolean grows(Level level) {
        return level.dimension().location().equals(ArbolesUltra.ULTRA_SPACE);
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(ArbolesUltra.GROUND);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.isAreaLoaded(pos, 1) && random.nextInt(SLOWNESS) == 0) {
            advanceTree(level, pos, state, random);
        }
    }

    @Override
    public void advanceTree(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        if (grows(level)) {
            super.advanceTree(level, pos, state, random);
        }
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return level instanceof Level world && grows(world);
    }
}
