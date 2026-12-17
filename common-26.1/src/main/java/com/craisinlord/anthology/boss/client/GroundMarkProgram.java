package com.craisinlord.anthology.boss.client;

import com.craisinlord.anthology.Anthology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderPipelines;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

final class GroundMarkProgram {
    static final String UNIFORM = "GroundMark";
    private static final int UNIFORM_SIZE = 32;
    private static final DepthStencilState ON_FLOOR = new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false, -1.0F, -4.0F);
    static final RenderPipeline SHADED = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Anthology.id("pipeline/ground_mark"))
            .withVertexShader(Anthology.id("core/ground_mark"))
            .withFragmentShader(Anthology.id("core/ground_mark"))
            .withUniform(UNIFORM, UniformType.UNIFORM_BUFFER)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
            .withDepthStencilState(ON_FLOOR)
            .withCull(false)
            .build();
    static final RenderPipeline PLAIN = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Anthology.id("pipeline/ground_mark_plain"))
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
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
