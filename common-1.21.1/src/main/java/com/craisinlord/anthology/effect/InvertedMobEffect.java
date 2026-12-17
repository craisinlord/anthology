package com.craisinlord.anthology.effect;

import com.craisinlord.anthology.gravity.MountedGravityHelper;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public final class InvertedMobEffect extends MobEffect {
    public InvertedMobEffect() {
        super(MobEffectCategory.NEUTRAL, 0x8B0000);
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        MountedGravityHelper.syncConnectedStack(entity);
        return true;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }
}
