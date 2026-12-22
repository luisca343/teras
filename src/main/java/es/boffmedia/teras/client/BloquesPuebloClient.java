package es.boffmedia.teras.client;

import es.boffmedia.teras.Teras;
import es.boffmedia.teras.init.BloquesPueblo;
import es.boffmedia.teras.init.EntityInit;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.level.GrassColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** The two overgrown stones take their green from the biome, and a bench's seat draws nothing. */
@EventBusSubscriber(modid = Teras.MOD_ID, value = Dist.CLIENT)
public final class BloquesPuebloClient {
    private BloquesPuebloClient() {}

    @SubscribeEvent
    public static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> level == null || pos == null
                        ? GrassColor.getDefaultColor() : BiomeColors.getAverageGrassColor(level, pos),
                BloquesPueblo.OVERGROWN_STONE.get(), BloquesPueblo.OVERGROWN_DACITE.get());
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> GrassColor.getDefaultColor() | 0xFF000000,
                BloquesPueblo.OVERGROWN_STONE.get(), BloquesPueblo.OVERGROWN_DACITE.get());
    }

    @SubscribeEvent
    public static void onRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityInit.ASIENTO.get(), NoopRenderer::new);
    }
}
