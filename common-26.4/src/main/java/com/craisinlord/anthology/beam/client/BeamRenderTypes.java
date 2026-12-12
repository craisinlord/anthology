package com.craisinlord.anthology.beam.client;

import com.craisinlord.anthology.Anthology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.function.Function;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

public final class BeamRenderTypes {
    public static final RenderPipeline BEAM_PIPELINE = configure(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET))
            .withLocation(Anthology.id("pipeline/beam"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .build();
    public static final Function<OitStage, RenderPipeline> BEAM_OIT_PIPELINES = BeamOitPipelines::create;

    private static final Function<Identifier, RenderType> BEAM = Util.memoize(texture -> RenderType.create(
            "anthology_beam",
            RenderSetup.builder(BEAM_OIT_PIPELINES)
                    .withTexture("Sampler0", texture)
                    .useLightmap()
                    .affectsCrumbling()
                    .sortOnUpload()
                    .createRenderSetup()));

    private BeamRenderTypes() {
    }

    static RenderPipeline.Builder configure(RenderPipeline.Builder builder) {
        return builder.withVertexShader("core/entity")
                .withFragmentShader("core/entity")
                .withShaderDefine("EMISSIVE")
                .withShaderDefine("NO_OVERLAY")
                .withShaderDefine("NO_CARDINAL_LIGHTING")
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(DepthStencilState.DEFAULT);
    }

    public static RenderType beam(Identifier texture) {
        return BEAM.apply(texture);
    }
}
