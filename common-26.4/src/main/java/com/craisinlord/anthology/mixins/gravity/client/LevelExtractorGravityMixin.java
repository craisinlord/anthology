package com.craisinlord.anthology.mixins.gravity.client;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
public abstract class LevelExtractorGravityMixin {
    @Shadow
    private double prevCamRotX;

    @Unique
    private Quaternionf anthology$culledRotation;

    @Inject(method = "extract", at = @At("HEAD"))
    private void anthology$refreshTurnedFrustum(DeltaTracker deltaTracker, Camera camera, float partialTick, CallbackInfo ci) {
        if (camera.getCapturedFrustum() != null) {
            return;
        }
        Quaternionf rotation = camera.rotation();
        if (this.anthology$culledRotation == null || Math.abs(this.anthology$culledRotation.dot(rotation)) < 0.99996F) {
            this.anthology$culledRotation = new Quaternionf(rotation);
            this.prevCamRotX = Double.NaN;
        }
    }
}
