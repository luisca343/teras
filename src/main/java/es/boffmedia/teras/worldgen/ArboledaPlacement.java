package es.boffmedia.teras.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import es.boffmedia.teras.init.ArbolesUltra;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * One grove per square of {@code spacing} chunks, spread over the chunks within {@code radius} of its
 * middle. A rarity filter would scatter single trees instead, one chunk at a time.
 */
public class ArboledaPlacement extends PlacementModifier {

    public static final MapCodec<ArboledaPlacement> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.intRange(4, 4096).fieldOf("spacing").forGetter(grove -> grove.spacing),
            Codec.floatRange(0, 8).fieldOf("radius").forGetter(grove -> grove.radius),
            Codec.intRange(1, 64).fieldOf("count").forGetter(grove -> grove.count),
            Codec.INT.fieldOf("salt").forGetter(grove -> grove.salt)
    ).apply(instance, ArboledaPlacement::new));

    private final int spacing;
    private final float radius;
    private final int count;
    private final int salt;

    public ArboledaPlacement(int spacing, float radius, int count, int salt) {
        this.spacing = spacing;
        this.radius = radius;
        this.count = count;
        this.salt = salt;
    }

    @Override
    public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
        int x = SectionPos.blockToSectionCoord(pos.getX());
        int z = SectionPos.blockToSectionCoord(pos.getZ());
        int cellX = Math.floorDiv(x, spacing);
        int cellZ = Math.floorDiv(z, spacing);
        WorldgenRandom cell = new WorldgenRandom(new LegacyRandomSource(0));
        // Mixed, because salts in a row give the same first number, and every grove would pick the same column.
        cell.setLargeFeatureWithSalt(context.getLevel().getSeed(), cellX, cellZ, HashCommon.mix(salt));
        // Clear of the border, so that no grove is cut in two by the next square.
        int edge = Math.min((int) Math.ceil(radius), (spacing - 1) / 2);
        int dx = x - cellX * spacing - edge - cell.nextInt(spacing - 2 * edge);
        int dz = z - cellZ * spacing - edge - cell.nextInt(spacing - 2 * edge);
        return dx * dx + dz * dz > radius * radius ? Stream.empty() : IntStream.range(0, count).mapToObj(i -> pos);
    }

    @Override
    public PlacementModifierType<?> type() {
        return ArbolesUltra.GROVE.get();
    }
}
