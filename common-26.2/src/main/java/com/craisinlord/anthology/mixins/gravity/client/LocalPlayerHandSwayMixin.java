package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.gravity.YawTurnListener;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerHandSwayMixin implements YawTurnListener {
    @Shadow
    public float yBob;
    @Shadow
    public float yBobO;

    @Override
    public void anthology$onYawTurned(float degrees) {
        this.yBob += degrees;
        this.yBobO += degrees;
    }
}
