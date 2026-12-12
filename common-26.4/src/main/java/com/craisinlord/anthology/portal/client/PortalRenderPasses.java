package com.craisinlord.anthology.portal.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import net.minecraft.client.renderer.RenderPassLayouts;
import org.joml.Vector4fc;

public final class PortalRenderPasses {
    private PortalRenderPasses() {
    }

    public static void clear(RenderTarget target, Vector4fc color, double depth, int x, int y, int width, int height) {
        int left = Math.clamp(x, 0, target.width);
        int top = Math.clamp(y, 0, target.height);
        int right = Math.clamp(x + width, 0, target.width);
        int bottom = Math.clamp(y + height, 0, target.height);
        if (left >= right || top >= bottom || !target.hasDepth()) {
            return;
        }
        RenderPassDescriptor.Builder descriptor = RenderPassDescriptor.builder(RenderPassLayouts.COLOR_DEPTH);
        descriptor.withAttachment(target.getColorTextureView(), color);
        descriptor.withAttachment(target.getDepthTextureView(), (float) depth);
        try (RenderPass ignored = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                descriptor.build(new RenderPass.RenderArea(left, top, right - left, bottom - top)))) {
        }
    }
}
