package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class TurningSlabPassengerMixin {
    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void anthology$stayOnTurningSlab(CallbackInfoReturnable<Boolean> cir) {
        if (((Player) (Object) this).getVehicle() instanceof TurningSlabEntity slab && !slab.isSettled()) {
            cir.setReturnValue(false);
        }
    }
}
