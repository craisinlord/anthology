package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.gravity.MountSeat;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Entity.class, LivingEntity.class})
public abstract class MountSeatMixin {
    @ModifyReturnValue(method = "getPassengerRidingPosition", at = @At("RETURN"))
    private Vec3 anthology$turnSeat(Vec3 seat) {
        Entity self = (Entity) (Object) this;
        return MountSeat.isTurned(self) ? self.position().add(MountSeat.toWorld(self, seat.subtract(self.position()))) : seat;
    }
}
