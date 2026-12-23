package es.boffmedia.teras.init;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.blocks.BancoParque;
import es.boffmedia.teras.blocks.EnredaderaGel;
import es.boffmedia.teras.blocks.LirioEmbur;
import es.boffmedia.teras.blocks.LosaVertical;
import es.boffmedia.teras.blocks.MesaTrabajo;
import es.boffmedia.teras.blocks.Mueble;
import es.boffmedia.teras.blocks.Persiana;
import es.boffmedia.teras.blocks.Recreativa;
import es.boffmedia.teras.blocks.TroncoPelable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What the 1.16.5 towns were built with and no 1.21.1 mod offers: eleven woods, black ice, blue
 * nether brick, crystal, glowing mushrooms, the casino and the shelf of rag dolls.
 *
 * <p>All of it is scenery. The woods are found on the trees of {@link ArbolesUltra}, and the ice,
 * rock, crystal, mushrooms and canes in {@link FormacionesUltra}. Nothing here grows, melts or
 * spreads, even where the block it stands in for did, so a town stays as it was built.
 * Light levels are the original ones: the towns were lit with them.</p>
 *
 * <p>Furniture in these woods is not here on purpose. Every Compat makes it, for any wood that has
 * planks and a log.</p>
 */
public final class BloquesPueblo {
    private BloquesPueblo() {}

    /** One tree's worth of blocks. {@code burns} is false for the woods of the Nether and the End. */
    public record Madera(String id, boolean burns, Map<String, DeferredBlock<? extends Block>> piezas) {
        public Block get(String pieza) {
            return piezas.get(pieza).get();
        }
    }

    public static final List<Madera> MADERAS = List.of(
            madera("blue_enchanted", true, MapColor.COLOR_BLUE, MapColor.COLOR_LIGHT_BLUE),
            madera("green_enchanted", true, MapColor.COLOR_GREEN, MapColor.COLOR_CYAN),
            madera("lament", false, MapColor.COLOR_PURPLE, MapColor.TERRACOTTA_PINK),
            madera("skyris", true, MapColor.ICE, MapColor.COLOR_PINK),
            madera("ether", false, MapColor.WARPED_WART_BLOCK, MapColor.COLOR_GREEN),
            madera("imparius", false, MapColor.WARPED_STEM, MapColor.COLOR_CYAN),
            madera("sythian", false, MapColor.TERRACOTTA_YELLOW, MapColor.COLOR_YELLOW),
            madera("bulbis", false, MapColor.COLOR_PURPLE, MapColor.COLOR_MAGENTA),
            madera("witch_hazel", true, MapColor.PLANT, MapColor.COLOR_BROWN),
            madera("nightshade", false, MapColor.COLOR_ORANGE, MapColor.TERRACOTTA_ORANGE),
            madera("embur", false, MapColor.TERRACOTTA_BROWN, MapColor.COLOR_ORANGE));

    public static final DeferredBlock<LeavesBlock> GREEN_APPLE_SKYRIS_LEAVES =
            block("green_apple_skyris_leaves", () -> new LeavesBlock(leaves(MapColor.COLOR_PINK)));
    public static final DeferredBlock<LeavesBlock> FLOWERING_NIGHTSHADE_LEAVES =
            block("flowering_nightshade_leaves", () -> new LeavesBlock(leaves(MapColor.TERRACOTTA_ORANGE)));
    public static final DeferredBlock<MesaTrabajo> SKYRIS_CRAFTING_TABLE = block("skyris_crafting_table",
            () -> new MesaTrabajo(copy(Blocks.CRAFTING_TABLE).mapColor(MapColor.ICE)));

    // Ice and stone.

    public static final DeferredBlock<HalfTransparentBlock> BLACK_ICE = block("black_ice",
            () -> new HalfTransparentBlock(copy(Blocks.PACKED_ICE).mapColor(MapColor.COLOR_BLACK).noOcclusion()
                    .isViewBlocking((state, level, pos) -> false)));
    public static final DeferredBlock<Block> PACKED_BLACK_ICE = block("packed_black_ice",
            () -> new Block(copy(Blocks.PACKED_ICE).mapColor(MapColor.COLOR_BLACK)));

