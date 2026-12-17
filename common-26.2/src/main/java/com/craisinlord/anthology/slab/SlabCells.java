package com.craisinlord.anthology.slab;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

public final class SlabCells implements BlockGetter {
    public static final SlabCells EMPTY = new SlabCells(0, 0, 0, List.of(), new int[0]);

    private final int width;
    private final int height;
    private final int depth;
    private final List<BlockState> palette;
    private final int[] indices;

    private SlabCells(int width, int height, int depth, List<BlockState> palette, int[] indices) {
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.palette = palette;
        this.indices = indices;
    }

    static SlabCells capture(BlockGetter level, TurningSlabSpec spec) {
        List<BlockState> palette = new ArrayList<>();
        int[] indices = new int[spec.width() * spec.height() * spec.depth()];
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = 0; y < spec.height(); y++) {
            for (int z = 0; z < spec.depth(); z++) {
                for (int x = 0; x < spec.width(); x++) {
                    BlockState state = level.getBlockState(cursor.setWithOffset(spec.minCorner(), x, y, z));
                    if (state.isAir() || state.liquid()) {
                        continue;
                    }
                    if (state.is(TurningSlabBlocks.collisionState().getBlock())) {
                        throw new IllegalStateException("Plate is already turning or held");
                    }
                    if (state.hasBlockEntity()) {
                        throw new IllegalArgumentException("Turning slabs cannot contain block entities");
                    }
                    int index = palette.indexOf(state);
                    if (index < 0) {
                        index = palette.size();
                        palette.add(state);
                    }
                    indices[(y * spec.depth() + z) * spec.width() + x] = index + 1;
                }
            }
        }
        if (palette.isEmpty()) {
            throw new IllegalArgumentException("No blocks found in the selected plate");
        }
        return new SlabCells(spec.width(), spec.height(), spec.depth(), List.copyOf(palette), indices);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Width", this.width);
        tag.putInt("Height", this.height);
        tag.putInt("Depth", this.depth);
        ListTag states = new ListTag();
        this.palette.forEach(state -> states.add(NbtUtils.writeBlockState(state)));
        tag.put("Palette", states);
        tag.putIntArray("Cells", this.indices);
        return tag;
    }

    static SlabCells load(HolderGetter<Block> blocks, CompoundTag tag) {
        int width = tag.getInt("Width").orElse(0);
        int height = tag.getInt("Height").orElse(0);
        int depth = tag.getInt("Depth").orElse(0);
        int[] indices = tag.getIntArray("Cells").orElse(new int[0]);
        if (width < 1 || height < 1 || depth < 1 || indices.length != width * height * depth) {
            return EMPTY;
        }
        List<BlockState> palette = new ArrayList<>();
        for (Tag state : tag.getList("Palette").orElseGet(ListTag::new)) {
            palette.add(NbtUtils.readBlockState(blocks, (CompoundTag) state));
        }
        return new SlabCells(width, height, depth, List.copyOf(palette), indices);
    }

    public boolean isEmpty() {
        return this.palette.isEmpty();
    }

    public boolean isFilled(int x, int y, int z) {
        return !this.state(x, y, z).isAir();
    }

    public BlockState state(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= this.width || y >= this.height || z >= this.depth) {
            return Blocks.AIR.defaultBlockState();
        }
        int index = this.indices[(y * this.depth + z) * this.width + x];
        return index < 1 || index > this.palette.size() ? Blocks.AIR.defaultBlockState() : this.palette.get(index - 1);
    }

    public void forEach(CellVisitor visitor) {
        for (int y = 0; y < this.height; y++) {
            for (int z = 0; z < this.depth; z++) {
                for (int x = 0; x < this.width; x++) {
                    BlockState state = this.state(x, y, z);
                    if (!state.isAir()) {
                        visitor.visit(x, y, z, state);
                    }
                }
            }
        }
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        return null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        return this.state(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return Fluids.EMPTY.defaultFluidState();
    }

    @Override
    public int getHeight() {
        return Math.max(1, this.height);
    }

    public int getMinY() {
        return 0;
    }

    public int getMaxY() {
        return this.getHeight();
    }

    @FunctionalInterface
    public interface CellVisitor {
        void visit(int x, int y, int z, BlockState state);
    }
}
