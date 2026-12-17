package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.boss.MotionPath.Ease;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class TurningSlabs {
    private static final List<Consumer<TurningSlabEntity>> STARTED = new CopyOnWriteArrayList<>();
    private static final List<Consumer<TurningSlabEntity>> HELD = new CopyOnWriteArrayList<>();
    private static final List<Consumer<TurningSlabEntity>> SETTLED = new CopyOnWriteArrayList<>();
    private static final List<Consumer<TurningSlabEntity>> RIDERS_RELEASED = new CopyOnWriteArrayList<>();
    private static final List<Predicate<Entity>> PUSH_EXCLUSIONS = new CopyOnWriteArrayList<>();
    private static ToDoubleFunction<LivingEntity> gravity = entity -> 0.08D;

    private TurningSlabs() {
    }

    public static TurningSlabEntity turn(ServerLevel level, TurningSlabSpec spec, float targetAngle, int durationTicks) {
        return turn(level, spec, targetAngle, durationTicks, Ease.LINEAR, 0);
    }

    public static TurningSlabEntity turn(ServerLevel level, TurningSlabSpec spec, float targetAngle, int durationTicks, int startDelayTicks) {
        return turn(level, spec, targetAngle, durationTicks, Ease.LINEAR, startDelayTicks);
    }

    public static TurningSlabEntity turn(ServerLevel level, TurningSlabSpec spec, float targetAngle, int durationTicks, Ease easing) {
        return turn(level, spec, targetAngle, durationTicks, easing, 0);
    }

    public static TurningSlabEntity turn(ServerLevel level, TurningSlabSpec spec, float targetAngle, int durationTicks, Ease easing,
            int startDelayTicks) {
        if (targetAngle == 0.0F || targetAngle % 180.0F != 0.0F) {
            throw new IllegalArgumentException("A turn must end on a half or full turn, use hold for other angles");
        }
        return TurningSlabEntity.create(level, spec, targetAngle, durationTicks, easing, startDelayTicks);
    }

    public static TurningSlabEntity hold(ServerLevel level, TurningSlabSpec spec, float targetAngle, int durationTicks) {
        return hold(level, spec, targetAngle, durationTicks, Ease.LINEAR);
    }

    public static TurningSlabEntity hold(ServerLevel level, TurningSlabSpec spec, float targetAngle, int durationTicks, Ease easing) {
        if (targetAngle % 180.0F == 0.0F) {
            throw new IllegalArgumentException("A held slab cannot stop on a half or full turn, use turn instead");
        }
        return TurningSlabEntity.create(level, spec, targetAngle, durationTicks, easing, 0);
    }

    public static List<TurningSlabEntity> active(ServerLevel level) {
        return TurningSlabEntity.activeSlabs(level);
    }

    public static void addPushExclusion(Predicate<Entity> exclusion) {
        PUSH_EXCLUSIONS.add(exclusion);
    }

    public static void setGravity(ToDoubleFunction<LivingEntity> source) {
        gravity = source;
    }

    public static void onStarted(Consumer<TurningSlabEntity> listener) {
        STARTED.add(listener);
    }

    public static void onHeld(Consumer<TurningSlabEntity> listener) {
        HELD.add(listener);
    }

    public static void onSettled(Consumer<TurningSlabEntity> listener) {
        SETTLED.add(listener);
    }

    public static void onRidersReleased(Consumer<TurningSlabEntity> listener) {
        RIDERS_RELEASED.add(listener);
    }

    static double gravityOf(LivingEntity entity) {
        return gravity.applyAsDouble(entity);
    }

    static boolean isExcluded(Entity entity) {
        for (Predicate<Entity> exclusion : PUSH_EXCLUSIONS) {
            if (exclusion.test(entity)) {
                return true;
            }
        }
        return false;
    }

    static void fireStarted(TurningSlabEntity slab) {
        STARTED.forEach(listener -> listener.accept(slab));
    }

    static void fireHeld(TurningSlabEntity slab) {
        HELD.forEach(listener -> listener.accept(slab));
    }

    static void fireSettled(TurningSlabEntity slab) {
        SETTLED.forEach(listener -> listener.accept(slab));
    }

    static void fireRidersReleased(TurningSlabEntity slab) {
        RIDERS_RELEASED.forEach(listener -> listener.accept(slab));
    }
}
