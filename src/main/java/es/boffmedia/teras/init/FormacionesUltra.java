package es.boffmedia.teras.init;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.blocks.SetaBrillante;
import es.boffmedia.teras.worldgen.FormacionFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Where the ice, crystal, therium, mushrooms and canes of {@link BloquesPueblo} come from: Pixelmon's
 * Ultra Space, like the trees of {@link ArbolesUltra}. Only the two overgrown rocks are found in the
 * overworld, because there is nothing strange about them.
 *
 * <p>Biomes, distances and shapes are in {@code data/teras/worldgen} and
 * {@code data/teras/neoforge/biome_modifier}, under {@code formations}.</p>
 */
public final class FormacionesUltra {
    private FormacionesUltra() {}

    /** What a formation stands on, and sinks into on a slope. */
    public static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, id("formation_ground"));
    /** Plants that make room for one, besides whatever a player could build over. */
    public static final TagKey<Block> GIVES_WAY = TagKey.create(Registries.BLOCK, id("formation_gives_way"));

    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, Teras.MOD_ID);
    public static final DeferredHolder<Feature<?>, FormacionFeature> FORMATION = FEATURES.register("formation",
            () -> new FormacionFeature(FormacionFeature.Config.CODEC));

    private static final int RAW_LIGHT = 6;
    private static final int MUSHROOM_LIGHT = 5;

    /** Therium as it is dug up. The towns only had it carved. */
    public static final DeferredBlock<Block> RAW_THERIUM = BlockInit.registerWithItem("raw_therium",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                    .mapColor(MapColor.COLOR_LIGHT_GREEN).lightLevel(state -> RAW_LIGHT)));
    public static final DeferredItem<Item> THERIUM_SHARD = ItemInit.ITEMS.registerSimpleItem("therium_shard");

    public static final DeferredBlock<SetaBrillante> BLUE_GLOWSHROOM =
            mushroom("blue_glowshroom", MapColor.COLOR_LIGHT_BLUE);
    public static final DeferredBlock<SetaBrillante> PURPLE_GLOWSHROOM =
            mushroom("purple_glowshroom", MapColor.COLOR_MAGENTA);

    /** Called from {@link BlockInit}, so that these register along with everything else. */
    static void init() {}

    public static void register(IEventBus bus) {
        FEATURES.register(bus);
    }

    public static ResourceKey<ConfiguredFeature<?, ?>> formation(String name, boolean large) {
        return ResourceKey.create(Registries.CONFIGURED_FEATURE,
                id("formations/" + name + (large ? "_large" : "_small")));
    }

    private static DeferredBlock<SetaBrillante> mushroom(String name, MapColor color) {
        return BlockInit.registerWithItem(name, () -> new SetaBrillante(name,
                BlockBehaviour.Properties.ofFullCopy(Blocks.BROWN_MUSHROOM).mapColor(color)
                        .lightLevel(state -> MUSHROOM_LIGHT)));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Teras.MOD_ID, path);
    }
}
