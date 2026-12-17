package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerSlabMixin {
    @WrapOperation(method = "startRiding",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V"))
    private void anthology$boardWithoutSnapping(ServerGamePacketListenerImpl connection, PositionMoveRotation movement, Set<Relative> relatives,
                                                Operation<Void> original, @Local(argsOnly = true) Entity vehicle) {
        if (vehicle instanceof TurningSlabEntity) {
            connection.teleport(new PositionMoveRotation(Vec3.ZERO, Vec3.ZERO, 0.0F, 0.0F), Relative.ALL);
        } else {
            original.call(connection, movement, relatives);
        }
    }
}
