package es.boffmedia.teras.init;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.blocks.BloqueAguasTermales;
import es.boffmedia.teras.blocks.BloqueTeras;
import es.boffmedia.teras.blocks.Funko;
import es.boffmedia.teras.blocks.Mueble;
import es.boffmedia.teras.blocks.PictureFrame;
import es.boffmedia.teras.blocks.Recreativa;
import es.boffmedia.teras.items.ObjetoColocable;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class BlockInit {
    private BlockInit() {}

    /** 1.16.5 passed 100 <em>ticks</em>; the 1.21 {@link FlowerBlock} constructor takes seconds. */
    private static final float LAVENDER_STEW_SECONDS = 5.0F;

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Teras.MOD_ID);

    /** Block only — the funko item is a custom {@link es.boffmedia.teras.items.FunkoItem}, see {@link ItemInit#FUNKO}. */
    public static final DeferredBlock<Funko> FUNKO = BLOCKS.register("funko",
            () -> new Funko(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOL)
                    .sound(SoundType.WOOL)
                    .strength(0.8F)
                    .noOcclusion()));

    /** Empty model — {@code FrameRenderer} draws the media. See {@link es.boffmedia.teras.blockentity.FrameBlockEntity}. */
    public static final DeferredBlock<PictureFrame> PICTURE_FRAME = registerWithItem("picture_frame",
            () -> new PictureFrame(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY)
                    .sound(SoundType.METAL)
                    .strength(0.8F)
                    .noOcclusion()));

    /** The record player. See {@link es.boffmedia.teras.blocks.Tocadiscos} — built, not ported. */
    public static final DeferredBlock<es.boffmedia.teras.blocks.Tocadiscos> TOCADISCOS =
            registerWithItem("tocadiscos", () -> new es.boffmedia.teras.blocks.Tocadiscos(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.WOOD)
                            .sound(SoundType.WOOD)
                            .strength(1.5F)));

    public static final DeferredBlock<CarpetBlock> TWISTER_AMARILLO = twister("twister_amarillo", MapColor.COLOR_YELLOW);
    public static final DeferredBlock<CarpetBlock> TWISTER_AZUL = twister("twister_azul", MapColor.COLOR_BLUE);
    public static final DeferredBlock<CarpetBlock> TWISTER_ROJO = twister("twister_rojo", MapColor.COLOR_RED);
    public static final DeferredBlock<CarpetBlock> TWISTER_VERDE = twister("twister_verde", MapColor.COLOR_GREEN);

    public static final DeferredBlock<FlowerBlock> LAVENDER = registerWithItem("lavender",
            () -> new FlowerBlock(MobEffects.NIGHT_VISION, LAVENDER_STEW_SECONDS,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.POPPY)));

    /**
     * Three pieces the 1.16.5 towns were furnished with and the 1.21.1 pack has nothing close to.
     * Scenery only: the television shows nothing (that is {@link #PICTURE_FRAME}'s job) and the
     * arcade plays nothing.
     */
    public static final DeferredBlock<Mueble> TELEVISOR = registerWithItem("televisor",
            () -> new Mueble(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .sound(SoundType.METAL)
                    .strength(0.8F)
                    .noOcclusion(), 3, 16));

    public static final DeferredBlock<Mueble> BIOMBO = registerWithItem("biombo",
            () -> new Mueble(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .sound(SoundType.WOOD)
                    .strength(0.8F)
                    .ignitedByLava()
                    .noOcclusion(), 2, 28));

    public static final DeferredBlock<Recreativa> RECREATIVA = registerWithItem("recreativa",
            () -> new Recreativa(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLACK)
                    .sound(SoundType.METAL)
                    .strength(1.5F)
                    .noOcclusion()));

    /**
     * The wall a secret room hides behind. Its own block rather than vanilla cracked bricks so a
     * dungeon can dress its walls however it likes without the hint becoming invisible — and so
     * the hint means one thing and one thing only. Opening is an interaction handled by the run
     * loop against the doorway volume, so the block is never actually broken; the strength is
     * there for the case of an op in creative wandering a floor.
     */
    public static final DeferredBlock<Block> MURO_AGRIETADO = registerWithItem("muro_agrietado",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .sound(SoundType.STONE)
                    .strength(50.0F, 1200.0F)
                    .requiresCorrectToolForDrops()));

    /**
     * The gate a sealed room drops in front of you. Its own block rather than iron bars because a
     * gate has to be seen through — you should be able to read the room you are locked in, and
     * shoot out of it — while still reading as one lattice across a 3×3 doorway, which panes cannot
     * do: they connect to their neighbours and end up a cage. {@code noOcclusion} is what lets
     * light and sightlines through a block that still has full collision.
     */
    public static final DeferredBlock<Block> REJA = registerWithItem("reja",
            () -> new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .sound(SoundType.METAL)
                    .strength(50.0F, 1200.0F)
                    .requiresCorrectToolForDrops()
                    .noOcclusion()));

    /** The mark at the centre of the Acreedor's gate. Lit, faintly, so the pact is visible in the dark. */
    public static final DeferredBlock<Block> MARCA_PACTO = marca("marca_pacto", MapColor.COLOR_BLACK);

    /** The Orden's counter-mark, on her gate. See {@link #MARCA_PACTO}. */
    public static final DeferredBlock<Block> MARCA_ORDEN = marca("marca_orden", MapColor.QUARTZ);

    /**
     * Combat webbing. No block item: it is placed by enemies and cleared by a left-click, never
     * held — and a web in someone's inventory would be a dungeon mechanic leaving the dungeon.
     *
     * <p>{@code noCollission} is the <i>default</i> state's shape only; the block overrides
     * {@code getCollisionShape} so its dense state is solid. {@code noOcclusion} keeps thin webbing
     * from darkening the room it sits in.</p>
     */
    public static final DeferredBlock<es.boffmedia.teras.dungeon.mecanica.TelaranaBlock> TELARANA =
            BLOCKS.register("telarana",
                    () -> new es.boffmedia.teras.dungeon.mecanica.TelaranaBlock(
                            BlockBehaviour.Properties.of()
                                    .mapColor(MapColor.WOOL)
                                    .sound(SoundType.WOOL)
                                    .strength(1.0F)
                                    .noCollission()
                                    .noOcclusion()
                                    .dynamicShape()));

    public static final DeferredBlock<BloqueAguasTermales> AGUAS_TERMALES = BLOCKS.register("aguas_termales",
            () -> new BloqueAguasTermales(FluidInit.AGUAS_TERMALES_SOURCE.get(),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).randomTicks()));

    /** One block plus one {@link ObjetoColocable} per {@link ComidasTeras#COMIDAS} entry. */
    public static final List<DeferredBlock<BloqueTeras>> COMIDAS = registerComidas();

    static {
        BloquesPueblo.init();
        ArbolesUltra.init();
        FormacionesUltra.init();
    }

    private static DeferredBlock<Block> marca(String name, MapColor color) {
        return registerWithItem(name, () -> new Block(BlockBehaviour.Properties.of()
                .mapColor(color)
                .sound(SoundType.DEEPSLATE)
                .strength(50.0F, 1200.0F)
                .requiresCorrectToolForDrops()
                .lightLevel(state -> 3)));
    }

    private static DeferredBlock<CarpetBlock> twister(String name, MapColor color) {
        return registerWithItem(name, () -> new CarpetBlock(BlockBehaviour.Properties.of()
                .mapColor(color)
                .sound(SoundType.WOOL)
                .strength(0.1F)
                .pushReaction(PushReaction.DESTROY)
                .ignitedByLava()));
    }

    private static List<DeferredBlock<BloqueTeras>> registerComidas() {
        List<DeferredBlock<BloqueTeras>> blocks = new ArrayList<>();
        for (ComidasTeras.Comida comida : ComidasTeras.COMIDAS) {
            // Not ofFullCopy(STONE): that drags in requiresCorrectToolForDrops + strength 1.5, so a
            // food broken by hand would drop nothing. 1.16.5's Material.STONE was instant-break.
            DeferredBlock<BloqueTeras> block = BLOCKS.register(comida.nombre(),
                    () -> new BloqueTeras(BlockBehaviour.Properties.of()
                            .mapColor(MapColor.STONE)
                            .sound(SoundType.STONE)
                            .instabreak()
                            .noOcclusion(),
                            comida.hitbox()));
            ItemInit.ITEMS.registerItem(comida.nombre(),
                    props -> new ObjetoColocable(block.get(), comida.animacion(), props),
                    new Item.Properties().food(comida.food()));
            blocks.add(block);
        }
        return blocks;
    }

    static <B extends Block> DeferredBlock<B> registerWithItem(String name, Supplier<B> block) {
        DeferredBlock<B> registered = BLOCKS.register(name, block);
        ItemInit.ITEMS.registerSimpleBlockItem(registered);
        return registered;
    }
}
