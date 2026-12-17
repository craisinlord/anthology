package com.craisinlord.anthology.slab.client;

import com.craisinlord.anthology.slab.SlabCells;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

final class SlabMesh {
    static final int VERTEX_SIZE = 5;

    private final List<Layer> layers;

    private SlabMesh(List<Layer> layers) {
        this.layers = layers;
    }

    static SlabMesh build(SlabCells cells, ClientLevel level, BlockPos origin) {
        Map<ChunkSectionLayer, List<Quad>> quads = new EnumMap<>(ChunkSectionLayer.class);
        BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        boolean cutoutLeaves = Minecraft.getInstance().options.cutoutLeaves().get();
        RandomSource random = RandomSource.create();
        List<BlockStateModelPart> parts = new ArrayList<>();
        cells.forEach((x, y, z, state) -> {
            if (state.getRenderShape() != RenderShape.MODEL) {
                return;
            }
            BlockPos local = new BlockPos(x, y, z);
            BlockPos world = origin.offset(x, y, z);
            boolean opaque = ModelBlockRenderer.forceOpaque(cutoutLeaves, state);
            random.setSeed(state.getSeed(world));
            models.get(state).collectParts(random, parts);
            for (Direction direction : Direction.values()) {
                if (Block.shouldRenderFace(state, cells.getBlockState(local.relative(direction)), direction)) {
                    parts.forEach(part -> add(quads, part.getQuads(direction), state, level, local, world, opaque));
                }
            }
            parts.forEach(part -> add(quads, part.getQuads(null), state, level, local, world, opaque));
            parts.clear();
        });
        List<Layer> layers = new ArrayList<>();
        quads.forEach((layer, list) -> layers.add(new Layer(renderType(layer), List.copyOf(list))));
        return new SlabMesh(List.copyOf(layers));
    }

    private static void add(Map<ChunkSectionLayer, List<Quad>> target, List<BakedQuad> quads, BlockState state, ClientLevel level,
            BlockPos local, BlockPos world, boolean opaque) {
        for (BakedQuad quad : quads) {
            BakedQuad.MaterialInfo info = quad.materialInfo();
            float[] vertices = new float[BakedQuad.VERTEX_COUNT * VERTEX_SIZE];
            for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
                Vector3fc position = quad.position(i);
                long uv = quad.packedUV(i);
                int to = i * VERTEX_SIZE;
                vertices[to] = position.x() + local.getX();
                vertices[to + 1] = position.y() + local.getY();
                vertices[to + 2] = position.z() + local.getZ();
                vertices[to + 3] = UVPair.unpackU(uv);
                vertices[to + 4] = UVPair.unpackV(uv);
            }
            ChunkSectionLayer layer = opaque ? ChunkSectionLayer.SOLID : info.layer();
            int emission = Math.max(info.lightEmission(), state.getLightEmission());
            target.computeIfAbsent(layer, key -> new ArrayList<>()).add(new Quad(vertices, tint(info.tintIndex(), state, level, world),
                    quad.direction(), info.shadeDirectionOverride() == null, emission));
        }
    }

    private static int tint(int index, BlockState state, ClientLevel level, BlockPos world) {
        BlockTintSource source = index < 0 ? null : Minecraft.getInstance().getBlockColors().getTintSource(state, index);
        return source == null ? 0xFFFFFFFF : 0xFF000000 | source.colorInWorld(state, level, world);
    }

    private static RenderType renderType(ChunkSectionLayer layer) {
        return switch (layer) {
            case SOLID -> RenderTypes.solidMovingBlock();
            case CUTOUT -> RenderTypes.cutoutMovingBlock();
            case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
        };
    }

    List<Layer> layers() {
        return this.layers;
    }

    record Layer(RenderType renderType, List<Quad> quads) {
    }

    record Quad(float[] vertices, int color, Direction direction, boolean shaded, int emission) {
    }
}
