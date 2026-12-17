package com.craisinlord.anthology.boss.client;

import com.craisinlord.anthology.Anthology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

final class GroundMarkProgram {
    private static final float UNIT = 32767.0F;
    static final VertexFormat FORMAT = VertexFormat.builder(0)
            .addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
            .addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
            .addAttribute(DefaultVertexFormat.UV3_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
            .addAttribute(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME, GpuFormat.R32_FLOAT)
            .addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
            .addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, GpuFormat.RG16_SINT)
            .build();
    private static final DepthStencilState ON_FLOOR = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1.0F, 4.0F);
    private static final RenderPipeline.Snippet MATRICES = RenderPipeline.builder()
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .buildSnippet();
    static final Function<OitStage, RenderPipeline> SHADED = staged("ground_mark", () -> RenderPipeline.builder(MATRICES)
            .withVertexShader(Anthology.id("core/ground_mark"))
            .withFragmentShader(Anthology.id("core/ground_mark"))
            .withVertexBinding(0, FORMAT)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false));
    static final Function<OitStage, RenderPipeline> PLAIN = staged("ground_mark_plain", () -> RenderPipeline.builder(MATRICES)
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(false));
    static final RenderType SHADED_TYPE = RenderType.create("anthology_ground_mark", RenderSetup.builder(SHADED).createRenderSetup());
    static final RenderType PLAIN_TYPE = RenderType.create("anthology_ground_mark_plain", RenderSetup.builder(PLAIN).createRenderSetup());

    private static boolean failed;
    private static boolean flatChecked;
    private static boolean oitChecked;
    @Nullable
    private static Method irisInstance;
    @Nullable
    private static Method irisShaderPackInUse;
    private static boolean irisChecked;

    private GroundMarkProgram() {
    }

    static boolean available(boolean oit) {
        return !failed && !shaderPackActive() && compiled(oit);
    }

    static int angle(float angle) {
        return Math.round(Mth.positiveModulo(angle, Mth.TWO_PI) / Mth.TWO_PI * UNIT);
    }

    static int unit(float value) {
        return Math.round(Math.clamp(value, 0.0F, 1.0F) * UNIT);
    }

    private static Function<OitStage, RenderPipeline> staged(String name, Supplier<RenderPipeline.Builder> base) {
        RenderPipeline flat = base.get()
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(ON_FLOOR)
                .withLocation(Anthology.id("pipeline/" + name))
                .build();
        Map<OitStage, RenderPipeline> stages = new EnumMap<>(OitStage.class);
        for (OitStage stage : OitStage.values()) {
            stages.put(stage, base.get()
                    .withSnippet(snippet(stage))
                    .withDepthStencilState(ON_FLOOR)
                    .withLocation(Anthology.id("pipeline/oit_" + stage.name().toLowerCase(Locale.ROOT) + "_" + name))
                    .build());
        }
        return stage -> stage == null ? flat : stages.get(stage);
    }

    private static RenderPipeline.Snippet snippet(OitStage stage) {
        return switch (stage) {
            case DEPTH_BOUNDS -> RenderPipelines.OIT_DEPTH_BOUNDS_SNIPPET;
            case TRANSMITTANCE -> RenderPipelines.OIT_TRANSMITTANCE_SNIPPET;
            case ACCUMULATE -> RenderPipelines.OIT_ACCUMULATE_SNIPPET;
        };
    }

    private static boolean compiled(boolean oit) {
        if (oit ? oitChecked : flatChecked) {
            return true;
        }
        try {
            if (oit) {
                for (OitStage stage : OitStage.values()) {
                    if (RenderSystem.getCompiledPipelineNullable(SHADED.apply(stage), stage.subpass()) == null) {
                        fail(null);
                        return false;
                    }
                }
                oitChecked = true;
            } else {
                if (RenderSystem.getCompiledPipelineNullable(SHADED.apply(null), RenderPassLayouts.COLOR_DEPTH.subpass(0)) == null) {
                    fail(null);
                    return false;
                }
                flatChecked = true;
            }
            return true;
        } catch (RuntimeException exception) {
            fail(exception);
            return false;
        }
    }

    private static void fail(@Nullable RuntimeException exception) {
        if (!failed) {
            if (exception == null) {
                Anthology.LOGGER.error("Failed to compile the ground mark shader, using plain quads");
            } else {
                Anthology.LOGGER.error("Failed to draw ground marks with their shader, using plain quads", exception);
            }
        }
        failed = true;
    }

    private static boolean shaderPackActive() {
        if (!irisChecked) {
            irisChecked = true;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisInstance = api.getMethod("getInstance");
                irisShaderPackInUse = api.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException | LinkageError ignored) {
                irisInstance = null;
                irisShaderPackInUse = null;
            }
        }
        if (irisInstance == null || irisShaderPackInUse == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(irisShaderPackInUse.invoke(irisInstance.invoke(null)));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return false;
        }
    }
}
