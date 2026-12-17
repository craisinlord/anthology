package com.craisinlord.anthology.legs.geckolib;

import com.craisinlord.anthology.legs.LegPose;
import com.craisinlord.anthology.legs.TwoBoneIk;
import com.geckolib.animation.state.BoneSnapshot;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.renderer.base.BoneSnapshots;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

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

    public void apply(BoneSnapshots snapshots, LegPose pose, float weight) {
        if (weight <= 0.0F) {
            return;
        }
        float amount = Math.min(weight, 1.0F);
        snapshots.get(this.root).ifPresent(rootBone -> {
            rootBone.setRotX(rootBone.getRotX() + pose.pitch() * amount);
            rootBone.setRotZ(rootBone.getRotZ() + pose.roll() * amount);
            rootBone.setTranslateY(rootBone.getTranslateY() + (float) pose.lift() * PIXELS_PER_BLOCK * amount);
        });
        int legs = Math.min(this.chains.size(), pose.feet().size());
        for (int i = 0; i < legs; i++) {
            Chain chain = this.chains.get(i);
            BoneSnapshot hip = snapshots.get(chain.hip()).orElse(null);
            BoneSnapshot knee = snapshots.get(chain.knee()).orElse(null);
            BoneSnapshot foot = snapshots.get(chain.foot()).orElse(null);
            if (hip != null && knee != null && foot != null) {
                this.bend(snapshots, hip, knee, foot, pose.foot(i), amount);
            }
        }
    }

    private void bend(BoneSnapshots snapshots, BoneSnapshot hip, BoneSnapshot knee, BoneSnapshot foot, Vec3 target, float weight) {
        GeoBone hipBone = hip.getBone();
        GeoBone kneeBone = knee.getBone();
        GeoBone footBone = foot.getBone();
        Vector3f goal = new Vector3f((float) target.x, (float) target.y, (float) -target.z).mul(PIXELS_PER_BLOCK)
                .add(-foot.getTranslateX(), foot.getTranslateY(), foot.getTranslateZ());
        foot.setTranslation(foot.getTranslateX() * (1.0F - weight), foot.getTranslateY() * (1.0F - weight), foot.getTranslateZ() * (1.0F - weight));

        Matrix4f toParent = modelSpace(snapshots, hipBone.parent()).invert();
        Vector3f localGoal = toParent.transformPosition(goal);
        Vector3f localPole = toParent.transformDirection(new Vector3f(this.pole)).normalize();
        Vector3f hipAt = new Vector3f(hipBone.pivotX() - hip.getTranslateX(), hipBone.pivotY() + hip.getTranslateY(), hipBone.pivotZ() + hip.getTranslateZ());
        Vector3f kneeAt = new Vector3f(kneeBone.pivotX(), kneeBone.pivotY(), kneeBone.pivotZ())
                .sub(hipBone.pivotX(), hipBone.pivotY(), hipBone.pivotZ()).add(hipAt);
        Vector3f footAt = new Vector3f(footBone.pivotX(), footBone.pivotY(), footBone.pivotZ())
                .sub(kneeBone.pivotX(), kneeBone.pivotY(), kneeBone.pivotZ()).add(kneeAt);

        TwoBoneIk.Solution solution = TwoBoneIk.solve(hipAt, kneeAt, footAt, localGoal, localPole);
        blendRotation(hip, solution.hip(), weight);
        blendRotation(knee, solution.knee(), weight);
    }

    private static Matrix4f modelSpace(BoneSnapshots snapshots, GeoBone bone) {
        if (bone == null) {
            return new Matrix4f();
        }
        BoneSnapshot snapshot = snapshots.get(bone.name()).orElse(null);
        float translateX = snapshot == null ? 0.0F : snapshot.getTranslateX();
        float translateY = snapshot == null ? 0.0F : snapshot.getTranslateY();
        float translateZ = snapshot == null ? 0.0F : snapshot.getTranslateZ();
        return modelSpace(snapshots, bone.parent())
                .translate(-translateX, translateY, translateZ)
                .translate(bone.pivotX(), bone.pivotY(), bone.pivotZ())
                .rotateZYX(rotZ(bone, snapshot), rotY(bone, snapshot), rotX(bone, snapshot))
                .scale(snapshot == null ? 1.0F : snapshot.getScaleX(), snapshot == null ? 1.0F : snapshot.getScaleY(),
                        snapshot == null ? 1.0F : snapshot.getScaleZ())
                .translate(-bone.pivotX(), -bone.pivotY(), -bone.pivotZ());
    }

    private static float rotX(GeoBone bone, BoneSnapshot snapshot) {
        return bone.baseRotX() + (snapshot == null ? 0.0F : snapshot.getRotX());
    }

    private static float rotY(GeoBone bone, BoneSnapshot snapshot) {
        return bone.baseRotY() + (snapshot == null ? 0.0F : snapshot.getRotY());
    }

    private static float rotZ(GeoBone bone, BoneSnapshot snapshot) {
        return bone.baseRotZ() + (snapshot == null ? 0.0F : snapshot.getRotZ());
    }

    private static void blendRotation(BoneSnapshot snapshot, Quaternionf solved, float weight) {
        GeoBone bone = snapshot.getBone();
        Quaternionf rotation = new Quaternionf().rotationZYX(rotZ(bone, snapshot), rotY(bone, snapshot), rotX(bone, snapshot));
        rotation.slerp(solved, weight);
        Matrix3f matrix = new Matrix3f().set(rotation);
        snapshot.setRotation(
                (float) Math.atan2(matrix.m12(), matrix.m22()) - bone.baseRotX(),
                (float) Math.asin(Math.clamp(-matrix.m02(), -1.0F, 1.0F)) - bone.baseRotY(),
                (float) Math.atan2(matrix.m01(), matrix.m00()) - bone.baseRotZ());
    }
}
