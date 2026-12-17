package com.craisinlord.anthology.mixins.portal.client;

import com.craisinlord.anthology.portal.client.PortalSectionViews;
import com.craisinlord.anthology.portal.client.PortalSectionGraphMarker;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SectionOcclusionGraph.class)
public abstract class SectionOcclusionGraphPortalMixin implements PortalSectionGraphMarker {
    @Unique
    private volatile boolean anthology$portalGraph;

    @Override
    public void anthology$markPortalGraph() {
        this.anthology$portalGraph = true;
    }

    @Inject(method = "schedulePropagationFrom", at = @At("TAIL"))
    private void anthology$notifyPortalGraphs(SectionRenderDispatcher.RenderSection section, CallbackInfo ci) {
        PortalSectionViews.onPropagationScheduled((SectionOcclusionGraph) (Object) this, section);
    }

    @Inject(method = "getRelativeFrom", at = @At("RETURN"), cancellable = true)
    private void anthology$rejectWrappedPortalSections(long cameraSectionNode, SectionRenderDispatcher.RenderSection section,
                                                      Direction direction, CallbackInfoReturnable<SectionRenderDispatcher.RenderSection> cir) {
        if (!this.anthology$portalGraph) {
            return;
        }
        SectionRenderDispatcher.RenderSection relative = cir.getReturnValue();
        if (relative != null && relative.getSectionNode() != section.getNeighborSectionNode(direction)) {
            cir.setReturnValue(null);
        }
    }
}
