package com.craisinlord.anthology.boss;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class RingBreaker {
    private static final int BLOCKS_PER_TICK = 600;
    private static final int COLUMNS_PER_TICK = 512;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int EDGE_FLAGS = Block.UPDATE_ALL;
    private static final int EDGE_COST = 4;
    private static final int LOWEST_EDGE = 6;
    private static final int RETRY_INTERVAL = 10;
    private static final int MAX_RETRIES = 12;
    private static final int RETRIES_PER_TICK = 64;

    private final Shape shape;
    private final BlockPos center;
    private final double radius;
    private final int height;
    private int ring;
    private int column;
    private List<int[]> ringColumns = List.of();
    private int ringColumnsFor = -1;
    private final List<int[]> deferred = new ArrayList<>();
    private int ticks;

    private RingBreaker(Shape shape, BlockPos center, double radius, int height) {
        this.shape = shape;
        this.center = center;
        this.radius = radius;
        this.height = height;
    }

    public static RingBreaker court(BlockPos center, double radius, int height) {
        return new RingBreaker(Shape.DOME, center, radius, height);
    }

    public static RingBreaker crater(BlockPos center, double radius) {
        return new RingBreaker(Shape.BOWL, center, radius, Math.max(2, Mth.floor(radius * 0.4D)));
    }

    public boolean done() {
        return this.swept() && this.deferred.isEmpty();
    }

    private boolean swept() {
        return this.ring > Mth.ceil(this.radius);
    }

    public void tick(ServerLevel level) {
        int budget = BLOCKS_PER_TICK;
        int columnsLeft = COLUMNS_PER_TICK;
        if (this.ticks++ % RETRY_INTERVAL == 0) {
            budget -= this.retryDeferred(level, budget);
        }
        while (budget > 0 && columnsLeft-- > 0 && !this.swept()) {
            List<int[]> columns = this.currentRing();
            if (this.column >= columns.size()) {
                this.ring++;
                this.column = 0;
                continue;
            }
            int[] offset = columns.get(this.column++);
            int cost = this.clearColumn(level, offset[0], offset[1]);
            if (cost < 0) {
                this.deferred.add(new int[]{offset[0], offset[1], 0});
                cost = 1;
            }
            budget -= cost;
        }
    }

    private int retryDeferred(ServerLevel level, int budget) {
        int spent = 0;
        int tries = RETRIES_PER_TICK;
        Iterator<int[]> iterator = this.deferred.iterator();
        while (iterator.hasNext() && spent < budget && tries-- > 0) {
            int[] entry = iterator.next();
            int cost = this.clearColumn(level, entry[0], entry[1]);
            if (cost >= 0) {
                iterator.remove();
                spent += cost;
            } else {
                spent++;
                if (++entry[2] >= MAX_RETRIES) {
                    iterator.remove();
                }
            }
        }
        return spent;
    }

    public void finish(ServerLevel level) {
        while (!this.done()) {
            this.tick(level);
        }
    }

    private int[] span(int dx, int dz) {
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance > this.radius) {
            return null;
        }
        double edge = Math.sqrt(Math.max(0.0D, 1.0D - distance * distance / (this.radius * this.radius)));
        if (this.shape == Shape.DOME) {
            int bottom = this.center.getY();
            return new int[]{bottom, bottom + Math.max(LOWEST_EDGE, Mth.ceil(this.height * edge))};
        }
        return new int[]{this.center.getY() - Mth.ceil(this.height * edge), this.center.getY() + 2};
    }

    private int clearColumn(ServerLevel level, int dx, int dz) {
        int[] span = this.span(dx, dz);
        if (span == null) {
            return 1;
        }
        int bottom = span[0];
        int top = span[1];
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(this.center.getX() + dx, top, this.center.getZ() + dz);
        if (!level.isLoaded(at)) {
            return -1;
        }
        int[][] sides = {this.span(dx + 1, dz), this.span(dx - 1, dz), this.span(dx, dz + 1), this.span(dx, dz - 1)};
        int lowest = bottom;
        for (int y = top; y >= bottom; y--) {
            at.setY(y);
            if (this.protectedBlock(level, at)) {
                lowest = y + 1;
                break;
            }
        }
        int cleared = 0;
        for (int y = lowest; y <= top; y++) {
            at.setY(y);
            BlockState state = level.getBlockState(at);
            if (!state.isAir() || !state.getFluidState().isEmpty()) {
                boolean edge = y == lowest || y == top || outside(sides, y);
                level.setBlock(at, Blocks.AIR.defaultBlockState(), edge ? EDGE_FLAGS : FLAGS);
                cleared += edge ? EDGE_COST : 1;
            }
        }
        return Math.max(1, cleared);
    }

    private static boolean outside(int[][] sides, int y) {
        for (int[] side : sides) {
            if (side == null || y < side[0] || y > side[1]) {
                return true;
            }
        }
        return false;
    }

    private boolean protectedBlock(ServerLevel level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        return state.hasBlockEntity() || state.getDestroySpeed(level, at) < 0.0F;
    }

    private List<int[]> currentRing() {
        if (this.ringColumnsFor != this.ring) {
            this.ringColumns = columns(this.ring);
            this.ringColumnsFor = this.ring;
        }
        return this.ringColumns;
    }

    private static List<int[]> columns(int ring) {
        List<int[]> columns = new ArrayList<>();
        for (int dx = -ring; dx <= ring; dx++) {
            for (int dz = -ring; dz <= ring; dz++) {
                if (Mth.floor(Math.sqrt(dx * dx + dz * dz)) == ring) {
                    columns.add(new int[]{dx, dz});
                }
            }
        }
        return columns;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Shape", this.shape.name());
        tag.putLong("Center", this.center.asLong());
        tag.putDouble("Radius", this.radius);
        tag.putInt("Height", this.height);
        tag.putInt("Ring", this.ring);
        tag.putInt("Column", this.column);
        if (!this.deferred.isEmpty()) {
            int[] flat = new int[this.deferred.size() * 3];
            for (int i = 0; i < this.deferred.size(); i++) {
                System.arraycopy(this.deferred.get(i), 0, flat, i * 3, 3);
            }
            tag.putIntArray("Deferred", flat);
        }
        return tag;
    }

    public static RingBreaker load(CompoundTag tag) {
        Shape shape = "BOWL".equals(tag.getStringOr("Shape", "")) ? Shape.BOWL : Shape.DOME;
        RingBreaker breaker = new RingBreaker(shape, BlockPos.of(tag.getLongOr("Center", 0L)), tag.getDoubleOr("Radius", 0.0D), tag.getIntOr("Height", 0));
        breaker.ring = tag.getIntOr("Ring", 0);
        breaker.column = tag.getIntOr("Column", 0);
        int[] flat = tag.getIntArray("Deferred").orElse(new int[0]);
        for (int i = 0; i + 2 < flat.length; i += 3) {
            breaker.deferred.add(new int[]{flat[i], flat[i + 1], flat[i + 2]});
        }
        return breaker;
    }

    private enum Shape {
        DOME,
        BOWL
    }
}
