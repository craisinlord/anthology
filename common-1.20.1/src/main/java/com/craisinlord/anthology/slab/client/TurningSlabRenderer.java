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
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class TurningSlabRenderer extends EntityRenderer<TurningSlabEntity> {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final float SETTLED_SCALE = 1.002F;

    private final Map<TurningSlabEntity, CachedMesh> meshes = new WeakHashMap<>();

    public TurningSlabRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(TurningSlabEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            MultiBufferSource bufferSource, int packedLight) {
        if (entity.phase() == TurningSlabEntity.Phase.WAITING || entity.cells().isEmpty()) {
            return;
        }
        SlabMesh mesh = this.mesh(entity);
        double angle = entity.renderAngle(partialTick);
        int light = light(entity, angle);
        Vec3 corner = Vec3.atLowerCornerOf(entity.spec().minCorner()).subtract(entity.position());
        poseStack.pushPose();
        Axis axis = entity.axis() == TurningSlabSpec.Axis.X ? Axis.XP : Axis.ZP;
        Quaternionf rotation = axis.rotationDegrees((float) angle);
        poseStack.mulPose(rotation);
        if (entity.isSettled()) {
            poseStack.scale(SETTLED_SCALE, SETTLED_SCALE, SETTLED_SCALE);
        }
        poseStack.translate(corner.x, corner.y, corner.z);
        Vector3f[] normals = new Vector3f[DIRECTIONS.length];
        float[] shades = new float[DIRECTIONS.length];
        for (Direction direction : DIRECTIONS) {
            Vector3f normal = direction.step().rotate(rotation);
            normals[direction.ordinal()] = normal;
            shades[direction.ordinal()] = shade(entity, normal);
        }
        Matrix4f pose = poseStack.last().pose();
        Vector3f position = new Vector3f();
        for (SlabMesh.Layer layer : mesh.layers()) {
            VertexConsumer buffer = bufferSource.getBuffer(layer.renderType());
            for (SlabMesh.Quad quad : layer.quads()) {
                Vector3f normal = normals[quad.direction().ordinal()];
                int color = scale(quad.color(), quad.shaded() ? shades[quad.direction().ordinal()] : 1.0F);
                float[] vertices = quad.vertices();
                for (int i = 0; i < vertices.length; i += SlabMesh.VERTEX_SIZE) {
                    pose.transformPosition(vertices[i], vertices[i + 1], vertices[i + 2], position);
                    buffer.vertex(position.x, position.y, position.z)
                            .color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24)
                            .uv(vertices[i + 3], vertices[i + 4])
                            .overlayCoords(OverlayTexture.NO_OVERLAY)
                            .uv2(light)
                            .normal(normal.x, normal.y, normal.z)
                            .endVertex();
                }
            }
        }
        poseStack.popPose();
    }

    private SlabMesh mesh(TurningSlabEntity entity) {
        SlabCells cells = entity.cells();
        CachedMesh cached = this.meshes.get(entity);
        if (cached == null || cached.cells() != cells) {
            cached = new CachedMesh(cells, SlabMesh.build(cells, entity.level(), entity.spec().minCorner()));
            this.meshes.put(entity, cached);
        }
        return cached.mesh();
    }

    private static int light(TurningSlabEntity entity, double angle) {
        AABB box = SlabGeometry.turnedBox(entity.spec(), angle);
        Vec3 center = box.getCenter();
        int light = LevelRenderer.getLightColor(entity.level(), BlockPos.containing(center));
        int block = LightTexture.block(light);
        int sky = LightTexture.sky(light);
        for (Direction direction : DIRECTIONS) {
            Vec3 outside = center.add(direction.getStepX() * (box.getXsize() / 2.0D + 0.5D),
                    direction.getStepY() * (box.getYsize() / 2.0D + 0.5D), direction.getStepZ() * (box.getZsize() / 2.0D + 0.5D));
            light = LevelRenderer.getLightColor(entity.level(), BlockPos.containing(outside));
            block = Math.max(block, LightTexture.block(light));
            sky = Math.max(sky, LightTexture.sky(light));
        }
        return LightTexture.pack(block, sky);
    }

    private static float shade(TurningSlabEntity entity, Vector3f normal) {
        float vertical = entity.level().getShade(normal.y > 0.0F ? Direction.UP : Direction.DOWN, true);
        return normal.x * normal.x * entity.level().getShade(Direction.EAST, true)
                + normal.y * normal.y * vertical
                + normal.z * normal.z * entity.level().getShade(Direction.NORTH, true);
    }

    private static int scale(int color, float shade) {
        int red = (int) ((color >> 16 & 255) * shade);
        int green = (int) ((color >> 8 & 255) * shade);
        int blue = (int) ((color & 255) * shade);
        return color & 0xFF000000 | red << 16 | green << 8 | blue;
    }

    @Override
    public ResourceLocation getTextureLocation(TurningSlabEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    private record CachedMesh(SlabCells cells, SlabMesh mesh) {
    }
}
