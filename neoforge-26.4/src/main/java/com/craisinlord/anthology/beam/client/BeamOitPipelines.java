package com.craisinlord.anthology.beam.client;

import com.craisinlord.anthology.Anthology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;

final class BeamOitPipelines {
    private BeamOitPipelines() {
    }

    static RenderPipeline create(OitStage stage) {
        if (stage == null) {
            return BeamRenderTypes.BEAM_PIPELINE;
        }
        return RenderPipelines.finishDynamicPipeline(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET),
                Anthology.id("pipeline/beam"), true, stage, BeamRenderTypes::configure, "beam");
    }
}
