package com.craisinlord.anthology.legs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class LegPlanter {
    private static final double TELEPORT_DISTANCE = 8.0D;
    private static final double OVERDUE_STRIDES = 2.0D;
    private static final double FOLLOW_STRIDES = 0.25D;
    private static final double LANDING_LEAD = 0.5D;
    private static final double COLLINEAR = 1.0E-6D;
    private static final double STILL_DISTANCE = 1.0E-4D;
    private static final float STILL_TURN = 0.01F;
    private static final int STILL_RECHECK_TICKS = 20;

    private final LegRig rig;
    private final Foot[] feet;
    private boolean placed;
    private boolean locked;
    private Vec3 lastPosition = Vec3.ZERO;
    private float lastYaw;
    private int stillTicks;
    private float pitch;
    private float pitchO;
    private float roll;
    private float rollO;
    private double lift;
    private double liftO;

    public LegPlanter(LegRig rig) {
        this.rig = rig;
        this.feet = new Foot[rig.size()];
        for (int i = 0; i < this.feet.length; i++) {
            this.feet[i] = new Foot();
        }
    }

    public LegRig rig() {
        return this.rig;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
    }

    public boolean isLocked() {
        return this.locked;
    }

    public void reset() {
        this.placed = false;
    }

    public boolean isStepping(int leg) {
        return this.feet[leg].stepping();
    }

    public void tick(Entity entity, float bodyYaw) {
        double scale = scaleOf(entity);
        Vec3 position = entity.position();
        if (!this.placed || position.distanceToSqr(this.lastPosition) > Mth.square(TELEPORT_DISTANCE * scale)) {
            this.place(entity, bodyYaw, scale);
        }
        Vec3 motion = new Vec3(position.x - this.lastPosition.x, 0.0D, position.z - this.lastPosition.z);
        boolean still = position.distanceToSqr(this.lastPosition) < STILL_DISTANCE && Math.abs(Mth.wrapDegrees(bodyYaw - this.lastYaw)) < STILL_TURN;
        this.lastPosition = position;
        this.lastYaw = bodyYaw;
        this.stillTicks = still ? this.stillTicks + 1 : 0;

        for (Foot foot : this.feet) {
            foot.positionO = foot.position;
        }
        boolean settled = this.stillTicks > 1 && this.stillTicks % STILL_RECHECK_TICKS != 0 && this.steppingGroup() < 0;
        if (!this.locked && !settled) {
            this.startSteps(entity, bodyYaw, scale, motion);
        }
        this.moveFeet(entity, bodyYaw, scale, motion);
        this.tilt(entity, scale);
    }

    public LegPose pose(Entity entity, float bodyYaw, float partialTick) {
        if (!this.placed) {
            return LegPose.rest(this.rig);
        }
        double scale = scaleOf(entity);
        Vec3 origin = entity.getPosition(partialTick);
        List<Vec3> local = new ArrayList<>(this.feet.length);
        for (Foot foot : this.feet) {
            local.add(toLocal(foot.positionO.lerp(foot.position, partialTick).subtract(origin), bodyYaw, scale));
        }
        return new LegPose(local, Mth.lerp(partialTick, this.pitchO, this.pitch), Mth.lerp(partialTick, this.rollO, this.roll),
                Mth.lerp(partialTick, this.liftO, this.lift));
    }

    private void place(Entity entity, float bodyYaw, double scale) {
        for (int i = 0; i < this.feet.length; i++) {
            Foot foot = this.feet[i];
            foot.position = this.home(entity, bodyYaw, scale, i, Vec3.ZERO);
            foot.positionO = foot.position;
            foot.stepTick = -1;
        }
        this.pitch = this.pitchO = 0.0F;
        this.roll = this.rollO = 0.0F;
        this.lift = this.liftO = 0.0D;
        this.lastPosition = entity.position();
        this.placed = true;
    }

    private void startSteps(Entity entity, float bodyYaw, double scale, Vec3 motion) {
        int busyGroup = this.steppingGroup();
        double[] strides = new double[this.feet.length];
        int leader = -1;
        for (int i = 0; i < this.feet.length; i++) {
            if (this.feet[i].stepping()) {
                continue;
            }
            Vec3 home = this.home(entity, bodyYaw, scale, i, Vec3.ZERO);
            strides[i] = horizontalDistance(this.feet[i].position, home) / (this.rig.leg(i).stride() * scale);
            boolean overdue = strides[i] > OVERDUE_STRIDES;
            if (overdue) {
                this.beginStep(entity, bodyYaw, scale, i, motion);
            } else if (strides[i] > 1.0D && (busyGroup < 0 || busyGroup == this.rig.leg(i).group())
                    && (leader < 0 || strides[i] > strides[leader])) {
                leader = i;
            }
        }
        if (leader < 0) {
            return;
        }
        int group = this.rig.leg(leader).group();
        for (int i = 0; i < this.feet.length; i++) {
            if (!this.feet[i].stepping() && this.rig.leg(i).group() == group && (i == leader || strides[i] > FOLLOW_STRIDES)) {
                this.beginStep(entity, bodyYaw, scale, i, motion);
            }
        }
    }

    private void beginStep(Entity entity, float bodyYaw, double scale, int index, Vec3 motion) {
        Foot foot = this.feet[index];
        foot.from = foot.position;
        foot.to = this.home(entity, bodyYaw, scale, index, this.lead(index, scale, motion));
        foot.stepTick = 0;
    }

    private void moveFeet(Entity entity, float bodyYaw, double scale, Vec3 motion) {
        for (int i = 0; i < this.feet.length; i++) {
            Foot foot = this.feet[i];
            if (!foot.stepping()) {
                continue;
            }
            LegDefinition leg = this.rig.leg(i);
            foot.to = this.home(entity, bodyYaw, scale, i, this.lead(i, scale, motion));
            foot.stepTick++;
            float progress = Math.min(1.0F, foot.stepTick / (float) leg.stepTicks());
            float eased = progress * progress * (3.0F - 2.0F * progress);
            double arc = Math.sin(progress * Math.PI) * leg.stepHeight() * scale;
            foot.position = foot.from.lerp(foot.to, eased).add(0.0D, arc, 0.0D);
            if (foot.stepTick >= leg.stepTicks()) {
                foot.position = foot.to;
                foot.stepTick = -1;
            }
        }
    }

    private Vec3 lead(int index, double scale, Vec3 motion) {
        LegDefinition leg = this.rig.leg(index);
        if (motion.lengthSqr() < 1.0E-6D) {
            return Vec3.ZERO;
        }
        return motion.scale(leg.stepTicks()).add(motion.normalize().scale(leg.stride() * scale * LANDING_LEAD));
    }

    private void tilt(Entity entity, double scale) {
        double n = 0.0D;
        double sx = 0.0D;
        double sz = 0.0D;
        double sxx = 0.0D;
        double szz = 0.0D;
        double sxz = 0.0D;
        double sh = 0.0D;
        double sxh = 0.0D;
        double szh = 0.0D;
        for (int i = 0; i < this.feet.length; i++) {
            Foot foot = this.feet[i];
            Vec3 rest = this.rig.leg(i).rest();
            Vec3 standing = foot.stepping() ? foot.to : foot.position;
            double height = (standing.y - entity.getY()) / scale - rest.y;
            n++;
            sx += rest.x;
            sz += rest.z;
            sxx += rest.x * rest.x;
            szz += rest.z * rest.z;
            sxz += rest.x * rest.z;
            sh += height;
            sxh += rest.x * height;
            szh += rest.z * height;
        }
        if (n == 0.0D) {
            return;
        }

        double level = sh / n;
        double sideSlope = 0.0D;
        double forwardSlope = 0.0D;
        double det = n * (sxx * szz - sxz * sxz) - sx * (sx * szz - sxz * sz) + sz * (sx * sxz - sxx * sz);
        if (Math.abs(det) > COLLINEAR) {
            level = (sh * (sxx * szz - sxz * sxz) - sx * (sxh * szz - sxz * szh) + sz * (sxh * sxz - sxx * szh)) / det;
            sideSlope = (n * (sxh * szz - sxz * szh) - sh * (sx * szz - sxz * sz) + sz * (sx * szh - sxh * sz)) / det;
            forwardSlope = (n * (sxx * szh - sxh * sxz) - sx * (sx * szh - sxh * sz) + sh * (sx * sxz - sxx * sz)) / det;
        }

        float maxPitch = (float) Math.toRadians(this.rig.maxPitch());
        float maxRoll = (float) Math.toRadians(this.rig.maxRoll());
        float smoothing = this.rig.tiltSmoothing();
        this.pitchO = this.pitch;
        this.rollO = this.roll;
        this.liftO = this.lift;
        this.pitch += (Math.clamp((float) Math.atan(forwardSlope), -maxPitch, maxPitch) - this.pitch) * smoothing;
        this.roll += (Math.clamp((float) Math.atan(sideSlope), -maxRoll, maxRoll) - this.roll) * smoothing;
        this.lift += (Math.clamp(level, -this.rig.probeDown(), this.rig.probeUp()) - this.lift) * smoothing;
    }

    private int steppingGroup() {
        for (int i = 0; i < this.feet.length; i++) {
            if (this.feet[i].stepping()) {
                return this.rig.leg(i).group();
            }
        }
        return -1;
    }

    private Vec3 home(Entity entity, float bodyYaw, double scale, int index, Vec3 lead) {
        LegDefinition leg = this.rig.leg(index);
        Vec3 spot = entity.position().add(toWorld(leg.rest(), bodyYaw, scale)).add(lead);
        double restY = entity.getY() + leg.rest().y * scale;
        Vec3 top = new Vec3(spot.x, restY + this.rig.probeUp() * scale, spot.z);
        Vec3 bottom = new Vec3(spot.x, restY - this.rig.probeDown() * scale, spot.z);
        BlockHitResult hit = entity.level().clip(new ClipContext(top, bottom, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.MISS ? new Vec3(spot.x, restY, spot.z) : hit.getLocation();
    }

    private static Vec3 toWorld(Vec3 local, float bodyYaw, double scale) {
        double yaw = Math.toRadians(bodyYaw);
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        return new Vec3((-local.x * cos - local.z * sin) * scale, local.y * scale, (-local.x * sin + local.z * cos) * scale);
    }

    private static Vec3 toLocal(Vec3 offset, float bodyYaw, double scale) {
        double yaw = Math.toRadians(bodyYaw);
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        return new Vec3((-offset.x * cos - offset.z * sin) / scale, offset.y / scale, (-offset.x * sin + offset.z * cos) / scale);
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        return Math.sqrt(Mth.square(a.x - b.x) + Mth.square(a.z - b.z));
    }

    private static double scaleOf(Entity entity) {
        return entity instanceof LivingEntity living ? Math.max(0.01D, living.getScale()) : 1.0D;
    }

    private static final class Foot {
        private Vec3 position = Vec3.ZERO;
        private Vec3 positionO = Vec3.ZERO;
        private Vec3 from = Vec3.ZERO;
        private Vec3 to = Vec3.ZERO;
        private int stepTick = -1;

        private boolean stepping() {
            return this.stepTick >= 0;
        }
    }
}
