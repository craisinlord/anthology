package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerSlabWalkMixin {
    @Shadow
    public Input input;

    @Shadow
    private void sendIsSprintingIfNeeded() {
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void anthology$walkOnTurningSlab(CallbackInfo ci) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (player.getVehicle() instanceof TurningSlabEntity slab) {
            this.sendIsSprintingIfNeeded();
            slab.walk(player, this.input.jumping);
        }
    }

    @WrapOperation(method = "aiStep", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isPassenger()Z", ordinal = 0),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isPassenger()Z", ordinal = 1),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isPassenger()Z", ordinal = 2)
    })
    private boolean anthology$moveFreelyOnTurningSlab(LocalPlayer player, Operation<Boolean> original) {
        return original.call(player) && !(player.getVehicle() instanceof TurningSlabEntity);
    }

    @WrapOperation(method = {"canStartSprinting", "hasEnoughFoodToStartSprinting"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isPassenger()Z"))
    private boolean anthology$sprintOnTurningSlab(LocalPlayer player, Operation<Boolean> original) {
        return original.call(player) && !(player.getVehicle() instanceof TurningSlabEntity);
    }
}
