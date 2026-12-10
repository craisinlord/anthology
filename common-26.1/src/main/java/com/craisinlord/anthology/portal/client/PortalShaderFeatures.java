package com.craisinlord.anthology.portal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;

final class PortalShaderFeatures {
    private static FeatureRenderDispatcher dispatcher;

    private PortalShaderFeatures() {
    }

    static FeatureRenderDispatcher dispatcher(Minecraft minecraft) {
        if (dispatcher == null) {
            RenderBuffers buffers = minecraft.renderBuffers();
            dispatcher = new FeatureRenderDispatcher(new SubmitNodeStorage(), minecraft.getModelManager(), buffers.bufferSource(),
                    minecraft.getAtlasManager(), buffers.outlineBufferSource(), buffers.crumblingBufferSource(), minecraft.font,
                    minecraft.gameRenderer.getGameRenderState());
        }
        return dispatcher;
    }

    static void endFrame() {
    }

    static void release() {
        dispatcher = null;
    }
}
