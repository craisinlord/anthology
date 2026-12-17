package com.craisinlord.anthology.mixins.gravity.client;

import com.craisinlord.anthology.gravity.GravityHooks;
import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityRotationUtil;
import com.craisinlord.anthology.gravity.client.GravityCameraSmoothing;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraGravityMixin {
    @Shadow
    private Entity entity;

    @Shadow
    private Quaternionf rotation;

    @Shadow
    private float eyeHeight;

    @Shadow
    private float eyeHeightOld;

    private float anthology$storedTickDelta;

    @Inject(method = "setup", at = @At("HEAD"))
    private void anthology$storeTickDelta(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
        this.anthology$storedTickDelta = partialTick;
    }

    @WrapOperation(
            method = "setup",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V")
    )
    private void anthology$moveGravityCameraAnchor(
            Camera camera,
            double x,
            double y,
            double z,
            Operation<Void> original,
            BlockGetter level,
            Entity entity,
            boolean detached,
            boolean mirrored,
            float partialTick
    ) {
        if (entity == null) {
            original.call(camera, x, y, z);
            return;
        }

        float flipProgress = GravityApi.getTransitionAxis(entity) == null
                ? GravityCameraSmoothing.flipProgress(entity, partialTick)
                : GravityApi.getGravityFlipProgress(entity, partialTick);
        double verticalShift = GravityApi.getTransitionAxis(entity) == null ? GravityCameraSmoothing.verticalShift() : 0.0D;
        if (!GravityApi.isGravityInverted(entity) && flipProgress <= 0.0F) {
            original.call(camera, x, y + verticalShift, z);
            return;
        }

        Vec3 interpolatedPos = entity.getPosition(partialTick);
        float normalEyeHeight = this.eyeHeightOld + (this.eyeHeight - this.eyeHeightOld) * partialTick;
        Vector3f eyeOffset = new Vector3f(0.0F, normalEyeHeight, 0.0F);
        eyeOffset.rotate(GravityApi.getTransitionAxis(entity) == null
                ? GravityRotationUtil.getWorldRotationQuaternion(flipProgress)
                : GravityRotationUtil.getWorldTransitionQuaternion(entity, partialTick));
        original.call(
                camera,
                interpolatedPos.x + eyeOffset.x(),
                interpolatedPos.y + eyeOffset.y() + verticalShift,
                interpolatedPos.z + eyeOffset.z()
        );
    }

    @Inject(
            method = {"setRotation(FF)V", "setRotation(FFF)V"},
            at = @At(value = "INVOKE", target = "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;", shift = At.Shift.AFTER)
    )
    private void anthology$applyGravityRotation(CallbackInfo ci) {
        if (this.entity == null) {
            return;
        }
        boolean hasTransitionAxis = GravityApi.getTransitionAxis(this.entity) != null;
        if (hasTransitionAxis) {
            GravityCameraSmoothing.reset();
        }
        float flipProgress = hasTransitionAxis
                ? GravityApi.getGravityFlipProgress(this.entity, this.anthology$storedTickDelta)
                : GravityCameraSmoothing.flipProgress(this.entity, this.anthology$storedTickDelta);
        if (hasTransitionAxis || GravityApi.isGravityInverted(this.entity) || flipProgress > 0.0F) {
            this.rotation.premul(hasTransitionAxis
                    ? GravityRotationUtil.getCameraRotationQuaternion(this.entity, this.anthology$storedTickDelta)
                    : GravityRotationUtil.getCameraRotationQuaternion(flipProgress));
        }
        this.rotation.premul(new Quaternionf().fromAxisAngleDeg(0.0F, 0.0F, -1.0F, GravityHooks.cameraRollDegrees(this.anthology$storedTickDelta)));
    }
}
