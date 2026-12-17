package com.craisinlord.anthology.slab.client;

import com.craisinlord.anthology.slab.SlabCells;
import com.craisinlord.anthology.slab.SlabGeometry;
import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.craisinlord.anthology.slab.TurningSlabSpec;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class TurningSlabRenderer extends EntityRenderer<TurningSlabEntity, TurningSlabRenderer.State> {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final float SETTLED_SCALE = 1.002F;

    private final Map<TurningSlabEntity, CachedMesh> meshes = new WeakHashMap<>();

    public TurningSlabRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected boolean affectedByCulling(TurningSlabEntity entity) {
        return false;
    }

    @Override
    public void extractRenderState(TurningSlabEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.mesh = null;
        if (entity.phase() == TurningSlabEntity.Phase.WAITING || entity.cells().isEmpty() || !(entity.level() instanceof ClientLevel level)) {
            return;
        }
        double angle = entity.renderAngle(partialTick);
        Axis axis = entity.axis() == TurningSlabSpec.Axis.X ? Axis.XP : Axis.ZP;
        state.mesh = this.mesh(entity, level);
        state.rotation = axis.rotationDegrees((float) angle);
        state.corner = Vec3.atLowerCornerOf(entity.spec().minCorner()).subtract(entity.position());
        state.settled = entity.isSettled();
        state.light = light(entity, angle);
        for (Direction direction : DIRECTIONS) {
            Vector3f normal = direction.step().rotate(state.rotation);
            state.normals[direction.ordinal()] = normal;
            state.shades[direction.ordinal()] = shade(level.cardinalLighting(), normal);
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.mesh == null) {
            return;
        }
        poseStack.pushPose();
        poseStack.mulPose(new Matrix4f().rotation(state.rotation));
        if (state.settled) {
            poseStack.scale(SETTLED_SCALE, SETTLED_SCALE, SETTLED_SCALE);
        }
        poseStack.translate(state.corner.x, state.corner.y, state.corner.z);
        for (SlabMesh.Layer layer : state.mesh.layers()) {
            collector.submitCustomGeometry(poseStack, layer.renderType(), (pose, buffer) -> draw(state, layer, pose.pose(), buffer));
        }
        poseStack.popPose();
    }

    private static void draw(State state, SlabMesh.Layer layer, Matrix4fc pose, VertexConsumer buffer) {
        Vector3f position = new Vector3f();
        for (SlabMesh.Quad quad : layer.quads()) {
            int face = quad.direction().ordinal();
            Vector3f normal = state.normals[face];
            int color = scale(quad.color(), quad.shaded() ? state.shades[face] : 1.0F);
            int light = LightCoordsUtil.lightCoordsWithEmission(state.light, quad.emission());
            float[] vertices = quad.vertices();
            for (int i = 0; i < vertices.length; i += SlabMesh.VERTEX_SIZE) {
                pose.transformPosition(vertices[i], vertices[i + 1], vertices[i + 2], position);
                buffer.addVertex(position.x, position.y, position.z, color, vertices[i + 3], vertices[i + 4],
                        OverlayTexture.NO_OVERLAY, light, normal.x, normal.y, normal.z);
            }
        }
    }

    private SlabMesh mesh(TurningSlabEntity entity, ClientLevel level) {
        SlabCells cells = entity.cells();
        CachedMesh cached = this.meshes.get(entity);
        if (cached == null || cached.cells() != cells) {
            cached = new CachedMesh(cells, SlabMesh.build(cells, level, entity.spec().minCorner()));
            this.meshes.put(entity, cached);
        }
        return cached.mesh();
    }

    private static int light(TurningSlabEntity entity, double angle) {
        AABB box = SlabGeometry.turnedBox(entity.spec(), angle);
        Vec3 center = box.getCenter();
        int light = LightCoordsUtil.getLightCoords(entity.level(), BlockPos.containing(center));
        for (Direction direction : DIRECTIONS) {
            Vec3 outside = center.add(direction.getStepX() * (box.getXsize() / 2.0D + 0.5D),
                    direction.getStepY() * (box.getYsize() / 2.0D + 0.5D), direction.getStepZ() * (box.getZsize() / 2.0D + 0.5D));
            light = LightCoordsUtil.max(light, LightCoordsUtil.getLightCoords(entity.level(), BlockPos.containing(outside)));
        }
        return light;
    }

    private static float shade(CardinalLighting lighting, Vector3f normal) {
        return normal.x * normal.x * lighting.byFace(Direction.EAST)
                + normal.y * normal.y * lighting.byFace(normal.y > 0.0F ? Direction.UP : Direction.DOWN)
                + normal.z * normal.z * lighting.byFace(Direction.NORTH);
    }

    private static int scale(int color, float shade) {
        int red = (int) ((color >> 16 & 255) * shade);
        int green = (int) ((color >> 8 & 255) * shade);
        int blue = (int) ((color & 255) * shade);
        return color & 0xFF000000 | red << 16 | green << 8 | blue;
    }

    public static class State extends EntityRenderState {
        private final Vector3f[] normals = new Vector3f[DIRECTIONS.length];
        private final float[] shades = new float[DIRECTIONS.length];
        private SlabMesh mesh;
        private Quaternionf rotation = new Quaternionf();
        private Vec3 corner = Vec3.ZERO;
        private boolean settled;
        private int light;
    }

    private record CachedMesh(SlabCells cells, SlabMesh mesh) {
    }
}
