package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityRotationUtil;
import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerGravityMixin {
    @WrapOperation(method = "handleSetEntityPassengersPacket",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;setOverlayMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private void anthology$hideTurningSlabDismountHint(Gui gui, Component message, boolean animate, Operation<Void> original,
                                                       @Local(ordinal = 0) Entity vehicle) {
        if (!(vehicle instanceof TurningSlabEntity)) {
            original.call(gui, message, animate);
        }
    }

    @WrapOperation(method = "handleSetEntityPassengersPacket",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/GameNarrator;sayNow(Lnet/minecraft/network/chat/Component;)V"))
    private void anthology$muteTurningSlabDismountHint(GameNarrator narrator, Component message, Operation<Void> original,
                                                       @Local(ordinal = 0) Entity vehicle) {
        if (!(vehicle instanceof TurningSlabEntity)) {
            original.call(narrator, message);
        }
    }

    @WrapOperation(method = "handleExplosion",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;",
                    ordinal = 0))
    private Vec3 anthology$fixExplosionKnockback(Vec3 current,
                                                  double x, double y, double z,
                                                  Operation<Vec3> original) {
        if (Minecraft.getInstance().player == null) {
            return original.call(current, x, y, z);
        }
        GravityDirection gravity =
                GravityApi.getGravityDirection(Minecraft.getInstance().player);
        if (!gravity.isInverted()) {
            return original.call(current, x, y, z);
        }
        Vec3 local = GravityRotationUtil.vecWorldToPlayer(new Vec3(x, y, z), gravity);
        return original.call(current, local.x, local.y, local.z);
    }
}
