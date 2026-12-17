package com.craisinlord.anthology.mixins.gravity.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererGravityMixin {
    @Shadow
    private double prevCamRotX;

    @Unique
    private Quaternionf anthology$culledRotation;

    @Inject(method = "setupRender", at = @At("HEAD"))
    private void anthology$refreshTurnedFrustum(Camera camera, Frustum frustum, boolean hasCapturedFrustum, boolean isSpectator, CallbackInfo ci) {
        if (hasCapturedFrustum) {
            return;
        }
        Quaternionf rotation = camera.rotation();
        if (this.anthology$culledRotation == null || Math.abs(this.anthology$culledRotation.dot(rotation)) < 0.99996F) {
            this.anthology$culledRotation = new Quaternionf(rotation);
            this.prevCamRotX = Double.MIN_VALUE;
        }
    }
}
