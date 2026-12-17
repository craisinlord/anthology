package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntityRenderer.class, HumanoidMobRenderer.class})
public abstract class TurningSlabRiderPoseMixin {
    @WrapOperation(
            method = {
                    "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
                    "extractHumanoidRenderState"
            },
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isPassenger()Z")
    )
    private static boolean anthology$standOnTurningSlab(LivingEntity entity, Operation<Boolean> original) {
        return original.call(entity) && !(entity.getVehicle() instanceof TurningSlabEntity);
    }
}
