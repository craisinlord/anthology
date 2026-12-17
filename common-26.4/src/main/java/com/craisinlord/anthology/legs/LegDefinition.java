package com.craisinlord.anthology.legs;

import net.minecraft.world.phys.Vec3;

public record LegDefinition(String name, Vec3 rest, double stride, int stepTicks, double stepHeight, int group) {
    public LegDefinition {
        stride = Math.max(0.05D, stride);
        stepTicks = Math.max(1, stepTicks);
        stepHeight = Math.max(0.0D, stepHeight);
    }
}