    public static final DeferredBlock<Block> BLUE_NETHER_BRICKS = block("blue_nether_bricks",
            () -> new Block(blueBrick()));
    public static final DeferredBlock<StairBlock> BLUE_NETHER_BRICK_STAIRS = block("blue_nether_brick_stairs",
            () -> new StairBlock(BLUE_NETHER_BRICKS.get().defaultBlockState(), blueBrick()));
    public static final DeferredBlock<SlabBlock> BLUE_NETHER_BRICK_SLAB = block("blue_nether_brick_slab",
            () -> new SlabBlock(blueBrick()));

    public static final DeferredBlock<SnowyDirtBlock> OVERGROWN_STONE = block("overgrown_stone",
            () -> new SnowyDirtBlock(copy(Blocks.STONE).mapColor(MapColor.GRASS)));
    public static final DeferredBlock<SnowyDirtBlock> OVERGROWN_DACITE = block("overgrown_dacite",
            () -> new SnowyDirtBlock(copy(Blocks.STONE).mapColor(MapColor.GRASS)));

    public static final DeferredBlock<Block> CHISELED_FUNGAL_IMPARIUS = block("chiseled_fungal_imparius",
            () -> new Block(copy(Blocks.STONE).mapColor(MapColor.COLOR_CYAN)));
    public static final DeferredBlock<WallBlock> CHISELED_FUNGAL_IMPARIUS_WALL = block(
            "chiseled_fungal_imparius_wall",
            () -> new WallBlock(copy(Blocks.STONE).mapColor(MapColor.COLOR_CYAN).forceSolidOn()));

    /** Slippery and lit from inside. It does not hurt to stand on. */
    public static final DeferredBlock<Block> FROST_MAGMA = block("frost_magma",
            () -> new Block(copy(Blocks.PACKED_ICE).mapColor(MapColor.ICE).lightLevel(state -> 10)));

    public static final DeferredBlock<Block> SUBZERO_CRYSTAL_BLOCK = block("subzero_crystal_block",
            () -> new Block(crystal(8)));
    public static final DeferredBlock<Block> BUDDING_SUBZERO_CRYSTAL = block("budding_subzero_crystal",
            () -> new Block(crystal(8)));
    public static final DeferredBlock<AmethystClusterBlock> SUBZERO_CRYSTAL_CLUSTER =
            brote("subzero_crystal_cluster", 12, 2, 5);
    public static final DeferredBlock<AmethystClusterBlock> LARGE_SUBZERO_CRYSTAL_BUD =
            brote("large_subzero_crystal_bud", 9, 3, 4);
    public static final DeferredBlock<AmethystClusterBlock> MEDIUM_SUBZERO_CRYSTAL_BUD =
            brote("medium_subzero_crystal_bud", 7, 3, 2);
    public static final DeferredBlock<AmethystClusterBlock> SMALL_SUBZERO_CRYSTAL_BUD =
            brote("small_subzero_crystal_bud", 4, 4, 1);

    // Therium.

    public static final DeferredBlock<Block> SHINY_CHISELED_THERIUM = block("shiny_chiseled_therium",
            () -> new Block(therium(12)));
    public static final DeferredBlock<StairBlock> SHINY_CHISELED_THERIUM_STAIRS = block(
            "shiny_chiseled_therium_stairs",
            () -> new StairBlock(SHINY_CHISELED_THERIUM.get().defaultBlockState(), therium(12)));
    public static final DeferredBlock<SlabBlock> SHINY_CHISELED_THERIUM_SLAB = block("shiny_chiseled_therium_slab",
            () -> new SlabBlock(therium(12)));
    public static final DeferredBlock<Block> THERIUM_LAMP = block("therium_lamp",
            () -> new Block(glow(MapColor.COLOR_LIGHT_GREEN, SoundType.GLASS, 15)));
    public static final DeferredBlock<LanternBlock> THERIUM_LANTERN = block("therium_lantern",
            () -> new LanternBlock(copy(Blocks.LANTERN).mapColor(MapColor.COLOR_LIGHT_GREEN)));

    // What glows and what hangs.

