package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.gravity.GravityHooks;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(FishingHook.class)
public abstract class FishingHookGravityMixin {
    @ModifyConstant(method = "tick", constant = @Constant(doubleValue = -0.03D))
    private double anthology$applyGravityUpward(double gravity) {
        return GravityHooks.shouldInvertProjectileGravity((Projectile) (Object) this) ? -gravity : gravity;
    }
}
