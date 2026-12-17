package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.entity.ClientAvatarState;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractClientPlayer.class)
public abstract class TurningSlabBobMixin {
    @Inject(method = "updateBob", at = @At("HEAD"), cancellable = true)
    private void anthology$bobOnTurningSlab(CallbackInfo ci) {
        AbstractClientPlayer player = (AbstractClientPlayer) (Object) this;
        if (player.getVehicle() instanceof TurningSlabEntity slab) {
            player.avatarState().addWalkDistance((float) slab.strideOf(player) * 0.6F);
            player.avatarState().updateBob(slab.bobOf(player));
            ci.cancel();
        }
    }

    @WrapOperation(method = "rideTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/ClientAvatarState;resetBob()V"))
    private void anthology$keepBobOnTurningSlab(ClientAvatarState state, Operation<Void> original) {
        if (!(((AbstractClientPlayer) (Object) this).getVehicle() instanceof TurningSlabEntity)) {
            original.call(state);
        }
    }
}