    public static final DeferredBlock<Block> PINK_GLOWCANE_BLOCK = glowcane("pink_glowcane_block", MapColor.COLOR_PINK);
    public static final DeferredBlock<Block> PURPLE_GLOWCANE_BLOCK =
            glowcane("purple_glowcane_block", MapColor.COLOR_PURPLE);
    public static final DeferredBlock<Block> RED_GLOWCANE_BLOCK = glowcane("red_glowcane_block", MapColor.COLOR_RED);
    public static final DeferredBlock<Block> PURPLE_SHROOMLIGHT = block("purple_shroomlight",
            () -> new Block(glow(MapColor.COLOR_PURPLE, SoundType.SHROOMLIGHT, 14)));
    public static final DeferredBlock<HugeMushroomBlock> BLUE_GLOWSHROOM_BLOCK =
            seta("blue_glowshroom_block", MapColor.COLOR_LIGHT_BLUE);
    public static final DeferredBlock<HugeMushroomBlock> PURPLE_GLOWSHROOM_BLOCK =
            seta("purple_glowshroom_block", MapColor.COLOR_MAGENTA);
    public static final DeferredBlock<HugeMushroomBlock> RED_GLOWSHROOM_STEM =
            seta("red_glowshroom_stem", MapColor.WOOL);
    public static final DeferredBlock<HugeMushroomBlock> YELLOW_GLOWSHROOM_STEM =
            seta("yellow_glowshroom_stem", MapColor.WOOL);
    public static final DeferredBlock<Block> ETHER_BULBS_BLOCK = block("ether_bulbs_block",
            () -> new Block(plant(MapColor.COLOR_MAGENTA).lightLevel(state -> 13)));
    public static final DeferredBlock<EnredaderaGel> EMBUR_GEL_VINES = block("embur_gel_vines",
            () -> new EnredaderaGel(plant(MapColor.COLOR_ORANGE)));
    public static final DeferredBlock<LirioEmbur> EMBUR_LILY = BlockInit.BLOCKS.register("embur_lily",
            () -> new LirioEmbur(copy(Blocks.LILY_PAD).mapColor(MapColor.TERRACOTTA_BROWN)));

    // The casino.

    public static final DeferredBlock<Recreativa> RECREATIVA_ROSA = recreativa("recreativa_rosa", MapColor.COLOR_PINK);
    public static final DeferredBlock<Recreativa> RECREATIVA_AMARILLA =
            recreativa("recreativa_amarilla", MapColor.COLOR_YELLOW);
    public static final DeferredBlock<Recreativa> TRAGAPERRAS_ROSA = recreativa("tragaperras_rosa", MapColor.COLOR_PINK);
    public static final DeferredBlock<Mueble> MESA_JUEGO_BLANCA = mesaJuego("mesa_juego_blanca", MapColor.QUARTZ);
    public static final DeferredBlock<Mueble> MESA_JUEGO_ROSA = mesaJuego("mesa_juego_rosa", MapColor.COLOR_PINK);
    public static final DeferredBlock<Block> FUTURA_CONTROLLER = futura("futura_controller", MapColor.COLOR_BLUE);
    public static final DeferredBlock<Block> FUTURA_CONTROLLER_PURPLE =
            futura("futura_controller_purple", MapColor.COLOR_PURPLE);
    public static final DeferredBlock<Block> FUTURA_WAVY = futura("futura_wavy", MapColor.COLOR_CYAN);

    // Shapes of somebody else's block. Their textures come from that block's own mod.

    public static final List<DeferredBlock<LosaVertical>> LOSAS_VERTICALES = List.of(
            losaVertical("red_bricks_vertical_slab", Blocks.BRICKS),
            losaVertical("mossy_short_blue_bricks_vertical_slab", Blocks.BRICKS),
            losaVertical("long_dusk_bricks_vertical_slab", Blocks.BRICKS),
            losaVertical("andesite_sheet_metal_vertical_slab", Blocks.IRON_BLOCK),
            losaVertical("polished_deepslate_vertical_slab", Blocks.POLISHED_DEEPSLATE),
            losaVertical("oxidized_cut_copper_vertical_slab", Blocks.OXIDIZED_CUT_COPPER));
    public static final DeferredBlock<StairBlock> ASPHALT_STAIRS = block("asphalt_stairs",
            () -> new StairBlock(Blocks.STONE.defaultBlockState(), copy(Blocks.STONE).mapColor(MapColor.COLOR_GRAY)));
    public static final DeferredBlock<SlabBlock> ASPHALT_SLAB = block("asphalt_slab",
            () -> new SlabBlock(copy(Blocks.STONE).mapColor(MapColor.COLOR_GRAY)));

