package com.craisinlord.anthology.gravity;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;

public final class MountSeat {
    private MountSeat() {
    }

    public static boolean isTurned(Entity vehicle) {
        return !(vehicle instanceof AbstractMinecart) && !(vehicle instanceof TurningSlabEntity)
                && (GravityApi.isGravityInverted(vehicle) || isOnTurningSlab(vehicle));
    }

    public static Vec3 toWorld(Entity entity, Vec3 offset) {
        if (isOnTurningSlab(entity)) {
            return ((TurningSlabEntity) entity.getRootVehicle()).turned(
                    GravityRotationUtil.vecPlayerToWorld(offset, GravityApi.getPrevGravityDirection(entity)));
        }
        return GravityRotationUtil.vecPlayerToWorld(offset, GravityApi.getGravityDirection(entity));
    }

    private static boolean isOnTurningSlab(Entity entity) {
        return GravityApi.getTransitionAxis(entity) != null && entity.getRootVehicle() instanceof TurningSlabEntity;
    }
}
