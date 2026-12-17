package com.craisinlord.anthology.boss.client;

import com.craisinlord.anthology.Anthology;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

final class GroundMarkProgram {
    static final String UNIFORM = "GroundMark";
    private static final int UNIFORM_SIZE = 32;
    private static final BindGroupLayout GROUND_MARK_LAYOUT = BindGroupLayout.builder()
            .withUniform(UNIFORM, UniformType.UNIFORM_BUFFER)
            .build();
    private static final DepthStencilState ON_FLOOR = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1.0F, 4.0F);
    private static final RenderPipeline.Snippet MATRICES = RenderPipeline.builder()
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .buildSnippet();
    static final RenderPipeline SHADED = RenderPipeline.builder(MATRICES)
            .withLocation(id("pipeline/ground_mark"))
            .withVertexShader(id("core/ground_mark"))
            .withFragmentShader(id("core/ground_mark"))
            .withBindGroupLayout(GROUND_MARK_LAYOUT)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(ON_FLOOR)
            .withCull(false)
            .build();
    static final RenderPipeline PLAIN = RenderPipeline.builder(MATRICES)
            .withLocation(id("pipeline/ground_mark_plain"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(ON_FLOOR)
            .withCull(false)
            .build();

    private static final List<GpuBuffer> SHAPES = new ArrayList<>();
    private static int cursor;
    private static boolean failed;
    @Nullable
    private static Method irisInstance;
    @Nullable
    private static Method irisShaderPackInUse;
    private static boolean irisChecked;

    private GroundMarkProgram() {
    }

    static List<RenderPipeline> pipelines() {
        return List.of(SHADED, PLAIN);
    }

    static boolean available() {
        return !failed && !shaderPackActive();
    }

    static void fail(RuntimeException exception) {
        if (!failed) {
            Anthology.LOGGER.error("Failed to draw ground marks with their shader, using plain quads", exception);
        }
        failed = true;
    }

    static void beginFrame() {
        cursor = 0;
    }

    static GpuBufferSlice shape(int shape, float centerX, float centerZ, float first, float second, float fill, float angle) {
        while (SHAPES.size() <= cursor) {
            SHAPES.add(RenderSystem.getDevice().createBuffer(() -> "Anthology ground mark UBO", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    UNIFORM_SIZE));
        }
        GpuBuffer buffer = SHAPES.get(cursor++);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, UNIFORM_SIZE)
                    .putVec4(first, second, fill, angle)
                    .putVec2(centerX, centerZ)
                    .putInt(shape)
                    .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), data);
        }
        return buffer.slice(0L, UNIFORM_SIZE);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Anthology.MODID, path);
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
