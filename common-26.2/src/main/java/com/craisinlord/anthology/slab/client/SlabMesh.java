package com.craisinlord.anthology.slab.client;

import com.craisinlord.anthology.slab.SlabCells;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.RenderShape;
import com.mojang.blaze3d.vertex.PoseStack;

final class SlabMesh {
    private static final BlockModelResolver MODEL_RESOLVER = new BlockModelResolver(Minecraft.getInstance().getModelManager());

    private SlabMesh() {
    }

    static void submit(SlabCells cells, PoseStack poseStack, SubmitNodeCollector collector, int packedLight) {
        BlockModelRenderState model = new BlockModelRenderState();
        cells.forEach((x, y, z, state) -> {
            if (state.getRenderShape() != RenderShape.MODEL) {
                return;
            }
            poseStack.pushPose();
            poseStack.translate(x, y, z);
            model.clear();
            MODEL_RESOLVER.update(model, state, BlockDisplayContext.create());
            model.setupModel(poseStack.last().pose(), true);
            model.submit(poseStack, collector, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            poseStack.popPose();
        });
    }
}
