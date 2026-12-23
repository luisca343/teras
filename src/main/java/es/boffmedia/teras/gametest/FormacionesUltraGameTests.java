package es.boffmedia.teras.gametest;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.blocks.SetaBrillante;
import es.boffmedia.teras.init.BloquesPueblo;
import es.boffmedia.teras.init.FormacionesUltra;
import es.boffmedia.teras.worldgen.ArbolFeature;
import es.boffmedia.teras.worldgen.FormacionFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.BiomeModifiers;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Ice, crystal, therium, mushrooms, canes and rock: that they stand, give what they should and stay where they belong. */
@GameTestHolder(Teras.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FormacionesUltraGameTests {
    private FormacionesUltraGameTests() {}

    private static final String CLEARING = "gametest_claro";
    private static final String TEMPLATE = "gametest_vacio";
    private static final BlockPos MIDDLE = new BlockPos(10, 5, 10);
    private static final int SIDE = 21;
    private static final int HEIGHT = 28;
    private static final Set<String> OVERWORLD = Set.of("stone_tor", "dacite_ridge");

    private static List<String> names() {
        List<String> names = new ArrayList<>(List.of("ice_spire", "magma_basin", "crystal_geode", "therium_vein",
                "blue_glowshroom", "purple_glowshroom", "pink_glowcane", "purple_glowcane", "red_glowcane", "stone_tor"));
        // Its rock is Create's, so without Create there is no such formation.
        if (ModList.get().isLoaded("create")) {
            names.add("dacite_ridge");
        }
        return names;
    }

    @FunctionalInterface
    private interface Check {
        void accept(String name, FormacionFeature.Config config, ArbolFeature.Forma shape, Rotation rotation,
                    boolean mirrored);
    }

    private static void everyShape(GameTestHelper helper, Check check) {
        for (String formation : names()) {
            for (boolean large : new boolean[] {false, true}) {
                FormacionFeature.Config config = config(helper, formation, large);
                for (int i = 0; i < config.shapes().size(); i++) {
                    for (boolean mirrored : new boolean[] {false, true}) {
                        Rotation rotation = Rotation.values()[(i + (mirrored ? 1 : 0)) % 4];
                        check.accept(formation + (large ? " large " : " small ") + i + " " + rotation + " " + mirrored,
                                config, config.shapes().get(i), rotation, mirrored);
                    }
                }
            }
        }
    }

    /** Whole, with every bud holding on and no skin where two mushroom blocks touch. */
    @GameTest(template = CLEARING, timeoutTicks = 400)
    public static void everyShapeStandsWhole(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        everyShape(helper, (name, config, shape, rotation, mirrored) -> {
            ground(helper, 0, Blocks.AIR);
            helper.assertTrue(FormacionFeature.build(level, helper.absolutePos(MIDDLE), config, shape, rotation,
                    mirrored), name + " did not stand");
            long drawn = drawn(shape, 1, shape.layers().size());
            long there = 0;
            for (BlockPos pos : room()) {
                BlockState state = helper.getBlockState(pos);
                there += state.isAir() ? 0 : 1;
                helper.assertTrue(state.canSurvive(level, helper.absolutePos(pos)), name + " " + state + " is loose");
                if (state.getBlock() instanceof HugeMushroomBlock) {
                    for (Direction side : Direction.values()) {
                        helper.assertTrue(state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side))
                                != helper.getBlockState(pos.relative(side)).is(state.getBlock()), name + " skin");
                    }
                }
            }
            helper.assertTrue(there == drawn, name + ": " + there + " of " + drawn);
            long replaced = 0;
            for (BlockPos pos : BlockPos.betweenClosed(0, MIDDLE.getY() - 1, 0, SIDE - 1, MIDDLE.getY() - 1, SIDE - 1)) {
                replaced += helper.getBlockState(pos).is(Blocks.GRASS_BLOCK) ? 0 : 1;
            }
            helper.assertTrue(replaced == drawn(shape, 0, 1), name + " replaced " + replaced + " of the ground");
        });
        ground(helper, 0, Blocks.AIR);
        helper.succeed();
    }

    /** With the ground falling away three blocks on one side, nothing is left hanging over the drop. */
    @GameTest(template = CLEARING, timeoutTicks = 400)
    public static void slopesAreProppedUp(GameTestHelper helper) {
        everyShape(helper, (name, config, shape, rotation, mirrored) -> {
            ground(helper, 3, Blocks.AIR);
            helper.assertTrue(FormacionFeature.build(helper.getLevel(), helper.absolutePos(MIDDLE), config, shape,
                    rotation, mirrored), name + " did not stand");
            for (int x = 0; x < SIDE; x++) {
                for (int z = 0; z < SIDE; z++) {
                    BlockState foot = helper.getBlockState(new BlockPos(x, MIDDLE.getY(), z));
                    if (!foot.isAir() && !(foot.getBlock() instanceof AmethystClusterBlock)
                            && standsOnGround(config, shape, rotation, mirrored, x, z)) {
                        helper.assertFalse(helper.getBlockState(new BlockPos(x, MIDDLE.getY() - 1, z)).isAir(),
                                name + " hangs at " + x + " " + z);
                    }
                }
            }
        });
        ground(helper, 0, Blocks.AIR);
        helper.succeed();
    }

    /** Somebody else's wall or a tree in the way, and there is no formation and no trace of one. */
    @GameTest(template = CLEARING)
    public static void nothingIsCutThrough(GameTestHelper helper) {
        for (Block obstacle : List.of(Blocks.OAK_LOG, Blocks.OAK_LEAVES, Blocks.BRICKS, Blocks.CHEST, Blocks.LAVA)) {
            ground(helper, 0, Blocks.AIR);
            // A step to the east, where the stem of the mushroom leans.
            helper.setBlock(MIDDLE.offset(1, 2, 0), obstacle);
            for (String formation : List.of("ice_spire", "therium_vein", "stone_tor", "blue_glowshroom")) {
                FormacionFeature.Config config = config(helper, formation, true);
                helper.assertFalse(FormacionFeature.build(helper.getLevel(), helper.absolutePos(MIDDLE), config,
                        config.shapes().getFirst(), Rotation.NONE, false), formation + " went through " + obstacle);
            }
            for (BlockPos pos : room()) {
                helper.assertTrue(helper.getBlockState(pos).isAir() || helper.getBlockState(pos).is(obstacle)
                        || !helper.getBlockState(pos).getFluidState().isEmpty(), "Something was left at " + pos);
            }
        }
        ground(helper, 0, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = CLEARING)
    public static void grassGivesWayAndLeavesNoHalves(GameTestHelper helper) {
        ground(helper, 0, Blocks.AIR);
        for (int x = 0; x < SIDE; x++) {
            for (int z = 0; z < SIDE; z++) {
                net.minecraft.world.level.block.DoublePlantBlock.placeAt(helper.getLevel(),
                        Blocks.LARGE_FERN.defaultBlockState(), helper.absolutePos(new BlockPos(x, MIDDLE.getY(), z)), 2);
            }
        }
        FormacionFeature.Config config = config(helper, "magma_basin", true);
        helper.assertTrue(FormacionFeature.build(helper.getLevel(), helper.absolutePos(MIDDLE), config,
                config.shapes().getFirst(), Rotation.NONE, false), "Ferns were in the way");
        int ferns = 0;
        for (BlockPos pos : room()) {
            BlockState state = helper.getBlockState(pos);
            if (state.is(Blocks.LARGE_FERN)) {
                ferns++;
                boolean upper = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
                        == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
                helper.assertTrue(helper.getBlockState(upper ? pos.below() : pos.above()).is(Blocks.LARGE_FERN),
                        "Half a fern at " + pos);
            }
        }
        helper.assertTrue(ferns > 0, "No ferns to check");
        ground(helper, 0, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = CLEARING)
    public static void crystalsStandUnderWater(GameTestHelper helper) {
        ground(helper, 0, Blocks.WATER);
        FormacionFeature.Config config = config(helper, "crystal_geode", true);
        helper.assertTrue(FormacionFeature.build(helper.getLevel(), helper.absolutePos(MIDDLE), config,
                config.shapes().getFirst(), Rotation.NONE, false), "Water was in the way");
        int buds = 0;
        for (BlockPos pos : room()) {
            BlockState state = helper.getBlockState(pos);
            if (state.getBlock() instanceof AmethystClusterBlock) {
                buds++;
                helper.assertTrue(state.getValue(BlockStateProperties.WATERLOGGED), "A dry bud at " + pos);
            }
        }
        helper.assertTrue(buds > 10, buds + " buds");
        ground(helper, 0, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = CLEARING, timeoutTicks = 200)
    public static void smallMushroomsGrowOnlyInUltraSpace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(MIDDLE);
        for (var mushroom : List.of(FormacionesUltra.BLUE_GLOWSHROOM, FormacionesUltra.PURPLE_GLOWSHROOM)) {
            SetaBrillante small = mushroom.get();
            ground(helper, 0, Blocks.AIR);
            helper.setBlock(MIDDLE, small);
            helper.assertFalse(small.isValidBonemealTarget(level, at, small.defaultBlockState()), "Takes bone meal");
            for (int i = 0; i < 50; i++) {
                small.performBonemeal(level, level.random, at, small.defaultBlockState());
            }
            helper.assertBlockPresent(small, MIDDLE);
            helper.assertTrue(small.grow(level, level.random, at, small.defaultBlockState()), small + " did not grow");
            helper.assertTrue(helper.getBlockState(MIDDLE).getBlock() instanceof HugeMushroomBlock, "No stem");
            ground(helper, 0, Blocks.AIR);
            helper.setBlock(MIDDLE, small);
            for (BlockPos roof : BlockPos.betweenClosed(MIDDLE.offset(-3, 2, -3), MIDDLE.offset(3, 2, 3))) {
                helper.setBlock(roof, Blocks.OBSIDIAN);
            }
            helper.assertFalse(small.grow(level, level.random, at, small.defaultBlockState()), "Grew through a roof");
            helper.assertBlockPresent(small, MIDDLE);
        }
        ground(helper, 0, Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void whatTheyGive(GameTestHelper helper) {
        for (int i = 0; i < 200; i++) {
            int shards = count(drops(helper, FormacionesUltra.RAW_THERIUM.get(), false), FormacionesUltra.THERIUM_SHARD.get());
            helper.assertTrue(shards >= 2 && shards <= 4, shards + " shards");
        }
        helper.assertTrue(count(drops(helper, FormacionesUltra.RAW_THERIUM.get(), true),
                FormacionesUltra.RAW_THERIUM.asItem()) == 1, "No raw therium with silk touch");
        helper.assertTrue(count(drops(helper, BloquesPueblo.OVERGROWN_STONE.get(), false), Items.COBBLESTONE) == 1
                && count(drops(helper, BloquesPueblo.OVERGROWN_STONE.get(), true),
                        BloquesPueblo.OVERGROWN_STONE.asItem()) == 1, "Overgrown stone");
        helper.assertTrue(count(drops(helper, BloquesPueblo.OVERGROWN_DACITE.get(), true),
                BloquesPueblo.OVERGROWN_DACITE.asItem()) == 1
                && drops(helper, BloquesPueblo.OVERGROWN_DACITE.get(), false).size()
                        == (ModList.get().isLoaded("create") ? 1 : 0), "Overgrown dacite");
        int small = 0;
        for (int i = 0; i < 1000; i++) {
            List<ItemStack> drops = drops(helper, BloquesPueblo.BLUE_GLOWSHROOM_BLOCK.get(), false);
            helper.assertTrue(count(drops, BloquesPueblo.BLUE_GLOWSHROOM_BLOCK.asItem()) == 1, "The cap is lost");
            small += count(drops, FormacionesUltra.BLUE_GLOWSHROOM.asItem());
        }
        helper.assertTrue(small > 40 && small < 130, small + " small mushrooms in 1000 caps");
        for (String recipe : List.of("raw_therium", "shiny_chiseled_therium", "shiny_chiseled_therium_from_stonecutting",
                "therium_lamp", "therium_lantern", "blue_nether_bricks", "chiseled_fungal_imparius")) {
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(
                    ResourceLocation.fromNamespaceAndPath(Teras.MOD_ID, recipe)).isPresent(), "No recipe: " + recipe);
        }
        helper.succeed();
    }

    /** Everything strange in Ultra Space, and only the two rocks in the overworld. */
    @GameTest(template = TEMPLATE)
    public static void eachInItsPlace(GameTestHelper helper) {
        Set<String> found = new TreeSet<>();
        for (Map.Entry<ResourceKey<BiomeModifier>, BiomeModifier> entry : helper.getLevel().registryAccess()
                .registryOrThrow(NeoForgeRegistries.Keys.BIOME_MODIFIERS).entrySet()) {
            if (!entry.getKey().location().toString().startsWith(Teras.MOD_ID + ":formations/")
                    || !(entry.getValue() instanceof BiomeModifiers.AddFeaturesBiomeModifier added)) {
                continue;
            }
            for (Holder<PlacedFeature> feature : added.features()) {
                String name = feature.unwrapKey().orElseThrow().location().getPath().replace("formations/", "");
                found.add(name);
                added.biomes().forEach(biome -> helper.assertTrue(biome.unwrapKey().orElseThrow().location().toString()
                        .startsWith("pixelmon:ultra_") != OVERWORLD.contains(name), name + " in " + biome));
            }
        }
        helper.assertTrue(found.equals(new TreeSet<>(names())), "Found " + found);
        helper.succeed();
    }

    private static FormacionFeature.Config config(GameTestHelper helper, String name, boolean large) {
        return (FormacionFeature.Config) helper.getLevel().registryAccess()
                .registryOrThrow(Registries.CONFIGURED_FEATURE)
                .getOrThrow(FormacionesUltra.formation(name, large)).config();
    }

    private static List<ItemStack> drops(GameTestHelper helper, Block block, boolean silk) {
        ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        if (silk) {
            tool.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                    .getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        }
        return Block.getDrops(block.defaultBlockState(), helper.getLevel(), helper.absolutePos(BlockPos.ZERO), null,
                null, tool);
    }

    private static int count(List<ItemStack> drops, net.minecraft.world.item.Item item) {
        return drops.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static long drawn(ArbolFeature.Forma shape, int from, int to) {
        return shape.layers().subList(from, to).stream().flatMap(List::stream).flatMapToInt(String::chars)
                .filter(c -> c != ' ').count();
    }

    /** Whether the shape has something in its first two layers over this spot, seen from the ground. */
    private static boolean standsOnGround(FormacionFeature.Config config, ArbolFeature.Forma shape, Rotation rotation,
                                          boolean mirrored, int x, int z) {
        for (int layer = 0; layer < 2; layer++) {
            List<String> rows = shape.layers().get(layer);
            for (int row = 0; row < rows.size(); row++) {
                for (int column = 0; column < rows.get(row).length(); column++) {
                    int east = mirrored ? shape.x() - column : column - shape.x();
                    BlockPos at = new BlockPos(east, 0, row - shape.z()).rotate(rotation).offset(MIDDLE);
                    if (rows.get(row).charAt(column) != ' ' && at.getX() == x && at.getZ() == z) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static Iterable<BlockPos> room() {
        return BlockPos.betweenClosed(0, MIDDLE.getY(), 0, SIDE - 1, HEIGHT - 1, SIDE - 1);
    }

    /** Grass up to the feet, {@code drop} blocks lower from the third column east of the middle, and the rest cleared. */
    private static void ground(GameTestHelper helper, int drop, Block above) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, SIDE - 1, HEIGHT - 1, SIDE - 1)) {
            int top = MIDDLE.getY() - 1 - (pos.getX() > MIDDLE.getX() + 2 ? drop : 0);
            Block block = pos.getY() > top ? above : pos.getY() == top ? Blocks.GRASS_BLOCK : Blocks.DIRT;
            helper.getLevel().setBlock(helper.absolutePos(pos), block.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
}
