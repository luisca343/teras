package es.boffmedia.teras.init;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.blocks.BroteUltra;
import es.boffmedia.teras.worldgen.ArbolFeature;
import es.boffmedia.teras.worldgen.ArboledaPlacement;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The trees the eleven woods of {@link BloquesPueblo} come from. They grow in Pixelmon's Ultra Space
 * and nowhere else: the Nether and the End are closed on the server, and the overworld keeps to
 * natural woods.
 *
 * <p>Which biome each one takes, how far apart the groves are and what the trees look like is all in
 * {@code data/teras/worldgen} and {@code data/teras/neoforge/biome_modifier}.</p>
 */
public final class ArbolesUltra {
    private ArbolesUltra() {}

    /** Not a key taken from Pixelmon, which is optional. */
    public static final ResourceLocation ULTRA_SPACE = ResourceLocation.fromNamespaceAndPath("pixelmon", "ultra_space");

    /** Grass, sand, concrete powder and bare stone: what the ground of Ultra Space is made of. */
    public static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, id("ultra_tree_ground"));

    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, Teras.MOD_ID);
    private static final DeferredRegister<PlacementModifierType<?>> PLACEMENTS =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, Teras.MOD_ID);

    public static final DeferredHolder<Feature<?>, ArbolFeature> TREE = FEATURES.register("ultra_tree",
            () -> new ArbolFeature(ArbolFeature.Config.CODEC));
    public static final DeferredHolder<PlacementModifierType<?>, PlacementModifierType<ArboledaPlacement>> GROVE =
            PLACEMENTS.register("grove", () -> () -> ArboledaPlacement.CODEC);

    /** By wood. One sapling makes the young tree, four in a square the grown one. */
    public static final Map<String, DeferredBlock<BroteUltra>> SAPLINGS = saplings();

    /** Called from {@link BlockInit}, so that these register along with everything else. */
    static void init() {}

    public static void register(IEventBus bus) {
        FEATURES.register(bus);
        PLACEMENTS.register(bus);
    }

    public static ResourceKey<ConfiguredFeature<?, ?>> tree(String wood, boolean grown) {
        return ResourceKey.create(Registries.CONFIGURED_FEATURE, id("ultra/" + wood + (grown ? "_grown" : "_young")));
    }

    private static Map<String, DeferredBlock<BroteUltra>> saplings() {
        Map<String, DeferredBlock<BroteUltra>> all = new LinkedHashMap<>();
        for (BloquesPueblo.Madera wood : BloquesPueblo.MADERAS) {
            TreeGrower grower = new TreeGrower(Teras.MOD_ID + "_" + wood.id(), Optional.of(tree(wood.id(), true)),
                    Optional.of(tree(wood.id(), false)), Optional.empty());
            all.put(wood.id(), BlockInit.registerWithItem(wood.id() + "_sapling",
                    () -> new BroteUltra(grower, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING)
                            .mapColor(wood.get("leaves").defaultMapColor()))));
        }
        return Collections.unmodifiableMap(all);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Teras.MOD_ID, path);
    }
}