    public static final List<DeferredBlock<Mueble>> PELUCHES = peluches("steve", "alex", "zombie", "skeleton",
            "enderman", "creeper", "flammango", "drako", "angel_bee", "chela", "nef", "asian_half");

    /** Called from {@link BlockInit}, so that these register along with everything else. */
    static void init() {
        ItemInit.ITEMS.registerItem("embur_lily", props -> new PlaceOnWaterBlockItem(EMBUR_LILY.get(), props),
                new Item.Properties());
    }

    /** Fire spreads through these woods the way it does through oak. */
    public static void setFlammable() {
        FireBlock fire = (FireBlock) Blocks.FIRE;
        for (Madera madera : MADERAS) {
            if (!madera.burns()) {
                continue;
            }
            madera.piezas().forEach((pieza, block) -> {
                switch (pieza) {
                    case "log", "wood", "stripped_log", "stripped_wood" -> fire.setFlammable(block.get(), 5, 5);
                    case "leaves" -> fire.setFlammable(block.get(), 30, 60);
                    case "bookshelf" -> fire.setFlammable(block.get(), 30, 20);
                    case "planks", "slab", "stairs", "fence", "fence_gate" -> fire.setFlammable(block.get(), 5, 20);
                    default -> { }
                }
            });
        }
        fire.setFlammable(GREEN_APPLE_SKYRIS_LEAVES.get(), 30, 60);
    }

    private static Madera madera(String id, boolean burns, MapColor wood, MapColor crown) {
        BlockSetType set = burns ? BlockSetType.OAK : BlockSetType.CRIMSON;
        WoodType type = burns ? WoodType.OAK : WoodType.CRIMSON;
        String bark = burns ? "wood" : "hyphae";
        Map<String, DeferredBlock<? extends Block>> all = new LinkedHashMap<>();
        DeferredBlock<Block> planks = block(id + "_planks", () -> new Block(wood("planks", wood, burns)));
        all.put("planks", planks);
        for (String piece : List.of("log", "wood")) {
            DeferredBlock<RotatedPillarBlock> stripped = DeferredBlock.createBlock(
                    ResourceLocation.fromNamespaceAndPath(Teras.MOD_ID, "stripped_" + id + "_" + piece));
            all.put(piece, block(id + "_" + piece,
                    () -> new TroncoPelable(wood(bark, wood, burns), stripped)));
            all.put("stripped_" + piece, block("stripped_" + id + "_" + piece,
                    () -> new RotatedPillarBlock(wood("stripped_", bark, wood, burns))));
        }
        all.put("leaves", block(id + "_leaves", () -> new LeavesBlock(leaves(crown))));
        all.put("bookshelf", block(id + "_bookshelf", () -> new Block(copy(Blocks.BOOKSHELF).mapColor(wood))));
        all.put("stairs", block(id + "_stairs", () -> new StairBlock(planks.get().defaultBlockState(),
                wood("stairs", wood, burns))));
        all.put("slab", block(id + "_slab", () -> new SlabBlock(wood("slab", wood, burns))));
        all.put("fence", block(id + "_fence", () -> new FenceBlock(wood("fence", wood, burns))));
        all.put("fence_gate", block(id + "_fence_gate",
                () -> new FenceGateBlock(type, wood("fence_gate", wood, burns))));
        all.put("door", block(id + "_door",
                () -> new DoorBlock(set, wood("door", wood, burns))));
        all.put("trapdoor", block(id + "_trapdoor",
                () -> new TrapDoorBlock(set, wood("trapdoor", wood, burns))));
        all.put("pressure_plate", block(id + "_pressure_plate",
                () -> new PressurePlateBlock(set, wood("pressure_plate", wood, burns))));
        all.put("button", block(id + "_button",
                () -> new ButtonBlock(set, BUTTON_TICKS, copy(Blocks.OAK_BUTTON))));
        all.put("park_bench", block(id + "_park_bench",
                () -> new BancoParque(wood("planks", wood, burns).noOcclusion())));
        all.put("stripped_park_bench", block("stripped_" + id + "_park_bench",
                () -> new BancoParque(wood("planks", wood, burns).noOcclusion())));
        all.put("blinds", block(id + "_blinds",
                () -> new Persiana(wood("trapdoor", wood, burns).noOcclusion())));
        return new Madera(id, burns, all);
    }

