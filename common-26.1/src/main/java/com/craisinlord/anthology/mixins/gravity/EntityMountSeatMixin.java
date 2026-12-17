package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.gravity.MountSeat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class EntityMountSeatMixin {
    @WrapOperation(method = "positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getVehicleAttachmentPoint(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 anthology$turnAttachment(Entity passenger, Entity vehicle, Operation<Vec3> original) {
        Vec3 attachment = original.call(passenger, vehicle);
        return MountSeat.isTurned(vehicle) ? MountSeat.toWorld(passenger, attachment) : attachment;
    }
}
