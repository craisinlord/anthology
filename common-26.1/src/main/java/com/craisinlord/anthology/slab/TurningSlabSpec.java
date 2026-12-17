package com.craisinlord.anthology.slab;

import net.minecraft.core.BlockPos;

public record TurningSlabSpec(BlockPos minCorner, int width, int height, int depth, Axis axis, Hinge hinge, boolean carryRiders) {
    public static final int MAX_VOLUME = 8192;

    public TurningSlabSpec(BlockPos minCorner, int width, int height, int depth, Axis axis, boolean carryRiders) {
        this(minCorner, width, height, depth, axis, Hinge.CENTER, carryRiders);
    }

    public TurningSlabSpec {
        minCorner = minCorner.immutable();
        if (hinge == null) {
            hinge = Hinge.CENTER;
        }
        if (width < 1 || height < 1 || depth < 1) {
            throw new IllegalArgumentException("Slab dimensions must be positive");
        }
        if ((long) width * height * depth > MAX_VOLUME) {
            throw new IllegalArgumentException("Slabs cannot hold more than " + MAX_VOLUME + " blocks");
        }
    }

    public enum Axis {
        X,
        Z
    }

    public enum Hinge {
        CENTER,
        EDGE_MIN,
        EDGE_MAX
    }
}
