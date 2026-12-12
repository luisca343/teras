package es.boffmedia.teras.client.capture;

import es.boffmedia.teras.Teras;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/** Mod-bus registration of the capture keybind (the {@code CameraSetup} split). */
@EventBusSubscriber(modid = Teras.MOD_ID, value = Dist.CLIENT)
public final class CaptureSetup {
    private CaptureSetup() {}

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(CaptureKeys.CAPTURE);
    }
}
