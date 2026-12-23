package es.boffmedia.teras.blocks;

import com.mojang.serialization.MapCodec;
import es.boffmedia.teras.init.FormacionesUltra;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A small glowing mushroom. Bone meal makes it a big one, but only in Ultra Space. It does not spread. */
public class SetaBrillante extends BushBlock implements BonemealableBlock {

    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 12, 12);
    private static final float SUCCESS = 0.4F;
    /** One in so many comes out large, when there is room for it. */
    private static final int LARGE = 3;

    private final String formation;

    public SetaBrillante(String formation, Properties props) {
        super(props);
        this.formation = formation;
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return simpleCodec(props -> new SetaBrillante(formation, props));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(FormacionesUltra.GROUND);
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return level instanceof Level world && BroteUltra.grows(world);
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return random.nextFloat() < SUCCESS;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        if (BroteUltra.grows(level)) {
            grow(level, random, pos, state);
        }
    }

    /** Leaves the small one where it was if there is no room for either size. */
    public boolean grow(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        level.removeBlock(pos, false);
        if (random.nextInt(LARGE) == 0 && place(level, random, pos, true) || place(level, random, pos, false)) {
            return true;
        }
        level.setBlock(pos, state, Block.UPDATE_ALL);
        return false;
    }

    private boolean place(ServerLevel level, RandomSource random, BlockPos pos, boolean large) {
        return level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                .getHolder(FormacionesUltra.formation(formation, large))
                .map(feature -> feature.value().place(level, level.getChunkSource().getGenerator(), random, pos))
                .orElse(false);
    }
}
