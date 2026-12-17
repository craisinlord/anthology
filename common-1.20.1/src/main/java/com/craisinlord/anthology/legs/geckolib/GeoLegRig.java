package com.craisinlord.anthology.legs.geckolib;

import com.craisinlord.anthology.legs.LegPose;
import com.craisinlord.anthology.legs.TwoBoneIk;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.animation.AnimationProcessor;
import software.bernie.geckolib.model.GeoModel;

public final class GeoLegRig {
    private static final float PIXELS_PER_BLOCK = 16.0F;
    private static final Vector3fc UP = new Vector3f(0.0F, 1.0F, 0.0F);

    public record Chain(String hip, String knee, String foot) {
    }

    private final String root;
    private final List<Chain> chains;
    private final Vector3fc pole;

    public GeoLegRig(String root, List<Chain> chains) {
        this(root, chains, UP);
    }

    public GeoLegRig(String root, List<Chain> chains, Vector3fc pole) {
        this.root = root;
        this.chains = List.copyOf(chains);
        this.pole = new Vector3f(pole).normalize();
    }

    public void apply(GeoModel<?> model, LegPose pose, float weight) {
        if (weight <= 0.0F) {
            return;
        }
        float amount = Math.min(weight, 1.0F);
        AnimationProcessor<?> processor = model.getAnimationProcessor();
        GeoBone rootBone = (GeoBone) processor.getBone(this.root);
        if (rootBone != null) {
            rootBone.setRotX(rootBone.getRotX() + pose.pitch() * amount);
            rootBone.setRotZ(rootBone.getRotZ() + pose.roll() * amount);
            rootBone.setPosY(rootBone.getPosY() + (float) pose.lift() * PIXELS_PER_BLOCK * amount);
            rootBone.resetStateChanges();
        }
        int legs = Math.min(this.chains.size(), pose.feet().size());
        for (int i = 0; i < legs; i++) {
            Chain chain = this.chains.get(i);
            GeoBone hip = (GeoBone) processor.getBone(chain.hip());
            GeoBone knee = (GeoBone) processor.getBone(chain.knee());
            GeoBone foot = (GeoBone) processor.getBone(chain.foot());
            if (hip != null && knee != null && foot != null) {
                this.bend(hip, knee, foot, pose.foot(i), amount);
            }
        }
    }

    private void bend(GeoBone hip, GeoBone knee, GeoBone foot, Vec3 target, float weight) {
        Vector3f goal = new Vector3f((float) target.x, (float) target.y, (float) -target.z).mul(PIXELS_PER_BLOCK)
                .add(-foot.getPosX(), foot.getPosY(), foot.getPosZ());
        foot.updatePosition(foot.getPosX() * (1.0F - weight), foot.getPosY() * (1.0F - weight), foot.getPosZ() * (1.0F - weight));

        Matrix4f toParent = modelSpace(hip.getParent()).invert();
        Vector3f localGoal = toParent.transformPosition(goal);
        Vector3f localPole = toParent.transformDirection(new Vector3f(this.pole)).normalize();
        Vector3f hipAt = new Vector3f(hip.getPivotX() - hip.getPosX(), hip.getPivotY() + hip.getPosY(), hip.getPivotZ() + hip.getPosZ());
        Vector3f kneeAt = new Vector3f(knee.getPivotX(), knee.getPivotY(), knee.getPivotZ())
                .sub(hip.getPivotX(), hip.getPivotY(), hip.getPivotZ()).add(hipAt);
        Vector3f footAt = new Vector3f(foot.getPivotX(), foot.getPivotY(), foot.getPivotZ())
                .sub(knee.getPivotX(), knee.getPivotY(), knee.getPivotZ()).add(kneeAt);

        TwoBoneIk.Solution solution = TwoBoneIk.solve(hipAt, kneeAt, footAt, localGoal, localPole);
        blendRotation(hip, solution.hip(), weight);
        blendRotation(knee, solution.knee(), weight);
        hip.resetStateChanges();
        knee.resetStateChanges();
        foot.resetStateChanges();
    }

    private static Matrix4f modelSpace(GeoBone bone) {
        if (bone == null) {
            return new Matrix4f();
        }
        return modelSpace(bone.getParent())
                .translate(-bone.getPosX(), bone.getPosY(), bone.getPosZ())
                .translate(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ())
                .rotateZYX(bone.getRotZ(), bone.getRotY(), bone.getRotX())
                .scale(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ())
                .translate(-bone.getPivotX(), -bone.getPivotY(), -bone.getPivotZ());
    }

    private static void blendRotation(GeoBone bone, Quaternionf solved, float weight) {
        Quaternionf rotation = new Quaternionf().rotationZYX(bone.getRotZ(), bone.getRotY(), bone.getRotX());
        rotation.slerp(solved, weight);
        Matrix3f matrix = new Matrix3f().set(rotation);
        bone.updateRotation(
                (float) Math.atan2(matrix.m12(), matrix.m22()),
                (float) Math.asin(Mth.clamp(-matrix.m02(), -1.0F, 1.0F)),
                (float) Math.atan2(matrix.m01(), matrix.m00()));
    }
}
