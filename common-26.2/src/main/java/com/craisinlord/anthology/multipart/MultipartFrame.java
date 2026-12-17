package com.craisinlord.anthology.multipart;

import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public record MultipartFrame(
        Vec3 origin,
        double forwardX,
        double forwardZ,
        GravityDirection direction,
        GravityDirection previousDirection,
        boolean forced,
        int transitionDuration,
        int transitionRemaining
) {
    public static MultipartFrame of(Entity parent) {
        double yawRadians = Math.toRadians(parent.getYRot());
        return new MultipartFrame(
                parent.position(),
                -Math.sin(yawRadians),
                Math.cos(yawRadians),
                GravityApi.getGravityDirection(parent),
                GravityApi.getPrevGravityDirection(parent),
                GravityApi.isGravityForced(parent),
                GravityApi.getTransitionDuration(parent),
                GravityApi.getTransitionRemaining(parent)
        );
    }

    public Vec3 position(MultipartPartDefinition definition) {
        double x = this.forwardX * definition.forwardOffset() + this.forwardZ * definition.lateralOffset();
        double y = definition.yOffset();
        double z = this.forwardZ * definition.forwardOffset() - this.forwardX * definition.lateralOffset();
        return this.direction.isInverted() ? this.origin.add(-x, -y, z) : this.origin.add(x, y, z);
    }

    public void applyGravity(Entity part) {
        if (GravityApi.getGravityDirection(part) == this.direction
                && GravityApi.getPrevGravityDirection(part) == this.previousDirection
                && GravityApi.isGravityForced(part) == this.forced
                && GravityApi.getTransitionDuration(part) == this.transitionDuration
                && GravityApi.getTransitionRemaining(part) == this.transitionRemaining) {
            return;
        }
        GravityApi.applySyncedState(part, this.direction, this.previousDirection, this.forced,
                this.transitionDuration, this.transitionRemaining);
    }
}
