package com.craisinlord.anthology.mixins.portal.client;

import com.craisinlord.anthology.portal.client.PortalViewRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererPortalShaderPassMixin {
    @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=destroyProgress"))
    private void anthology$renderPortalViewsBeforeTranslucent(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera,
                                                              GameRenderer gameRenderer, LightTexture lightTexture,
                                                              Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        PortalViewRenderer.renderBeforeTranslucent(camera, frustumMatrix, projectionMatrix, deltaTracker);
    }
}
