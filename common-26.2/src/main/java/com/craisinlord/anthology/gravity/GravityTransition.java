package com.craisinlord.anthology.gravity;

import net.minecraft.world.phys.Vec3;

public record GravityTransition(int durationTicks, Vec3 worldAxis) {
    public static final GravityTransition INSTANT = new GravityTransition(0, null);

    public GravityTransition(int durationTicks) {
        this(durationTicks, null);
    }

    public GravityTransition {
        durationTicks = Math.max(0, durationTicks);
        if (worldAxis != null && worldAxis.lengthSqr() < 1.0E-8D) {
            worldAxis = null;
        } else if (worldAxis != null) {
            worldAxis = worldAxis.normalize();
        }
    }
}
