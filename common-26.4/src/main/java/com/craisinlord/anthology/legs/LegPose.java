package com.craisinlord.anthology.legs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public record LegPose(List<Vec3> feet, float pitch, float roll, double lift) {
    public LegPose {
        feet = List.copyOf(feet);
    }

    public Vec3 foot(int index) {
        return this.feet.get(index);
    }

    public static LegPose rest(LegRig rig) {
        List<Vec3> feet = new ArrayList<>(rig.size());
        for (LegDefinition leg : rig.legs()) {
            feet.add(leg.rest());
        }
        return new LegPose(feet, 0.0F, 0.0F, 0.0D);
    }
}
