package com.craisinlord.anthology.portal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;

final class PortalShaderFeatures {
    private static RenderBuffers buffers;
    private static FeatureRenderDispatcher dispatcher;

    private PortalShaderFeatures() {
    }

    static FeatureRenderDispatcher dispatcher(Minecraft minecraft) {
        if (dispatcher == null) {
            RenderBuffers created = new RenderBuffers(0);
            created.fixedBufferPack().close();
            created.sectionBufferPool().close();
            buffers = created;
            dispatcher = new FeatureRenderDispatcher(created, minecraft.getModelManager(), minecraft.getAtlasManager(), minecraft.font,
                    minecraft.gameRenderer.gameRenderState());
        }
        return dispatcher;
    }

    static void endFrame() {
        if (buffers != null) {
            buffers.endFrame();
        }
    }

    static void release() {
        if (dispatcher != null) {
            dispatcher.close();
            dispatcher = null;
        }
        if (buffers != null) {
            buffers.close();
            buffers = null;
        }
    }
}
