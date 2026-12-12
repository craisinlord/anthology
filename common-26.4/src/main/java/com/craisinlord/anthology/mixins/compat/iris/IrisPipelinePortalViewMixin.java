package com.craisinlord.anthology.mixins.compat.iris;

import com.craisinlord.anthology.portal.client.PortalViewRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.IrisRenderingPipeline", remap = false)
public abstract class IrisPipelinePortalViewMixin {
    @Inject(require = 0, method = "beginHand", at = @At("HEAD"), remap = false)
    private void anthology$renderPortalViewsBeforeTranslucent(CallbackInfo ci) {
        PortalViewRenderer.renderBeforeTranslucent();
    }
}
