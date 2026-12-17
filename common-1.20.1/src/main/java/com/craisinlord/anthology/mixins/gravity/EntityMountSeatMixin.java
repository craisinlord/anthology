package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.gravity.MountSeat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityMountSeatMixin {
    @ModifyArg(method = "positionRider(Lnet/minecraft/world/entity/Entity;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;positionRider(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity$MoveFunction;)V"))
    private Entity.MoveFunction anthology$turnSeat(Entity.MoveFunction move) {
        Entity vehicle = (Entity) (Object) this;
        if (!MountSeat.isTurned(vehicle)) {
            return move;
        }
        return (passenger, x, y, z) -> {
            Vec3 seat = vehicle.position().add(MountSeat.toWorld(passenger, new Vec3(x, y, z).subtract(vehicle.position())));
            move.accept(passenger, seat.x, seat.y, seat.z);
        };
    }

    @Inject(method = "teleportPassengers", at = @At("TAIL"))
    private void anthology$turnTeleportedSeats(CallbackInfo ci) {
        ((Entity) (Object) this).getSelfAndPassengers().filter(MountSeat::isTurned)
                .forEach(vehicle -> vehicle.getPassengers().forEach(vehicle::positionRider));
    }
}
