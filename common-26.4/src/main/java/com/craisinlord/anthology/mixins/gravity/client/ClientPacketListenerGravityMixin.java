package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityRotationUtil;
import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerGravityMixin {
    @WrapOperation(method = "handleSetEntityPassengersPacket",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Hud;setOverlayMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void anthology$hideTurningSlabDismountHint(Hud hud, Component message, boolean animate, Operation<Void> original,
                                                       @Local(ordinal = 0) Entity vehicle) {
        if (!(vehicle instanceof TurningSlabEntity)) {
            original.call(hud, message, animate);
        }
    }

    @WrapOperation(method = "handleSetEntityPassengersPacket",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/GameNarrator;saySystemNow(Lnet/minecraft/network/chat/Component;)V"))
    private void anthology$muteTurningSlabDismountHint(GameNarrator narrator, Component message, Operation<Void> original,
                                                       @Local(ordinal = 0) Entity vehicle) {
        if (!(vehicle instanceof TurningSlabEntity)) {
            original.call(narrator, message);
        }
    }

    @ModifyExpressionValue(method = "handleAddEntityMotion",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/game/ClientboundAddEntityMotionPacket;impulse()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 anthology$fixExplosionKnockback(Vec3 impulse, @Local Entity entity) {
        GravityDirection gravity = GravityApi.getGravityDirection(entity);
        if (!gravity.isInverted()) {
            return impulse;
        }
        return GravityRotationUtil.vecWorldToPlayer(impulse, gravity);
    }
}
