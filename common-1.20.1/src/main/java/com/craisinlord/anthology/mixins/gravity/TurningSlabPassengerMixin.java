package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class TurningSlabPassengerMixin {
    @Shadow
    public float bob;

    @Inject(method = "rideTick", at = @At("TAIL"))
    private void anthology$bobOnTurningSlab(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (player.level().isClientSide && player.getVehicle() instanceof TurningSlabEntity slab) {
            this.bob = slab.bobOf(player);
        }
    }

    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void anthology$stayOnTurningSlab(CallbackInfoReturnable<Boolean> cir) {
        if (((Player) (Object) this).getVehicle() instanceof TurningSlabEntity) {
            cir.setReturnValue(false);
        }
    }
}
