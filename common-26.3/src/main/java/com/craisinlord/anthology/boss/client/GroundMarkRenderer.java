package com.craisinlord.anthology.boss.client;

import com.craisinlord.anthology.boss.BossClock;
import com.craisinlord.anthology.boss.ground.GroundMark;
import com.craisinlord.anthology.boss.ground.GroundMarkSource;
import com.craisinlord.anthology.boss.ground.GroundSurface;
import com.craisinlord.anthology.gravity.GravityApi;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class GroundMarkRenderer {
    private static final float LIFT = 0.012F;
    private static final double CELL_MARGIN = 0.75D;
    private static final double SHADOW_GLIDE_TICKS = 10.0D;
    private static final int PLAIN_PIXELS = 4;
    private static final double TRAP_PULSE_SPEED = 0.45D;
    private static final long TOPS_MAX_AGE_TICKS = 20L;
    private static final double ANGLE_STEP = Math.PI * 2.0D / 256.0D;
    private static final double SNAP_MARGIN = 0.71D;
    private static final int INITIAL_BUFFER_SIZE = 262144;
    private static final long VERTEX_ALIGNMENT = 16L;
    private static final Map<TopsKey, CachedTops> TOPS = new HashMap<>();
    private static final Set<TopsKey> USED = new HashSet<>();
    private static final Set<Entity> SOURCES = Collections.newSetFromMap(new WeakHashMap<>());
    private static final List<Placed> MARKS = new ArrayList<>();
    @Nullable
    private static ByteBufferBuilder bytes;

    private GroundMarkRenderer() {
    }

    public static void track(Entity entity) {
        if (entity instanceof GroundMarkSource && entity.level().isClientSide()) {
            SOURCES.add(entity);
        }
    }

    public static void untrack(Entity entity) {
        if (entity instanceof GroundMarkSource) {
            SOURCES.remove(entity);
        }
    }

    public static List<RenderPipeline> pipelines() {
        return GroundMarkProgram.pipelines();
    }

    public static void render(CameraRenderState camera, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            SOURCES.clear();
            TOPS.clear();
            return;
        }
        if (camera == null || !camera.initialized) {
            return;
        }
        if (SOURCES.isEmpty()) {
            TOPS.clear();
            return;
        }
        double now = BossClock.renderTime(partialTick);
        List<Placed> marks = MARKS;
        marks.clear();
        for (Entity entity : SOURCES) {
            if (entity.isRemoved() || entity.level() != minecraft.level) {
                continue;
            }
            GroundMarkSource source = (GroundMarkSource) entity;
            boolean upsideDown = GravityApi.isGravityInverted(entity);
            for (GroundMark mark : source.groundMarks()) {
                if (mark.visible(now)) {
                    GroundMark placed = mark.follows() ? aimed(minecraft.level, entity, mark, partialTick) : mark;
                    if (placed != null) {
                        marks.add(new Placed(mark, placed, upsideDown, source));
                    }
                }
            }
        }
        if (marks.isEmpty()) {
            TOPS.clear();
            return;
        }
        marks.sort(Comparator.comparingInt(placed -> layer(placed.mark())));

        GpuBufferSlice projection = RenderSystem.getProjectionMatrixBuffer();
        if (projection == null) {
            marks.clear();
            return;
        }
        Matrix4f view = new Matrix4f(camera.viewRotationMatrix);
        boolean shader = GroundMarkProgram.available();
        GroundMarkProgram.beginFrame();
        long gameTime = minecraft.level.getGameTime();
        for (Placed placed : marks) {
            draw(minecraft.level, camera.pos, view, projection, placed, now, partialTick, shader && GroundMarkProgram.available(), gameTime);
        }
        marks.clear();
        TOPS.entrySet().removeIf(entry -> !USED.contains(entry.getKey()) || gameTime - entry.getValue().built() > TOPS_MAX_AGE_TICKS
                || entry.getValue().built() > gameTime);
        USED.clear();
    }

    @Nullable
    private static GroundMark aimed(Level level, Entity source, GroundMark mark, float partialTick) {
        Entity followed = level.getEntity(mark.follow());
        return followed == null ? null : mark.aimed(source.getPosition(partialTick), followed.getPosition(partialTick));
    }

    private static int layer(GroundMark mark) {
        return switch (mark.shape()) {
            case SHADOW -> 0;
            case RING, TRAP -> 2;
            default -> 1;
        };
    }

    private static void draw(Level level, Vec3 camera, Matrix4f view, GpuBufferSlice projection, Placed placed, double now, float partialTick,
                             boolean shader, long gameTime) {
        GroundMark mark = placed.mark();
        Vec3 center = center(level, mark, now, partialTick);
        float fill = (float) mark.fill(now);
        float first = mark.first();
        float inner = 0.0F;
        float second = mark.second();
        float angle = mark.angle();
        if (mark.shape() == GroundMark.Shape.RING) {
            first = (float) mark.front(now);
            inner = first - GroundMarkPaint.RING_HALF_WIDTH - 1.0F;
            if (first >= mark.first()) {
                return;
            }
        } else if (mark.shape() == GroundMark.Shape.SHADOW) {
            first = Mth.lerp(fill, mark.first(), mark.second());
        } else if (mark.shape() == GroundMark.Shape.TRAP) {
            fill = (float) (0.5D + 0.5D * Math.sin(now * TRAP_PULSE_SPEED));
        } else if (mark.shape() == GroundMark.Shape.SWEEP && now >= mark.strike()) {
            second = 1.0F;
            angle += (float) mark.turned(now);
        } else if (mark.shape() == GroundMark.Shape.WEDGE) {
            angle = (float) mark.angleAt(now);
        }
        List<Top> tops = cachedTops(level, placed, center, gameTime);
        int originX = Mth.floor(center.x);
        int originZ = Mth.floor(center.z);
        float centerX = (float) (center.x - originX);
        float centerZ = (float) (center.z - originZ);
        GpuBufferSlice shape = null;
        if (shader) {
            try {
                shape = GroundMarkProgram.shape(mark.shape().ordinal(), centerX, centerZ, first, second, fill, angle);
            } catch (RuntimeException exception) {
                GroundMarkProgram.fail(exception);
                shader = false;
            }
        }
        if (bytes == null) {
            bytes = new ByteBufferBuilder(INITIAL_BUFFER_SIZE);
        }
        Matrix4f matrix = new Matrix4f();
        BufferBuilder buffer = new BufferBuilder(bytes, PrimitiveTopology.QUADS, shader ? DefaultVertexFormat.POSITION_TEX : DefaultVertexFormat.POSITION_COLOR);
        for (Top top : tops) {
            if (mark.shape() == GroundMark.Shape.RING) {
                double distance = Math.sqrt(Mth.square((top.x0 + top.x1) * 0.5D - center.x) + Mth.square((top.z0 + top.z1) * 0.5D - center.z));
                if (distance < inner || distance > first + GroundMarkPaint.RING_HALF_WIDTH + 1.0F) {
                    continue;
                }
            }
            if (shader) {
                quad(buffer, matrix, camera, top, originX, originZ);
            } else {
                plain(buffer, matrix, camera, top, mark, originX, originZ, centerX, centerZ, first, second, fill, angle);
            }
        }
        MeshData mesh = buffer.build();
        if (mesh == null) {
            return;
        }
        if (shader) {
            try {
                submit(GroundMarkProgram.SHADED, mesh, view, projection, shape);
            } catch (RuntimeException exception) {
                GroundMarkProgram.fail(exception);
            }
        } else {
            submit(GroundMarkProgram.PLAIN, mesh, view, projection, null);
        }
    }

    private static void submit(RenderPipeline pipeline, MeshData mesh, Matrix4f view, GpuBufferSlice projection, @Nullable GpuBufferSlice shape) {
        try {
            RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            MeshData.DrawState drawState = mesh.drawState();
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            GpuBufferSlice vertices = encoder.transientMemory().uploadGpu(mesh.vertexBuffer(), VERTEX_ALIGNMENT, GpuBuffer.USAGE_VERTEX);
            RenderSystem.AutoStorageIndexBuffer autoIndices = RenderSystem.getSequentialBuffer(drawState.primitiveTopology());
            GpuBuffer indices = autoIndices.getBuffer(drawState.indexCount());
            GpuBufferSlice transforms = RenderSystem.getDynamicUniforms()
                    .writeTransform(view, new Vector4f(1.0F, 1.0F, 1.0F, 1.0F), new Vector3f(), new Matrix4f());
            try (RenderPass pass = encoder.createRenderPass(() -> "Anthology ground marks", target.getColorTextureView(), Optional.empty(),
                    target.hasDepth() ? target.getDepthTextureView() : null, OptionalDouble.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
                pass.setUniform("DynamicTransforms", transforms);
                pass.setUniform("Projection", projection);
                if (shape != null) {
                    pass.setUniform(GroundMarkProgram.UNIFORM, shape);
                }
                pass.setVertexBuffer(0, vertices);
                pass.setIndexBuffer(indices, autoIndices.type());
                pass.drawIndexed(drawState.indexCount(), 1, 0, 0, 0);
            }
        } finally {
            mesh.close();
        }
    }

    private static Vec3 center(Level level, GroundMark mark, double now, float partialTick) {
        if (mark.follow() < 0) {
            return mark.center();
        }
        Entity followed = level.getEntity(mark.follow());
        if (followed == null) {
            return mark.center();
        }
        double glide = Mth.clamp((now - mark.show()) / SHADOW_GLIDE_TICKS, 0.0D, 1.0D);
        return mark.center().lerp(followed.getPosition(partialTick), glide * glide * (3.0D - 2.0D * glide));
    }

    private static List<Top> cachedTops(Level level, Placed placed, Vec3 center, long gameTime) {
        GroundMark mark = placed.mark();
        boolean moving = placed.original().follow() >= 0;
        int blockX = Mth.floor(center.x);
        int blockY = Mth.floor(center.y);
        int blockZ = Mth.floor(center.z);
        int angleStep = moving && mark.shape() == GroundMark.Shape.AIM_LANE ? (int) Math.round(mark.angle() / ANGLE_STEP) : 0;
        TopsKey key = new TopsKey(placed.original(), placed.source(), placed.upsideDown(), blockX, blockY, blockZ, angleStep);
        USED.add(key);
        CachedTops cached = TOPS.get(key);
        if (cached != null && gameTime - cached.built() <= TOPS_MAX_AGE_TICKS && cached.built() <= gameTime) {
            return cached.tops();
        }
        List<Top> tops;
        if (moving) {
            Vec3 snapped = new Vec3(blockX + 0.5D, center.y, blockZ + 0.5D);
            boolean lane = mark.shape() == GroundMark.Shape.AIM_LANE;
            GroundMark built = new GroundMark(mark.shape(), snapped.x, snapped.y, snapped.z, mark.first(), mark.second(),
                    lane ? (float) (angleStep * ANGLE_STEP) : mark.angle(), mark.show(), mark.strike(), mark.hold(), mark.speed(), mark.follow());
            double margin = CELL_MARGIN + SNAP_MARGIN + (lane ? mark.second() * ANGLE_STEP * 0.5D : 0.0D);
            tops = tops(level, built, snapped, placed.upsideDown(), placed.source(), margin);
        } else {
            tops = tops(level, mark, mark.center(), placed.upsideDown(), placed.source(), CELL_MARGIN);
        }
        TOPS.put(key, new CachedTops(tops, gameTime));
        return tops;
    }

    private static List<Top> tops(Level level, GroundMark mark, Vec3 center, boolean upsideDown, GroundMarkSource source, double margin) {
        List<Top> tops = new ArrayList<>();
        double reach = mark.reach() + margin + 0.25D;
        for (int x = Mth.floor(center.x - reach); x <= Mth.floor(center.x + reach); x++) {
            for (int z = Mth.floor(center.z - reach); z <= Mth.floor(center.z + reach); z++) {
                if (!covers(mark, center, x + 0.5D, z + 0.5D, margin)) {
                    continue;
                }
                int y = GroundSurface.floorBlock(level, x, z, center.y, upsideDown);
                if (y == GroundSurface.NONE || !source.marksGround(mark, level, new BlockPos(x, y, z))) {
                    continue;
                }
                for (AABB box : GroundSurface.shape(level, new BlockPos(x, y, z)).toAabbs()) {
                    double face = upsideDown ? y + box.minY - LIFT : y + box.maxY + LIFT;
                    tops.add(new Top(x + box.minX, z + box.minZ, x + box.maxX, z + box.maxZ, face));
                }
            }
        }
        return tops;
    }

    private static boolean covers(GroundMark mark, Vec3 center, double x, double z, double margin) {
        if (mark.shape() == GroundMark.Shape.RING || mark.shape() == GroundMark.Shape.WEDGE || !mark.dangerous() && !mark.aims()) {
            return Mth.square(x - center.x) + Mth.square(z - center.z) < Mth.square(mark.reach() + margin);
        }
        return mark.covers(x, z, margin, mark.strike());
    }

    private static void quad(BufferBuilder buffer, Matrix4f matrix, Vec3 camera, Top top, int originX, int originZ) {
        corner(buffer, matrix, camera, top.x0, top.y, top.z0).setUv((float) (top.x0 - originX), (float) (top.z0 - originZ));
        corner(buffer, matrix, camera, top.x0, top.y, top.z1).setUv((float) (top.x0 - originX), (float) (top.z1 - originZ));
        corner(buffer, matrix, camera, top.x1, top.y, top.z1).setUv((float) (top.x1 - originX), (float) (top.z1 - originZ));
        corner(buffer, matrix, camera, top.x1, top.y, top.z0).setUv((float) (top.x1 - originX), (float) (top.z0 - originZ));
    }

    private static void plain(BufferBuilder buffer, Matrix4f matrix, Vec3 camera, Top top, GroundMark mark, int originX, int originZ,
                              float centerX, float centerZ, float first, float second, float fill, float angle) {
        int rows = Math.max(1, (int) Math.round((top.z1 - top.z0) * PLAIN_PIXELS));
        int columns = Math.max(1, (int) Math.round((top.x1 - top.x0) * PLAIN_PIXELS));
        double stepX = (top.x1 - top.x0) / columns;
        double stepZ = (top.z1 - top.z0) / rows;
        for (int row = 0; row < rows; row++) {
            double z0 = top.z0 + row * stepZ;
            int runStart = 0;
            int runColor = 0;
            for (int column = 0; column <= columns; column++) {
                int color = column == columns ? 0 : GroundMarkPaint.color(mark.shape(),
                        (float) (top.x0 + (column + 0.5D) * stepX - originX) - centerX,
                        (float) (z0 + stepZ * 0.5D - originZ) - centerZ,
                        first, second, fill, angle);
                if (color == runColor && column < columns) {
                    continue;
                }
                if (runColor != 0) {
                    double x0 = top.x0 + runStart * stepX;
                    double x1 = top.x0 + column * stepX;
                    corner(buffer, matrix, camera, x0, top.y, z0).setColor(runColor);
                    corner(buffer, matrix, camera, x0, top.y, z0 + stepZ).setColor(runColor);
                    corner(buffer, matrix, camera, x1, top.y, z0 + stepZ).setColor(runColor);
                    corner(buffer, matrix, camera, x1, top.y, z0).setColor(runColor);
                }
                runStart = column;
                runColor = color;
            }
        }
    }

    private static VertexConsumer corner(BufferBuilder buffer, Matrix4f matrix, Vec3 camera, double x, double y, double z) {
        return buffer.addVertex(matrix, (float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z));
    }

    private record Top(double x0, double z0, double x1, double z1, double y) {
    }

    private record Placed(GroundMark original, GroundMark mark, boolean upsideDown, GroundMarkSource source) {
    }

    private record TopsKey(GroundMark original, GroundMarkSource source, boolean upsideDown, int x, int y, int z, int angleStep) {
    }

    private record CachedTops(List<Top> tops, long built) {
    }
}
