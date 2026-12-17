package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.MountSeat;
import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityDismountMixin {
    @WrapOperation(method = "dismountVehicle",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getDismountLocationForPassenger(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 anthology$dropBelowCeiling(Entity vehicle, LivingEntity passenger, Operation<Vec3> original) {
        Vec3 location = original.call(vehicle, passenger);
        if (!MountSeat.isTurned(vehicle) || GravityApi.isGravityInverted(passenger)) {
            return location;
        }
        AABB local = passenger.getBoundingBox().move(passenger.position().scale(-1.0D)).deflate(1.0E-4D);
        Vec3 below = location.add(0.0D, -passenger.getBbHeight(), 0.0D);
        return !passenger.level().noCollision(passenger, local.move(location)) && passenger.level().noCollision(passenger, local.move(below))
                ? below : location;
    }

    @WrapOperation(method = "dismountVehicle",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;dismountTo(DDD)V"))
    private void anthology$leaveWithoutSnapping(LivingEntity passenger, double x, double y, double z, Operation<Void> original,
                                                @Local(argsOnly = true) Entity vehicle) {
        if (vehicle instanceof TurningSlabEntity && passenger instanceof ServerPlayer) {
            passenger.setPos(x, y, z);
        } else {
            original.call(passenger, x, y, z);
        }
    }
}
