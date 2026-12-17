package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.effect.AnthologyEffects;
import com.craisinlord.anthology.gravity.GravityAccess;
import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityTransition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

final class SlabInversion {
    private static final String EFFECTS_TAG = "ActiveEffects";
    private static final GravityTransition KEEP = new GravityTransition(1);

    private SlabInversion() {
    }

    static void land(Entity entity, boolean forced) {
        if (forced || !(entity instanceof LivingEntity living) || living.getType() == EntityType.VEX) {
            return;
        }
        if (!GravityApi.isGravityInverted(living)) {
            living.removeEffect(AnthologyEffects.inverted());
            return;
        }
        MobEffectInstance held = held();
        if (living.canBeAffected(held)) {
            living.addEffect(held);
        }
        if (living.hasEffect(AnthologyEffects.inverted())) {
            GravityAccess access = (GravityAccess) living;
            access.anthology$setGravityState(GravityDirection.UP, true, KEEP);
            access.anthology$setEffectGravityManaged(true, GravityDirection.DOWN);
        }
    }

    static void clearHeld(LivingEntity entity) {
        MobEffectInstance current = entity.getEffect(AnthologyEffects.inverted());
        if (current != null && current.isInfiniteDuration()) {
            entity.removeEffect(AnthologyEffects.inverted());
        }
    }

    static void saveLanded(CompoundTag tag, boolean inverted) {
        ListTag effects = tag.getList(EFFECTS_TAG, Tag.TAG_COMPOUND);
        effects.removeIf(effect -> isInverted(MobEffectInstance.load((CompoundTag) effect)));
        if (inverted) {
            effects.add(held().save(new CompoundTag()));
        }
        tag.put(EFFECTS_TAG, effects);
        tag.putBoolean("AnthologyGravityForced", inverted);
        tag.putBoolean("AnthologyGravityEffectManaged", inverted);
        tag.putString("AnthologyGravityBeforeEffect", GravityDirection.DOWN.getSerializedName());
    }

    private static boolean isInverted(@Nullable MobEffectInstance effect) {
        return effect != null && effect.getEffect() == AnthologyEffects.inverted();
    }

    private static MobEffectInstance held() {
        return new MobEffectInstance(AnthologyEffects.inverted(), MobEffectInstance.INFINITE_DURATION, 0, false, false, true);
    }
}
