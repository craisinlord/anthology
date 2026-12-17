package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityRotationUtil;
import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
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

    @ModifyExpressionValue(method = "handleExplosion",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/network/protocol/game/ClientboundExplodePacket;playerKnockback()Ljava/util/Optional;"))
    private Optional<Vec3> anthology$fixExplosionKnockback(Optional<Vec3> knockback) {
        if (Minecraft.getInstance().player == null) {
            return knockback;
        }
        GravityDirection gravity = GravityApi.getGravityDirection(Minecraft.getInstance().player);
        if (!gravity.isInverted()) {
            return knockback;
        }
        return knockback.map(value -> GravityRotationUtil.vecWorldToPlayer(value, gravity));
    }
}
