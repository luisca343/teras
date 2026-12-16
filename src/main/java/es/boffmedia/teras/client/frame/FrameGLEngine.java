package es.boffmedia.teras.client.frame;

import org.watermedia.api.media.MediaAPI;
import com.mojang.blaze3d.systems.RenderSystem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.watermedia.api.media.engines.GLEngine;

import java.util.concurrent.Executor;

/** Dispatch WaterMedia texture uploads to the Minecraft render thread. */
@OnlyIn(Dist.CLIENT)
final class FrameGLEngine {
    private FrameGLEngine() {}

    static GLEngine create(Thread renderThread, Executor renderThreadEx) {
        return MediaAPI.glEngine(renderThread, renderThreadEx);
    }

    /** Executor that runs {@code task} on the render thread before the next frame. */
    static Executor renderThreadExecutor() {
        return task -> RenderSystem.recordRenderCall(task::run);
    }
}
