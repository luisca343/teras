package es.boffmedia.teras.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import es.boffmedia.teras.init.FormacionesUltra;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Ice, crystal, mushrooms or rock drawn layer by layer in its own JSON, turned and mirrored at random.
 *
 * <p>The first layer is the ground itself, which some of these replace. Nothing else that is already
 * there gives way except grass, flowers and water: a tree or a wall in the middle and there is no
 * formation. {@code tools/ultra_formations.py} draws the shapes.</p>
 */
public class FormacionFeature extends Feature<FormacionFeature.Config> {

    /** In a shape, whatever the ground is made of where the formation stands. */
    public static final String GROUND_HERE = "#";
    /** How far a formation is propped up on a slope. */
    private static final int ROOT = 4;
    /** The layer of the shape that takes the place of the ground. */
    private static final int SUNK = 1;
    private static final int FLAGS = Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE;

    public FormacionFeature(Codec<Config> codec) {
        super(codec);
    }

    /** {@code root} is what props it up on a slope; without one, each column goes on down as it is. */
    public record Config(Map<String, BlockState> blocks, Optional<String> root, List<ArbolFeature.Forma> shapes)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.unboundedMap(Codec.string(1, 1), BlockState.CODEC).fieldOf("blocks").forGetter(Config::blocks),
                Codec.string(1, 1).optionalFieldOf("root").forGetter(Config::root),
                ExtraCodecs.nonEmptyList(ArbolFeature.Forma.CODEC.listOf()).fieldOf("shapes").forGetter(Config::shapes)
        ).apply(instance, Config::new));
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        RandomSource random = context.random();
        Config config = context.config();
        return build(context.level(), context.origin(), config,
                config.shapes().get(random.nextInt(config.shapes().size())),
                Rotation.getRandom(random), random.nextBoolean());
    }

    /** All or nothing: one that does not fit leaves the ground as it was. */
    public static boolean build(WorldGenLevel level, BlockPos origin, Config config, ArbolFeature.Forma shape,
                                Rotation rotation, boolean mirrored) {
        BlockState ground = level.getBlockState(origin.below());
        if (!ground.is(FormacionesUltra.GROUND)
                || origin.getY() + shape.layers().size() >= level.getMaxBuildHeight()) {
            return false;
        }
        Map<BlockPos, BlockState> pieces = new LinkedHashMap<>();
        Set<Long> columns = new HashSet<>();
        int hidden = 0;
        for (int layer = 0; layer < shape.layers().size(); layer++) {
            List<String> rows = shape.layers().get(layer);
            int y = layer - SUNK;
            for (int row = 0; row < rows.size(); row++) {
                String line = rows.get(row);
                for (int column = 0; column < line.length(); column++) {
                    BlockState state = state(config, line.substring(column, column + 1), ground);
                    if (state == null) {
                        continue;
                    }
                    BlockPos pos = origin.offset(
                            ArbolFeature.turn(column - shape.x(), y, row - shape.z(), 0, rotation, mirrored));
                    BlockState there = level.getBlockState(pos);
                    boolean lowest = columns.add(BlockPos.asLong(pos.getX(), 0, pos.getZ())) && y <= 0;
                    if (gives(there)) {
                        pieces.put(pos, turn(state, rotation, mirrored));
                        if (lowest && !root(level, pos, config.root().map(key -> state(config, key, ground))
                                .orElse(state), pieces)) {
                            return false;
                        }
                    } else if (!there.is(FormacionesUltra.GROUND)) {
                        return false;
                    } else if (y < 0 && gives(level.getBlockState(pos.above()))) {
                        pieces.put(pos, turn(state, rotation, mirrored));
                    } else {
                        hidden++;
                    }
                }
            }
        }
        if (hidden * 4 > pieces.size()) {
            return false;
        }
        put(level, pieces);
        return true;
    }

    private static void put(WorldGenLevel level, Map<BlockPos, BlockState> pieces) {
        Map<BlockPos, BlockState> buds = new HashMap<>();
        pieces.forEach((pos, state) -> {
            if (state.getBlock() instanceof AmethystClusterBlock) {
                buds.put(pos, state);
            } else {
                level.setBlock(pos, state, FLAGS);
            }
        });
        // Once there is something for them to grow on.
        buds.forEach((pos, state) -> {
            if (state.canSurvive(level, pos)) {
                level.setBlock(pos, state.setValue(BlockStateProperties.WATERLOGGED,
                        level.getFluidState(pos).getType() == Fluids.WATER), FLAGS);
            }
        });
        pieces.forEach((pos, state) -> {
            // A mushroom shows its pores only where it is cut, so two that touch have no skin between them.
            if (state.getBlock() instanceof HugeMushroomBlock) {
                level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), FLAGS);
            }
            clearHalfPlants(level, pos.above(), pieces);
            clearHalfPlants(level, pos.below(), pieces);
        });
    }

    /** What was growing where the formation now stands may have left its other half behind. */
    private static void clearHalfPlants(WorldGenLevel level, BlockPos start, Map<BlockPos, BlockState> pieces) {
        for (BlockPos pos = start; !pieces.containsKey(pos); pos = pos.above()) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.liquid() || !gives(state)
                    || state.canSurvive(level, pos) && !(state.getBlock() instanceof DoublePlantBlock)) {
                return;
            }
            level.setBlock(pos, state.getFluidState().createLegacyBlock(), FLAGS);
        }
    }

    private static BlockState state(Config config, String key, BlockState ground) {
        return key.equals(GROUND_HERE) ? ground : config.blocks().get(key);
    }

    private static BlockState turn(BlockState state, Rotation rotation, boolean mirrored) {
        return (mirrored ? state.mirror(Mirror.FRONT_BACK) : state).rotate(rotation);
    }

    private static boolean gives(BlockState state) {
        return state.isAir() || state.is(FormacionesUltra.GIVES_WAY)
                || state.canBeReplaced() && (state.getFluidState().isEmpty()
                        || state.getFluidState().getType() == Fluids.WATER);
    }

    private static boolean root(WorldGenLevel level, BlockPos foot, BlockState with, Map<BlockPos, BlockState> pieces) {
        BlockPos pos = foot;
        for (int i = 0; i <= ROOT; i++) {
            pos = pos.relative(Direction.DOWN);
            BlockState there = level.getBlockState(pos);
            if (!gives(there)) {
                return there.is(FormacionesUltra.GROUND);
            }
            pieces.put(pos, with);
        }
        return false;
    }
}
