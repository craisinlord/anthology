package com.craisinlord.anthology.portal.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

final class PortalShaderClip {
    private static TextureTarget mask;

    private PortalShaderClip() {
    }

    static void begin(RenderTarget mainTarget, MeshData aperture) {
        TextureTarget target;
        try {
            target = ensureMask(mainTarget.width, mainTarget.height);
            target.copyDepthFrom(mainTarget);
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(target.getColorTexture(), 0);
        } catch (RuntimeException exception) {
            aperture.close();
            throw exception;
        }
        PortalViewDraw.drawClip(target, PortalViewPipelines.PORTAL_MASK, aperture, () -> {
        }, () -> {
        });
        PortalViewDraw.drawClip(mainTarget, PortalViewPipelines.PORTAL_CARVE, fullscreen(true), target.getColorTextureView(), null, sampler());
    }

    static void end(RenderTarget mainTarget) {
        if (mask == null) {
            return;
        }
        PortalViewDraw.drawClip(mainTarget, PortalViewPipelines.PORTAL_RESTORE, fullscreen(false), mask.getColorTextureView(),
                mask.getDepthTextureView(), sampler());
    }

    static void release() {
        if (mask != null) {
            mask.destroyBuffers();
            mask = null;
        }
    }

    private static TextureTarget ensureMask(int width, int height) {
        if (mask == null) {
            mask = new TextureTarget("Portal gun shader mask", width, height, true);
        } else if (mask.width != width || mask.height != height) {
            mask.resize(width, height);
        }
        return mask;
    }

    private static GpuSampler sampler() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    }

    private static MeshData fullscreen(boolean withDepthValues) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,
                withDepthValues ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION);
        float[][] corners = {{-1.0F, -1.0F}, {3.0F, -1.0F}, {-1.0F, 3.0F}};
        for (float[] corner : corners) {
            if (withDepthValues) {
                buffer.addVertex(corner[0], corner[1], 0.0F).setColor(255, 0, 0, 255);
            } else {
                buffer.addVertex(corner[0], corner[1], 0.0F);
            }
        }
        return buffer.buildOrThrow();
    }
}
