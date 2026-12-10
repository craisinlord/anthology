package com.craisinlord.anthology.portal.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.renderer.LevelRenderer;

final class IrisPortalSceneCompat {
    private static final String[] IRIS_CLASSES = {
            "net.irisshaders.iris.Iris",
            "net.coderbot.iris.Iris"
    };
    private static final Field PIPELINE_FIELD;
    private static final Method GET_PIPELINE_MANAGER;
    private static final Method GET_PIPELINE;
    private static final Object IRIS_API;
    private static final Method IS_SHADER_PACK_IN_USE;
    private static final Method IS_RENDERING_SHADOW_PASS;
    private static final Class<?> PHASE_CLASS;
    private static final Method GET_PHASE;
    private static final Method SET_PHASE;

    static {
        Field field = null;
        Method manager = null;
        Method pipeline = null;
        for (String className : IRIS_CLASSES) {
            try {
                Class<?> iris = Class.forName(className);
                manager = iris.getMethod("getPipelineManager");
                pipeline = manager.getReturnType().getMethod("getPipelineNullable");
                field = LevelRenderer.class.getDeclaredField("pipeline");
                field.setAccessible(true);
                break;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                field = null;
            }
        }
        PIPELINE_FIELD = field;
        GET_PIPELINE_MANAGER = field == null ? null : manager;
        GET_PIPELINE = field == null ? null : pipeline;

        Object api = null;
        Method inUse = null;
        Method shadow = null;
        try {
            Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            api = apiClass.getMethod("getInstance").invoke(null);
            inUse = apiClass.getMethod("isShaderPackInUse");
            shadow = apiClass.getMethod("isRenderingShadowPass");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            api = null;
        }
        IRIS_API = api;
        IS_SHADER_PACK_IN_USE = api == null ? null : inUse;
        IS_RENDERING_SHADOW_PASS = api == null ? null : shadow;

        Class<?> phaseClass = null;
        Method getPhase = null;
        Method setPhase = null;
        for (String pipelinePackage : new String[] {"net.irisshaders.iris.pipeline.", "net.coderbot.iris.pipeline."}) {
            try {
                phaseClass = Class.forName(pipelinePackage + "WorldRenderingPhase");
                Class<?> pipelineClass = Class.forName(pipelinePackage + "WorldRenderingPipeline");
                getPhase = pipelineClass.getMethod("getPhase");
                setPhase = pipelineClass.getMethod("setPhase", phaseClass);
                break;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                phaseClass = null;
            }
        }
        PHASE_CLASS = phaseClass;
        GET_PHASE = phaseClass == null ? null : getPhase;
        SET_PHASE = phaseClass == null ? null : setPhase;
    }

    private IrisPortalSceneCompat() {
    }

    static boolean shaderPackInUse() {
        if (IRIS_API == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(IS_SHADER_PACK_IN_USE.invoke(IRIS_API));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    static boolean renderingShadowPass() {
        if (IRIS_API == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(IS_RENDERING_SHADOW_PASS.invoke(IRIS_API));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    static Object phase() {
        Object pipeline = activePipeline();
        if (pipeline == null || GET_PHASE == null) {
            return null;
        }
        try {
            return GET_PHASE.invoke(pipeline);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    static void setPhase(String name) {
        if (PHASE_CLASS == null) {
            return;
        }
        for (Object constant : PHASE_CLASS.getEnumConstants()) {
            if (((Enum<?>) constant).name().equals(name)) {
                setPhase(constant);
                return;
            }
        }
    }

    static void setPhase(Object phase) {
        Object pipeline = activePipeline();
        if (pipeline == null || phase == null || SET_PHASE == null) {
            return;
        }
        try {
            SET_PHASE.invoke(pipeline, phase);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    private static Object activePipeline() {
        if (GET_PIPELINE == null) {
            return null;
        }
        try {
            return GET_PIPELINE.invoke(GET_PIPELINE_MANAGER.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    static boolean begin(LevelRenderer renderer) {
        if (PIPELINE_FIELD == null) {
            return false;
        }
        try {
            if (PIPELINE_FIELD.get(renderer) != null) {
                return false;
            }
            Object pipeline = GET_PIPELINE.invoke(GET_PIPELINE_MANAGER.invoke(null));
            if (pipeline == null) {
                return false;
            }
            PIPELINE_FIELD.set(renderer, pipeline);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    static void end(LevelRenderer renderer, boolean installed) {
        if (!installed) {
            return;
        }
        try {
            PIPELINE_FIELD.set(renderer, null);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }
}
