package es.boffmedia.teras.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import es.boffmedia.teras.init.ArbolesUltra;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * A tree drawn layer by layer in its own JSON, turned and mirrored at random.
 *
 * <p>The leaves carry the distance to their log already worked out, so nothing withers on the first
 * tick. {@code tools/ultra_trees.py} draws the shapes and works that out.</p>
 */
public class ArbolFeature extends Feature<ArbolFeature.Config> {

    /** How far a root reaches down for ground on a slope. */
    private static final int ROOT = 6;
    /** Below this height a trunk may be sunk in the slope behind it. */
    private static final int SUNK = 2;
    /** Vanilla's flags for trees: tell the client and the neighbours, but do not reshape the block. */
    private static final int FLAGS = Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE;

    public ArbolFeature(Codec<Config> codec) {
        super(codec);
    }

    /** Rows of characters: a layer from the ground up, a row to the south, a character to the east. */
    public record Forma(int x, int z, List<List<String>> layers) {
        public static final Codec<Forma> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("x").forGetter(Forma::x),
                Codec.INT.fieldOf("z").forGetter(Forma::z),
                Codec.STRING.listOf().listOf().fieldOf("layers").forGetter(Forma::layers)
        ).apply(instance, Forma::new));
    }

    /** {@code wide} turns the tree about the middle of a two by two instead of about one block. */
    public record Config(Map<String, BlockState> blocks, boolean wide, List<Forma> shapes)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.unboundedMap(Codec.string(1, 1), BlockState.CODEC).fieldOf("blocks").forGetter(Config::blocks),
                Codec.BOOL.optionalFieldOf("wide", false).forGetter(Config::wide),
                ExtraCodecs.nonEmptyList(Forma.CODEC.listOf()).fieldOf("shapes").forGetter(Config::shapes)
        ).apply(instance, Config::new));
    }

    private record Pieza(BlockPos pos, BlockState state) {}

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        RandomSource random = context.random();
        Config config = context.config();
        return grow(context.level(), context.origin(), config,
                config.shapes().get(random.nextInt(config.shapes().size())),
                Rotation.getRandom(random), random.nextBoolean());
    }

    /** All or nothing: a tree that does not fit leaves the ground as it was. */
    public static boolean grow(WorldGenLevel level, BlockPos origin, Config config, Forma shape,
                               Rotation rotation, boolean mirrored) {
        if (!level.getBlockState(origin.below()).is(ArbolesUltra.GROUND)
                || origin.getY() + shape.layers().size() >= level.getMaxBuildHeight()) {
            return false;
        }
        List<Pieza> logs = new ArrayList<>();
        List<Pieza> crown = new ArrayList<>();
        List<Pieza> hanging = new ArrayList<>();
        int hidden = 0;
        for (int y = 0; y < shape.layers().size(); y++) {
            List<String> layer = shape.layers().get(y);
            for (int row = 0; row < layer.size(); row++) {
                String line = layer.get(row);
                for (int column = 0; column < line.length(); column++) {
                    BlockState state = config.blocks().get(line.substring(column, column + 1));
                    if (state == null) {
                        continue;
                    }
                    BlockPos pos = origin.offset(turn(column - shape.x(), y, row - shape.z(),
                            config.wide() ? 1 : 0, rotation, mirrored));
                    BlockState there = level.getBlockState(pos);
                    if (state.getBlock() instanceof RotatedPillarBlock) {
                        if (free(there)) {
                            if (touchesAnotherTree(level, pos)) {
                                return false;
                            }
                            logs.add(new Pieza(pos, state.rotate(level, pos, rotation)));
                        } else if (y >= SUNK) {
                            return false;
                        }
                        if (y == 0 && !root(level, pos, state, logs)) {
                            return false;
                        }
                    } else if (state.canOcclude() || state.getBlock() instanceof LeavesBlock) {
                        if (free(there) && !there.is(BlockTags.LEAVES)) {
                            crown.add(new Pieza(pos, state));
                        } else {
                            hidden++;
                        }
                    } else if (there.isAir()) {
                        hanging.add(new Pieza(pos, state));
                    }
                }
            }
        }
        if (hidden * 4 > crown.size()) {
            return false;
        }
        logs.forEach(piece -> level.setBlock(piece.pos(), piece.state(), FLAGS));
        crown.forEach(piece -> level.setBlock(piece.pos(), piece.state(), FLAGS));
        // From the top, so that each one finds the one it hangs from.
        hanging.sort(Comparator.comparingInt(piece -> -piece.pos().getY()));
        hanging.removeIf(piece -> {
            boolean loose = !piece.state().canSurvive(level, piece.pos())
                    || level.isEmptyBlock(piece.pos().above()) && level.isEmptyBlock(piece.pos().below());
            if (!loose) {
                level.setBlock(piece.pos(), piece.state(), FLAGS);
            }
            return loose;
        });
        hanging.forEach(piece -> level.setBlock(piece.pos(),
                Block.updateFromNeighbourShapes(piece.state(), level, piece.pos()), FLAGS));
        return true;
    }

    private static BlockPos turn(int x, int y, int z, int wide, Rotation rotation, boolean mirrored) {
        int east = mirrored ? wide - x : x;
        return switch (rotation) {
            case NONE -> new BlockPos(east, y, z);
            case CLOCKWISE_90 -> new BlockPos(wide - z, y, east);
            case CLOCKWISE_180 -> new BlockPos(wide - east, y, wide - z);
            case COUNTERCLOCKWISE_90 -> new BlockPos(z, y, wide - east);
        };
    }

    private static boolean free(BlockState state) {
        return state.isAir() || state.is(BlockTags.REPLACEABLE_BY_TREES);
    }

    /** Carries a leg of the trunk down to the ground. */
    private static boolean root(WorldGenLevel level, BlockPos foot, BlockState log, List<Pieza> logs) {
        BlockPos.MutableBlockPos pos = foot.mutable();
        BlockState upright = log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        for (int i = 0; i <= ROOT; i++) {
            if (!free(level.getBlockState(pos.move(Direction.DOWN)))) {
                return true;
            }
            logs.add(new Pieza(pos.immutable(), upright));
        }
        return false;
    }

    private static boolean touchesAnotherTree(WorldGenLevel level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(pos.relative(side)).is(BlockTags.LOGS)) {
                return true;
            }
        }
        return false;
    }
}
