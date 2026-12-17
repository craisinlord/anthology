package com.craisinlord.anthology.slab.client;

import com.craisinlord.anthology.slab.SlabCells;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

final class SlabMesh {
    static final int VERTEX_SIZE = 5;
    private static final int VERTICES = 4;

    private final List<Layer> layers;

    private SlabMesh(List<Layer> layers) {
        this.layers = layers;
    }

    static SlabMesh build(SlabCells cells, Level level, BlockPos origin) {
        Map<RenderType, List<Quad>> quads = new LinkedHashMap<>();
        RandomSource random = RandomSource.create();
        cells.forEach((x, y, z, state) -> {
            if (state.getRenderShape() != RenderShape.MODEL) {
                return;
            }
            BlockPos local = new BlockPos(x, y, z);
            BlockPos world = origin.offset(x, y, z);
            BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
            List<Quad> target = quads.computeIfAbsent(ItemBlockRenderTypes.getMovingBlockRenderType(state), type -> new ArrayList<>());
            long seed = state.getSeed(world);
            for (Direction direction : Direction.values()) {
                if (Block.shouldRenderFace(state, cells, local, direction, local.relative(direction))) {
                    random.setSeed(seed);
                    add(target, model.getQuads(state, direction, random), state, level, local, world);
                }
            }
            random.setSeed(seed);
            add(target, model.getQuads(state, null, random), state, level, local, world);
        });
        List<Layer> layers = new ArrayList<>();
        quads.forEach((type, list) -> layers.add(new Layer(type, List.copyOf(list))));
        return new SlabMesh(List.copyOf(layers));
    }

    private static void add(List<Quad> target, List<BakedQuad> quads, BlockState state, Level level, BlockPos local, BlockPos world) {
        for (BakedQuad quad : quads) {
            int color = 0xFFFFFFFF;
            if (quad.isTinted()) {
                color = 0xFF000000 | Minecraft.getInstance().getBlockColors().getColor(state, level, world, quad.getTintIndex());
            }
            int[] data = quad.getVertices();
            int stride = data.length / VERTICES;
            float[] vertices = new float[VERTICES * VERTEX_SIZE];
            for (int i = 0; i < VERTICES; i++) {
                int from = i * stride;
                int to = i * VERTEX_SIZE;
                vertices[to] = Float.intBitsToFloat(data[from]) + local.getX();
                vertices[to + 1] = Float.intBitsToFloat(data[from + 1]) + local.getY();
                vertices[to + 2] = Float.intBitsToFloat(data[from + 2]) + local.getZ();
                vertices[to + 3] = Float.intBitsToFloat(data[from + 4]);
                vertices[to + 4] = Float.intBitsToFloat(data[from + 5]);
            }
            target.add(new Quad(vertices, color, quad.getDirection(), quad.isShade()));
        }
    }

    List<Layer> layers() {
        return this.layers;
    }

    record Layer(RenderType renderType, List<Quad> quads) {
    }

    record Quad(float[] vertices, int color, Direction direction, boolean shaded) {
    }
}
