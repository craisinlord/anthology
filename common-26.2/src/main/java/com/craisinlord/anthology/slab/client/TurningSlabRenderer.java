package com.craisinlord.anthology.slab.client;

import com.craisinlord.anthology.slab.SlabCells;
import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.craisinlord.anthology.slab.TurningSlabSpec;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

public final class TurningSlabRenderer extends EntityRenderer<TurningSlabEntity, TurningSlabRenderer.State> {
    public TurningSlabRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected boolean affectedByCulling(TurningSlabEntity entity) {
        return false;
    }

    @Override
    public void extractRenderState(TurningSlabEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.cells = entity.cells();
        state.spec = entity.spec();
        state.phase = entity.phase();
        state.angle = entity.renderAngle(partialTick);
        state.corner = Vec3.atLowerCornerOf(entity.spec().minCorner()).subtract(entity.position());
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.phase == TurningSlabEntity.Phase.WAITING || state.cells.isEmpty()) {
            return;
        }
        Axis axis = state.spec.axis() == TurningSlabSpec.Axis.X ? Axis.XP : Axis.ZP;
        poseStack.pushPose();
        poseStack.mulPose(axis.rotationDegrees((float) state.angle));
        poseStack.translate(state.corner.x, state.corner.y, state.corner.z);
        SlabMesh.submit(state.cells, poseStack, collector, state.lightCoords);
        poseStack.popPose();
    }

    public static class State extends EntityRenderState {
        public SlabCells cells = SlabCells.EMPTY;
        public TurningSlabSpec spec;
        public TurningSlabEntity.Phase phase = TurningSlabEntity.Phase.WAITING;
        public double angle;
        public Vec3 corner = Vec3.ZERO;
    }
}
