package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerSlabMixin {
    @WrapOperation(method = "startRiding",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V"))
    private void anthology$boardWithoutSnapping(ServerGamePacketListenerImpl connection, double x, double y, double z, float yaw, float pitch,
                                                Operation<Void> original, @Local(argsOnly = true) Entity vehicle) {
        if (vehicle instanceof TurningSlabEntity) {
            connection.teleport(x, y, z, yaw, pitch, RelativeMovement.ALL);
        } else {
            original.call(connection, x, y, z, yaw, pitch);
        }
    }
}
