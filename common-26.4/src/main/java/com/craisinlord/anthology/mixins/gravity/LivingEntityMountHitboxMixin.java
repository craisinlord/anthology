package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.MountSeat;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMountHitboxMixin {
    @ModifyReturnValue(method = "getHitbox", at = @At("RETURN"))
    private AABB anthology$trimFromAbove(AABB hitbox) {
        LivingEntity self = (LivingEntity) (Object) this;
        Entity vehicle = self.getVehicle();
        if (vehicle == null || !MountSeat.isTurned(vehicle) || !GravityApi.isGravityInverted(self)) {
            return hitbox;
        }
        AABB box = self.getBoundingBox();
        return box.setMaxY(Math.max(box.minY, Math.min(vehicle.getPassengerRidingPosition(self).y, box.maxY)));
    }
}
