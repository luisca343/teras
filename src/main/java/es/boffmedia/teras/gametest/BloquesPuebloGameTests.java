package es.boffmedia.teras.gametest;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.blocks.Asiento;
import es.boffmedia.teras.blocks.BancoParque;
import es.boffmedia.teras.blocks.EnredaderaGel;
import es.boffmedia.teras.blocks.LosaVertical;
import es.boffmedia.teras.blocks.Mueble;
import es.boffmedia.teras.blocks.Persiana;
import es.boffmedia.teras.blocks.Recreativa;
import es.boffmedia.teras.init.BlockInit;
import es.boffmedia.teras.init.BloquesPueblo;
import es.boffmedia.teras.init.EntityInit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The village blocks: that they join, open, light, drop and craft the way they should. */
@GameTestHolder(Teras.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BloquesPuebloGameTests {
    private BloquesPuebloGameTests() {}

    private static final String TEMPLATE = "gametest_vacio";
    private static final BlockPos MIDDLE = new BlockPos(2, 1, 2);

    /** A block with no loot table, or one whose table names a wrong item, vanishes when broken. */
    @GameTest(template = TEMPLATE)
    public static void everyBlockDropsItself(GameTestHelper helper) {
        List<String> wrong = new ArrayList<>();
        // What these give is up to the tool or to luck; FormacionesUltraGameTests looks at them.
        List<Block> others = List.of(BloquesPueblo.OVERGROWN_STONE.get(), BloquesPueblo.OVERGROWN_DACITE.get(),
                BloquesPueblo.BLUE_GLOWSHROOM_BLOCK.get(), BloquesPueblo.PURPLE_GLOWSHROOM_BLOCK.get());
        for (Block block : villageBlocks()) {
            if (others.contains(block)) {
                continue;
            }
            BlockState state = block.defaultBlockState();
            ItemStack tool = new ItemStack(block instanceof LeavesBlock ? Items.SHEARS : Items.NETHERITE_PICKAXE);
            List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), helper.absolutePos(MIDDLE), null, null, tool);
            boolean books = BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_bookshelf");
            if (drops.size() != 1 || !drops.getFirst().is(books ? Items.BOOK : block.asItem())
                    || drops.getFirst().getCount() != (books ? 3 : 1)) {
                wrong.add(BuiltInRegistries.BLOCK.getKey(block) + " -> " + drops);
            }
        }
        helper.assertTrue(wrong.isEmpty(), "Wrong drops: " + wrong);
        helper.assertTrue(villageBlocks().size() > 250, "Too few village blocks: " + villageBlocks().size());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void doubleSlabsDropTwo(GameTestHelper helper) {
        BlockState plain = BloquesPueblo.BLUE_NETHER_BRICK_SLAB.get().defaultBlockState()
                .setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE);
        BlockState standing = BloquesPueblo.LOSAS_VERTICALES.getFirst().get().defaultBlockState()
                .setValue(LosaVertical.DOUBLE, true);
        for (BlockState state : List.of(plain, standing)) {
            int count = Block.getDrops(state, helper.getLevel(), helper.absolutePos(MIDDLE), null, null,
                    new ItemStack(Items.NETHERITE_PICKAXE)).stream().mapToInt(ItemStack::getCount).sum();
            helper.assertTrue(count == 2, state + " dropped " + count);
        }
        helper.succeed();
    }

    /** Every wood, start to finish: strip, plank, cut, and join its fence to a stranger's. */
    @GameTest(template = TEMPLATE)
    public static void woodsWorkLikeWood(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (BloquesPueblo.Madera wood : BloquesPueblo.MADERAS) {
            for (String piece : List.of("log", "wood")) {
                BlockState lying = wood.get(piece).defaultBlockState()
                        .setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
                BlockState stripped = lying.getToolModifiedState(new UseOnContext(player, InteractionHand.MAIN_HAND,
                        hit(helper, MIDDLE, Direction.UP)), ItemAbilities.AXE_STRIP, true);
                helper.assertTrue(stripped != null && stripped.is(wood.get("stripped_" + piece))
                        && stripped.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X,
                        wood.id() + " " + piece + " does not strip");
            }
            for (String source : List.of("log", "wood", "stripped_log", "stripped_wood")) {
                assertCrafts(helper, CraftingInput.of(1, 1, List.of(new ItemStack(wood.get(source)))),
                        wood.get("planks"), 4);
            }
            ItemStack plank = new ItemStack(wood.get("planks"));
            assertCrafts(helper, CraftingInput.of(3, 1, List.of(plank, plank, plank)), wood.get("slab"), 6);
            assertCrafts(helper, CraftingInput.of(1, 1, List.of(plank)), wood.get("button"), 1);
            helper.setBlock(MIDDLE, wood.get("fence"));
            helper.setBlock(MIDDLE.east(), Blocks.AIR);
            helper.setBlock(MIDDLE.east(), Blocks.OAK_FENCE);
            helper.assertBlockProperty(MIDDLE, FenceBlock.EAST, true);
        }
        helper.succeed();
    }

    /** Recipes that fail to parse are dropped with a log line nobody reads. */
    @GameTest(template = TEMPLATE)
    public static void recipesLoad(GameTestHelper helper) {
        long ours = helper.getLevel().getRecipeManager().getRecipes().stream()
                .filter(recipe -> recipe.id().getNamespace().equals(Teras.MOD_ID)
                        && !recipe.value().getResultItem(helper.getLevel().registryAccess()).isEmpty())
                .count();
        // Six more wait for Create Deco and Fureniku's Roads.
        helper.assertTrue(ours >= 180, "Only " + ours + " recipes loaded");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void benchesJoin(GameTestHelper helper) {
        Block bench = BloquesPueblo.MADERAS.getFirst().get("park_bench");
        for (int x = 1; x <= 3; x++) {
            helper.setBlock(new BlockPos(x, 1, 2), bench);
        }
        // Facing north, so its left is to the west.
        assertEnds(helper, 1, false, true);
        assertEnds(helper, 2, true, true);
        assertEnds(helper, 3, true, false);
        helper.setBlock(new BlockPos(2, 1, 2), bench.defaultBlockState().setValue(Mueble.FACING, Direction.SOUTH));
        assertEnds(helper, 1, false, false);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void sittingDownAndGettingUp(GameTestHelper helper) {
        helper.setBlock(MIDDLE, BloquesPueblo.MADERAS.getFirst().get("park_bench"));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(Vec3.atCenterOf(helper.absolutePos(MIDDLE)).add(0, 0.5, -1));
        helper.useBlock(MIDDLE, player);
        helper.assertTrue(player.getVehicle() instanceof Asiento, "Nobody sat down");
        helper.assertEntitiesPresent(EntityInit.ASIENTO.get(), MIDDLE, 1, 1.0);
        player.stopRiding();
        helper.runAfterDelay(3, () -> {
            helper.assertEntityNotPresent(EntityInit.ASIENTO.get());
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void aColumnOfBlindsTiltsAtOnce(GameTestHelper helper) {
        Block blinds = BloquesPueblo.MADERAS.getFirst().get("blinds");
        for (int y = 3; y >= 1; y--) {
            helper.setBlock(new BlockPos(2, y, 2), blinds);
        }
        helper.useBlock(MIDDLE);
        for (int y = 1; y <= 3; y++) {
            helper.assertBlockProperty(new BlockPos(2, y, 2), Persiana.OPEN, true);
            helper.assertBlockProperty(new BlockPos(2, y, 2), Persiana.EXTENSION, y != 3);
        }
        helper.useBlock(MIDDLE.above(2));
        helper.assertBlockProperty(MIDDLE, Persiana.OPEN, false);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void vinesHangAndFall(GameTestHelper helper) {
        BlockPos roof = new BlockPos(2, 4, 2);
        helper.setBlock(roof, BloquesPueblo.OVERGROWN_STONE.get());
        for (int y = 3; y >= 1; y--) {
            helper.setBlock(new BlockPos(2, y, 2), BloquesPueblo.EMBUR_GEL_VINES.get());
        }
        for (int y = 1; y <= 3; y++) {
            helper.assertBlockProperty(new BlockPos(2, y, 2), EnredaderaGel.TIP, y == 1);
        }
        helper.setBlock(roof, Blocks.AIR);
        for (int y = 1; y <= 3; y++) {
            helper.assertBlockPresent(Blocks.AIR, new BlockPos(2, y, 2));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void aSecondStandingSlabFillsTheBlock(GameTestHelper helper) {
        Block slab = BloquesPueblo.LOSAS_VERTICALES.getFirst().get();
        helper.setBlock(MIDDLE, slab);
        helper.assertTrue(helper.getBlockState(MIDDLE).getShape(helper.getLevel(), helper.absolutePos(MIDDLE))
                .bounds().minZ == 0.5, "A slab facing north should fill the south half");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(slab);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, MIDDLE, Direction.NORTH)));
        helper.assertBlockProperty(MIDDLE, LosaVertical.DOUBLE, true);
        helper.assertTrue(stack.isEmpty(), "The slab was not used up");
        helper.succeed();
    }

    /** Vanilla's menu closes at once unless the block under it is vanilla's crafting table. */
    @GameTest(template = TEMPLATE)
    public static void theCraftingTableStaysOpen(GameTestHelper helper) {
        helper.setBlock(MIDDLE, BloquesPueblo.SKYRIS_CRAFTING_TABLE.get());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(Vec3.atCenterOf(helper.absolutePos(MIDDLE)));
        AbstractContainerMenu menu = helper.getBlockState(MIDDLE)
                .getMenuProvider(helper.getLevel(), helper.absolutePos(MIDDLE))
                .createMenu(1, player.getInventory(), player);
        helper.assertTrue(menu != null && menu.stillValid(player), "The menu would close");
        helper.setBlock(MIDDLE, Blocks.AIR);
        helper.assertFalse(menu.stillValid(player), "The menu outlives its table");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void wallsArcadesAndLights(GameTestHelper helper) {
        helper.setBlock(MIDDLE, BloquesPueblo.CHISELED_FUNGAL_IMPARIUS_WALL.get());
        helper.setBlock(MIDDLE.east(), Blocks.COBBLESTONE_WALL);
        helper.assertBlockProperty(MIDDLE, WallBlock.EAST_WALL, WallSide.LOW);

        BlockPos machine = new BlockPos(1, 1, 1);
        BlockState lower = BloquesPueblo.TRAGAPERRAS_ROSA.get().defaultBlockState();
        helper.setBlock(machine, lower);
        helper.setBlock(machine.above(), lower.setValue(Recreativa.HALF, DoubleBlockHalf.UPPER));
        helper.setBlock(machine, Blocks.AIR);
        helper.assertBlockPresent(Blocks.AIR, machine.above());

        helper.assertTrue(BloquesPueblo.THERIUM_LAMP.get().defaultBlockState().getLightEmission() == 15
                && BloquesPueblo.PURPLE_GLOWSHROOM_BLOCK.get().defaultBlockState().getLightEmission() == 12
                && BloquesPueblo.SUBZERO_CRYSTAL_CLUSTER.get().defaultBlockState().getLightEmission() == 5,
                "The towns would be lit differently");
        helper.succeed();
    }

    private static List<Block> villageBlocks() {
        List<Block> blocks = new ArrayList<>();
        BloquesPueblo.MADERAS.forEach(wood -> wood.piezas().values().forEach(block -> blocks.add(block.get())));
        // The ones that are not a wood's come right after them in the register, up to the last doll.
        List<Block> all = BlockInit.BLOCKS.getEntries().stream().<Block>map(entry -> entry.get()).toList();
        blocks.addAll(all.subList(all.indexOf(BloquesPueblo.GREEN_APPLE_SKYRIS_LEAVES.get()),
                all.indexOf(BloquesPueblo.PELUCHES.getLast().get()) + 1));
        return blocks;
    }

    private static void assertCrafts(GameTestHelper helper, CraftingInput input, Block result, int count) {
        ItemStack made = helper.getLevel().getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess()))
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(made.is(result.asItem()) && made.getCount() == count,
                input.items() + " made " + made + " instead of " + count + " " + result);
    }

    private static void assertEnds(GameTestHelper helper, int x, boolean left, boolean right) {
        BlockPos pos = new BlockPos(x, 1, 2);
        helper.assertBlockProperty(pos, BancoParque.LEFT, left);
        helper.assertBlockProperty(pos, BancoParque.RIGHT, right);
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos pos, Direction face) {
        BlockPos at = helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atCenterOf(at), face, at, false);
    }
}
