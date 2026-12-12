package es.boffmedia.teras.client.capture;

import com.mojang.blaze3d.platform.InputConstants;
import es.boffmedia.teras.Teras;
import es.boffmedia.teras.mcef.TerasMCEF;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

/**
 * Notes quick capture: Ctrl+Alt+C tells every live SmartRotom page to open its capture box.
 *
 * <p>Vanilla already binds plain {@code C} (save hotbar), so the mapping carries
 * {@link KeyModifier#CONTROL} (no controls-screen conflict, plain C is untouched) and the tick also
 * requires Alt, because NeoForge has no combined Ctrl+Alt modifier.</p>
 */
@EventBusSubscriber(modid = Teras.MOD_ID, value = Dist.CLIENT)
public final class CaptureKeys {
    private CaptureKeys() {}

    private static final String CATEGORY = "key.categories.teras";

    /** Registered by {@link CaptureSetup}. */
    static final KeyMapping CAPTURE = new KeyMapping(
            "key.teras.capture", KeyConflictContext.UNIVERSAL, KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY);

    private static final String JS =
            "window.dispatchEvent(new CustomEvent('teras:capture',{detail:{}}))";

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        // Drain every tick so buffered presses never fire late.
        boolean pressed = false;
        while (CAPTURE.consumeClick()) {
            pressed = true;
        }
        if (pressed && Screen.hasControlDown() && Screen.hasAltDown()) {
            TerasMCEF.broadcastJS(JS);
        }
    }
}
