package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.IllagerRenderer;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(IllagerRenderer.class)
public abstract class TurningSlabIllagerPoseMixin {
    @ModifyExpressionValue(
            method = "extractRenderState(Lnet/minecraft/world/entity/monster/illager/AbstractIllager;Lnet/minecraft/client/renderer/entity/state/IllagerRenderState;F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/illager/AbstractIllager;isPassenger()Z")
    )
    private boolean anthology$standOnTurningSlab(boolean riding, @Local(argsOnly = true) AbstractIllager illager) {
        return riding && !(illager.getVehicle() instanceof TurningSlabEntity);
    }
}
