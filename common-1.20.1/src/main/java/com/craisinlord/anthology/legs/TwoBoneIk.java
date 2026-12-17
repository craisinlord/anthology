package com.craisinlord.anthology.legs;

import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class TwoBoneIk {
    private static final float EPSILON = 1.0E-4F;

    public record Solution(Quaternionf hip, Quaternionf knee, Vector3f reached) {
    }

    private TwoBoneIk() {
    }

    public static Solution solve(Vector3fc hip, Vector3fc knee, Vector3fc foot, Vector3fc target, Vector3fc pole) {
        Vector3f upperBind = new Vector3f(knee).sub(hip);
        Vector3f lowerBind = new Vector3f(foot).sub(knee);
        float upper = upperBind.length();
        float lower = lowerBind.length();
        if (upper < EPSILON || lower < EPSILON) {
            return new Solution(new Quaternionf(), new Quaternionf(), new Vector3f(foot));
        }
        upperBind.div(upper);
        lowerBind.div(lower);

        Vector3f toTarget = new Vector3f(target).sub(hip);
        float distance = Mth.clamp(toTarget.length(), Math.abs(upper - lower) + EPSILON, upper + lower - EPSILON);
        Vector3f along = toTarget.lengthSquared() > EPSILON ? toTarget.normalize() : new Vector3f(upperBind);
        Vector3f bend = perpendicular(pole, along);

        float hipAngle = hipAngle(upper, lower, distance);
        Vector3f upperSolved = new Vector3f(along).mul((float) Math.cos(hipAngle))
                .add(new Vector3f(bend).mul((float) Math.sin(hipAngle)));
        Quaternionf hipRotation = turnFrame(upperBind, new Vector3f(upperBind).cross(perpendicular(pole, upperBind)).normalize(),
                upperSolved, new Vector3f(along).cross(bend).normalize());

        Vector3f footSolved = new Vector3f(along).mul(distance);
        Vector3f lowerSolved = footSolved.sub(new Vector3f(upperSolved).mul(upper), new Vector3f()).normalize();
        Quaternionf kneeRotation = new Quaternionf().rotationTo(lowerBind, hipRotation.transformInverse(lowerSolved));

        return new Solution(hipRotation, kneeRotation, footSolved.add(hip));
    }

    public static float hipAngle(float upper, float lower, float distance) {
        float cos = (upper * upper + distance * distance - lower * lower) / (2.0F * upper * distance);
        return (float) Math.acos(Mth.clamp(cos, -1.0F, 1.0F));
    }

    public static float kneeBend(float upper, float lower, float distance) {
        float cos = (upper * upper + lower * lower - distance * distance) / (2.0F * upper * lower);
        return (float) (Math.PI - Math.acos(Mth.clamp(cos, -1.0F, 1.0F)));
    }

    private static Vector3f perpendicular(Vector3fc direction, Vector3fc axis) {
        Vector3f result = new Vector3f(direction).sub(new Vector3f(axis).mul(direction.dot(axis)));
        if (result.lengthSquared() < EPSILON) {
            Vector3f other = Math.abs(axis.x()) < 0.9F ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(0.0F, 0.0F, 1.0F);
            result = other.cross(axis);
        }
        return result.normalize();
    }

    private static Quaternionf turnFrame(Vector3fc fromDirection, Vector3fc fromNormal, Vector3fc toDirection, Vector3fc toNormal) {
        Matrix3f from = new Matrix3f(fromDirection, new Vector3f(fromNormal).cross(fromDirection), fromNormal);
        Matrix3f to = new Matrix3f(toDirection, new Vector3f(toNormal).cross(toDirection), toNormal);
        return new Quaternionf().setFromNormalized(to.mul(from.transpose()));
    }
}