    private static final int BUTTON_TICKS = 30;

    private static BlockBehaviour.Properties copy(Block like) {
        return BlockBehaviour.Properties.ofFullCopy(like);
    }

    /** Takes after oak, or after crimson when it does not burn. */
    private static BlockBehaviour.Properties wood(String piece, MapColor color, boolean burns) {
        return wood("", piece, color, burns);
    }

    private static BlockBehaviour.Properties wood(String prefix, String piece, MapColor color, boolean burns) {
        return copy(BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(
                prefix + (burns ? "oak_" : "crimson_") + piece))).mapColor(color);
    }

    private static BlockBehaviour.Properties leaves(MapColor color) {
        return copy(Blocks.OAK_LEAVES).mapColor(color);
    }

    private static BlockBehaviour.Properties blueBrick() {
        return copy(Blocks.NETHER_BRICKS).mapColor(MapColor.COLOR_BLUE);
    }

    private static BlockBehaviour.Properties crystal(int light) {
        return copy(Blocks.AMETHYST_BLOCK).mapColor(MapColor.ICE).lightLevel(state -> light);
    }

    private static BlockBehaviour.Properties therium(int light) {
        return copy(Blocks.STONE).mapColor(MapColor.COLOR_LIGHT_GREEN).lightLevel(state -> light);
    }

    private static BlockBehaviour.Properties glow(MapColor color, SoundType sound, int light) {
        return BlockBehaviour.Properties.of().mapColor(color).sound(sound).strength(0.3F).lightLevel(state -> light);
    }

    private static BlockBehaviour.Properties plant(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).sound(SoundType.WEEPING_VINES).instabreak()
                .noCollission().noOcclusion().pushReaction(PushReaction.DESTROY);
    }

    private static DeferredBlock<AmethystClusterBlock> brote(String name, int height, int inset, int light) {
        return block(name, () -> new AmethystClusterBlock(height, inset,
                copy(Blocks.AMETHYST_CLUSTER).mapColor(MapColor.ICE).lightLevel(state -> light)));
    }

    private static DeferredBlock<Block> glowcane(String name, MapColor color) {
        return block(name, () -> new Block(glow(color, SoundType.BAMBOO, 15)));
    }

    private static DeferredBlock<HugeMushroomBlock> seta(String name, MapColor color) {
        return block(name, () -> new HugeMushroomBlock(glow(color, SoundType.WOOD, 12)));
    }

    private static DeferredBlock<Recreativa> recreativa(String name, MapColor color) {
        return block(name, () -> new Recreativa(BlockBehaviour.Properties.of().mapColor(color)
                .sound(SoundType.METAL).strength(1.5F).noOcclusion()));
    }

    private static DeferredBlock<Mueble> mesaJuego(String name, MapColor color) {
        return block(name, () -> new Mueble(BlockBehaviour.Properties.of().mapColor(color)
                .sound(SoundType.WOOD).strength(1.5F).ignitedByLava().noOcclusion(), 16, 15));
    }

    private static DeferredBlock<Block> futura(String name, MapColor color) {
        return block(name, () -> new Block(BlockBehaviour.Properties.of().mapColor(color)
                .sound(SoundType.METAL).strength(1.5F)));
    }

    private static DeferredBlock<LosaVertical> losaVertical(String name, Block like) {
        return block(name, () -> new LosaVertical(copy(like)));
    }

    private static List<DeferredBlock<Mueble>> peluches(String... names) {
        List<DeferredBlock<Mueble>> dolls = new ArrayList<>();
        for (String name : names) {
            dolls.add(block("peluche_" + name, () -> new Mueble(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOL).sound(SoundType.WOOL).strength(0.2F).ignitedByLava().noOcclusion(),
                    3, 0, 2, 13, 14, 13)));
        }
        return List.copyOf(dolls);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> block) {
        return BlockInit.registerWithItem(name, block);
    }
}
