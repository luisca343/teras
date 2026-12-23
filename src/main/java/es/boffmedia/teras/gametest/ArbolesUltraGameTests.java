package es.boffmedia.teras.gametest;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.blocks.BroteUltra;
import es.boffmedia.teras.blocks.EnredaderaGel;
import es.boffmedia.teras.init.ArbolesUltra;
import es.boffmedia.teras.init.BloquesPueblo;
import es.boffmedia.teras.worldgen.ArbolFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;
import java.util.Map;

/** The trees of Ultra Space: that they stand, keep their leaves, and stay out of the overworld. */
@GameTestHolder(Teras.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ArbolesUltraGameTests {
    private ArbolesUltraGameTests() {}

    private static final String CLEARING = "gametest_claro";
    private static final String TEMPLATE = "gametest_vacio";
    private static final BlockPos MIDDLE = new BlockPos(10, 2, 10);
    private static final int SIDE = 21;
    private static final int HEIGHT = 28;

    /** Every shape, every way it can be turned: whole, and with no leaf that would wither. */
    @GameTest(template = CLEARING, timeoutTicks = 400)
    public static void everyShapeStandsWhole(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String wood : ArbolesUltra.SAPLINGS.keySet()) {
            for (boolean grown : new boolean[] {false, true}) {
                ArbolFeature.Config config = config(helper, wood, grown);
                for (int i = 0; i < config.shapes().size(); i++) {
                    ArbolFeature.Forma shape = config.shapes().get(i);
                    long drawn = shape.layers().stream().flatMap(List::stream).flatMapToInt(String::chars)
                            .filter(c -> c != ' ').count();
                    Rotation rotation = Rotation.values()[i % 4];
                    for (boolean mirrored : new boolean[] {false, true}) {
                        String name = wood + (grown ? " grown " : " young ") + i + " " + rotation + " " + mirrored;
                        clear(helper);
                        helper.assertTrue(ArbolFeature.grow(level, helper.absolutePos(MIDDLE), config, shape,
                                rotation, mirrored), name + " did not grow");
                        helper.assertTrue(count(helper) == drawn, name + ": " + count(helper) + " of " + drawn);
                        checkLeaves(helper, name);
                    }
                }
            }
        }
        clear(helper);
        helper.succeed();
    }

    /** One sapling, then four: through the same grower the game calls. */
    @GameTest(template = CLEARING, timeoutTicks = 400)
    public static void saplingsBecomeTrees(GameTestHelper helper) {
        ArbolesUltra.SAPLINGS.forEach((wood, sapling) -> {
            Block log = BloquesPueblo.MADERAS.stream().filter(w -> w.id().equals(wood)).findFirst().orElseThrow()
                    .get("log");
            int[] logs = new int[2];
            for (int size = 0; size < 2; size++) {
                clear(helper);
                for (BlockPos pos : BlockPos.betweenClosed(MIDDLE, MIDDLE.offset(size, 0, size))) {
                    helper.setBlock(pos, sapling.get());
                }
                grower(wood).growTree(helper.getLevel(), helper.getLevel().getChunkSource().getGenerator(),
                        helper.absolutePos(MIDDLE), helper.getBlockState(MIDDLE), helper.getLevel().random);
                for (BlockPos pos : room()) {
                    BlockState state = helper.getBlockState(pos);
                    helper.assertFalse(state.is(sapling.get()), wood + " left a sapling behind");
                    logs[size] += state.is(log) ? 1 : 0;
                }
            }
            helper.assertTrue(logs[0] > 0 && logs[1] > logs[0], wood + " logs: " + logs[0] + ", " + logs[1]);
        });
        clear(helper);
        helper.succeed();
    }

    /** A tree that does not fit must not eat its sapling or leave half a trunk. */
    @GameTest(template = CLEARING)
    public static void noRoomNoTree(GameTestHelper helper) {
        clear(helper);
        helper.setBlock(MIDDLE, ArbolesUltra.SAPLINGS.get("ether").get());
        helper.setBlock(MIDDLE.above(3), Blocks.OBSIDIAN);
        grower("ether").growTree(helper.getLevel(), helper.getLevel().getChunkSource().getGenerator(),
                helper.absolutePos(MIDDLE), helper.getBlockState(MIDDLE), helper.getLevel().random);
        helper.assertBlockPresent(ArbolesUltra.SAPLINGS.get("ether").get(), MIDDLE);
        helper.assertTrue(count(helper) == 2, "Something else was placed");
        clear(helper);
        helper.succeed();
    }

    /** Out here they are an ornament, however long they wait and whatever they are fed. */
    @GameTest(template = TEMPLATE)
    public static void saplingsDoNotGrowInTheOverworld(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 2);
        ServerLevel level = helper.getLevel();
        ArbolesUltra.SAPLINGS.forEach((wood, sapling) -> {
            helper.setBlock(pos.below(), Blocks.GRASS_BLOCK);
            helper.setBlock(pos, sapling.get());
            BlockPos at = helper.absolutePos(pos);
            helper.assertFalse(sapling.get().isValidBonemealTarget(level, at, level.getBlockState(at)),
                    wood + " takes bone meal");
            for (int i = 0; i < 200; i++) {
                level.getBlockState(at).randomTick(level, at, level.random);
                sapling.get().advanceTree(level, at, level.getBlockState(at), level.random);
            }
            helper.assertBlockPresent(sapling.get(), pos);
        });
        ServerLevel ultra = level.getServer().getLevel(
                ResourceKey.create(Registries.DIMENSION, ArbolesUltra.ULTRA_SPACE));
        helper.assertTrue(!BroteUltra.grows(level) && (ultra == null || BroteUltra.grows(ultra)),
                "Ultra Space is not told apart");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void theGroundOfUltraSpaceHoldsThem(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 2, 2);
        for (Block ground : List.of(Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.YELLOW_CONCRETE_POWDER,
                pixelmon(helper, "ultra_space_stone"), pixelmon(helper, "ultra_desert_sand"))) {
            helper.setBlock(pos.below(2), Blocks.STONE);
            helper.setBlock(pos.below(), ground);
            helper.assertTrue(ArbolesUltra.SAPLINGS.get("bulbis").get().defaultBlockState()
                    .canSurvive(helper.getLevel(), helper.absolutePos(pos)), "No root in " + ground);
            helper.assertTrue(BloquesPueblo.EMBUR_LILY.get().defaultBlockState()
                    .canSurvive(helper.getLevel(), helper.absolutePos(pos)), "No lily on " + ground);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void leavesDropTheirSapling(GameTestHelper helper) {
        for (BloquesPueblo.Madera wood : BloquesPueblo.MADERAS) {
            List<Block> crowns = switch (wood.id()) {
                case "skyris" -> List.of(wood.get("leaves"), BloquesPueblo.GREEN_APPLE_SKYRIS_LEAVES.get());
                case "nightshade" -> List.of(wood.get("leaves"), BloquesPueblo.FLOWERING_NIGHTSHADE_LEAVES.get());
                default -> List.of(wood.get("leaves"));
            };
            for (Block crown : crowns) {
                int saplings = 0;
                for (int i = 0; i < 1000; i++) {
                    for (ItemStack drop : Block.getDrops(crown.defaultBlockState(), helper.getLevel(),
                            helper.absolutePos(BlockPos.ZERO), null)) {
                        saplings += drop.is(ArbolesUltra.SAPLINGS.get(wood.id()).asItem()) ? drop.getCount() : 0;
                    }
                }
                helper.assertTrue(saplings > 15 && saplings < 110, crown + " dropped " + saplings + " in 1000");
            }
        }
        helper.succeed();
    }

    /** Eleven groves, each in one biome, and every one of those biomes in Ultra Space. */
    @GameTest(template = TEMPLATE)
    public static void grovesOnlyInUltraSpace(GameTestHelper helper) {
        int groves = 0;
        for (Map.Entry<ResourceKey<BiomeModifier>, BiomeModifier> entry : helper.getLevel().registryAccess()
                .registryOrThrow(NeoForgeRegistries.Keys.BIOME_MODIFIERS).entrySet()) {
            if (!entry.getKey().location().toString().startsWith(Teras.MOD_ID + ":ultra/")
                    || !(entry.getValue() instanceof BiomeModifiers.AddFeaturesBiomeModifier added)) {
                continue;
            }
            helper.assertTrue(added.biomes().size() == 1, entry.getKey() + " reaches " + added.biomes().size());
            added.biomes().forEach(biome -> helper.assertTrue(biome.unwrapKey().orElseThrow().location().toString()
                    .startsWith("pixelmon:ultra_"), entry.getKey() + " reaches " + biome));
            groves += added.features().size();
        }
        helper.assertTrue(groves == ArbolesUltra.SAPLINGS.size(), groves + " groves");
        helper.succeed();
    }

    private static TreeGrower grower(String wood) {
        return ArbolesUltra.SAPLINGS.get(wood).get().grower();
    }

    private static ArbolFeature.Config config(GameTestHelper helper, String wood, boolean grown) {
        ConfiguredFeature<?, ?> feature = helper.getLevel().registryAccess()
                .registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(ArbolesUltra.tree(wood, grown));
        return (ArbolFeature.Config) feature.config();
    }

    private static Block pixelmon(GameTestHelper helper, String name) {
        return helper.getLevel().registryAccess().registryOrThrow(Registries.BLOCK)
                .getOptional(ResourceLocation.fromNamespaceAndPath("pixelmon", name)).orElse(Blocks.GRASS_BLOCK);
    }

    private static Iterable<BlockPos> room() {
        return BlockPos.betweenClosed(0, MIDDLE.getY(), 0, SIDE - 1, HEIGHT - 1, SIDE - 1);
    }

    private static void clear(GameTestHelper helper) {
        for (BlockPos pos : room()) {
            helper.getLevel().setBlock(helper.absolutePos(pos), Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, SIDE - 1, 1, SIDE - 1)) {
            helper.setBlock(pos, Blocks.GRASS_BLOCK);
        }
    }

    private static long count(GameTestHelper helper) {
        long blocks = 0;
        for (BlockPos pos : room()) {
            blocks += helper.getBlockState(pos).isAir() ? 0 : 1;
        }
        return blocks;
    }

    /** The distance baked into each leaf has to be the one the game would find, or it withers. */
    private static void checkLeaves(GameTestHelper helper, String name) {
        ServerLevel level = helper.getLevel();
        for (BlockPos pos : room()) {
            BlockState state = helper.getBlockState(pos);
            BlockPos at = helper.absolutePos(pos);
            if (state.getBlock() instanceof LeavesBlock) {
                state.tick(level, at, level.random);
                helper.assertTrue(level.getBlockState(at) == state && state.getValue(LeavesBlock.DISTANCE) < 7
                        && !state.getValue(LeavesBlock.PERSISTENT), name + " leaf at " + pos.toShortString());
            } else if (!state.isAir()) {
                helper.assertTrue(state.canSurvive(level, at), name + " " + state + " does not hold");
                if (state.is(BloquesPueblo.EMBUR_GEL_VINES.get())) {
                    helper.assertTrue(state.getValue(EnredaderaGel.TIP)
                            != level.getBlockState(at.below()).is(BloquesPueblo.EMBUR_GEL_VINES.get()),
                            name + " vine without its tip");
                }
            }
        }
    }
}
