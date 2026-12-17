package com.craisinlord.anthology.mixins.gravity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.animal.Chicken;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Chicken.class)
public abstract class ChickenSeatMixin {
    @WrapOperation(method = "positionRider", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/animal/Chicken;getY(D)D"))
    private double anthology$seatBeforeTurning(Chicken chicken, double scale, Operation<Double> original) {
        return chicken.getY() + chicken.getBbHeight() * scale;
    }
}
