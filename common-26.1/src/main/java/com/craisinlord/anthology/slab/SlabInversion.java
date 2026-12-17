package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.effect.AnthologyEffects;
import com.craisinlord.anthology.gravity.GravityAccess;
import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityTransition;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueOutput;

final class SlabInversion {
    private static final GravityTransition KEEP = new GravityTransition(1);

    private SlabInversion() {
    }

    static void land(Entity entity, boolean forced) {
        if (forced || !(entity instanceof LivingEntity living) || EntityType.getKey(living.getType()).getPath().equals("vex")) {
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

    static void saveLanded(ValueOutput output, Player player, boolean inverted) {
        output.discard("active_effects");
        ValueOutput.TypedOutputList<MobEffectInstance> effects = output.list("active_effects", MobEffectInstance.CODEC);
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (!effect.is(AnthologyEffects.inverted())) {
                effects.add(effect);
            }
        }
        if (inverted) {
            effects.add(held());
        }
        output.putBoolean("AnthologyGravityForced", inverted);
        output.putBoolean("AnthologyGravityEffectManaged", inverted);
        output.putString("AnthologyGravityBeforeEffect", GravityDirection.DOWN.getSerializedName());
    }

    private static MobEffectInstance held() {
        return new MobEffectInstance(AnthologyEffects.inverted(), MobEffectInstance.INFINITE_DURATION, 0, false, false, true);
    }
}
