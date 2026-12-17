package com.craisinlord.anthology.time.client;

import com.craisinlord.anthology.time.TimeDilationApi;
import com.craisinlord.anthology.time.TimeDilationMath;
import com.zigythebird.playeranimcore.animation.AnimationData;
import com.zigythebird.playeranimcore.animation.layered.modifier.SpeedModifier;
import net.minecraft.world.entity.Entity;

public class TimeDilationSpeedModifier extends SpeedModifier {
    private final Entity entity;

    public TimeDilationSpeedModifier(Entity entity) {
        super(1.0F);
        this.entity = entity;
    }

    @Override
    public void tick(AnimationData animationData) {
        this.updateSpeed();
        super.tick(animationData);
    }

    @Override
    public void setupAnim(AnimationData animationData) {
        this.updateSpeed();
        super.setupAnim(animationData);
    }

    private void updateSpeed() {
        double rate = TimeDilationApi.getRate(this.entity);
        this.speed = (float) Math.max(TimeDilationMath.MIN_RATE, Math.min(TimeDilationMath.ABSOLUTE_MAX_RATE, rate));
    }
}
