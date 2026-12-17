package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.gravity.GravityHooks;
import com.craisinlord.anthology.gravity.GravityAccess;
import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityTransition;
import com.craisinlord.anthology.slab.TurningSlabEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityGravityMixin implements GravityAccess {
    @Unique
    private static final String TAG_PREFIX = "Anthology";
    @Unique
    private static final String LEGACY_TAG_PREFIX = "Antarchy";
    @Unique
    private static final String GRAVITY_DIRECTION_TAG = "GravityDirection";
    @Unique
    private static final String PREV_GRAVITY_DIRECTION_TAG = "PrevGravityDirection";
    @Unique
    private static final String GRAVITY_FORCED_TAG = "GravityForced";
    @Unique
    private static final String GRAVITY_TRANSITION_DURATION_TAG = "GravityTransitionDuration";
    @Unique
    private static final String GRAVITY_TRANSITION_REMAINING_TAG = "GravityTransitionRemaining";

    @Unique
    private GravityDirection anthology$gravityDirection = GravityDirection.DOWN;
    @Unique
    private GravityDirection anthology$prevGravityDirection = GravityDirection.DOWN;
    @Unique
    private boolean anthology$gravityForced;
    @Unique
    private boolean anthology$effectGravityManaged;
    @Unique
    private GravityDirection anthology$gravityBeforeEffect = GravityDirection.DOWN;
    @Unique
    private int anthology$gravityTransitionDuration;
    @Unique
    private int anthology$gravityTransitionRemaining;
    @Unique
    private Vec3 anthology$gravityTransitionAxis;

    @Shadow
    protected abstract AABB makeBoundingBox();

    @Shadow
    public abstract void setBoundingBox(AABB boundingBox);

    @Inject(method = "saveWithoutId", at = @At("TAIL"))
    private void anthology$saveGravityState(ValueOutput tag, CallbackInfo ci) {
        tag.putString(TAG_PREFIX + GRAVITY_DIRECTION_TAG, this.anthology$gravityDirection.getSerializedName());
        tag.putString(TAG_PREFIX + PREV_GRAVITY_DIRECTION_TAG, this.anthology$prevGravityDirection.getSerializedName());
        tag.putBoolean(TAG_PREFIX + GRAVITY_FORCED_TAG, this.anthology$gravityForced);
        tag.putBoolean(TAG_PREFIX + "GravityEffectManaged", this.anthology$effectGravityManaged);
        tag.putString(TAG_PREFIX + "GravityBeforeEffect", this.anthology$gravityBeforeEffect.getSerializedName());
        tag.putInt(TAG_PREFIX + GRAVITY_TRANSITION_DURATION_TAG, this.anthology$gravityTransitionDuration);
        tag.putInt(TAG_PREFIX + GRAVITY_TRANSITION_REMAINING_TAG, this.anthology$gravityTransitionRemaining);
        tag.putBoolean(TAG_PREFIX + "GravityTransitionHasAxis", this.anthology$gravityTransitionAxis != null);
        if (this.anthology$gravityTransitionAxis != null) {
            tag.putDouble(TAG_PREFIX + "GravityTransitionAxisX", this.anthology$gravityTransitionAxis.x);
            tag.putDouble(TAG_PREFIX + "GravityTransitionAxisY", this.anthology$gravityTransitionAxis.y);
            tag.putDouble(TAG_PREFIX + "GravityTransitionAxisZ", this.anthology$gravityTransitionAxis.z);
        }
        if (this.anthology$entity() instanceof Player player && player.getVehicle() instanceof TurningSlabEntity slab) {
            slab.saveRider(player, tag);
            tag.putString(TAG_PREFIX + PREV_GRAVITY_DIRECTION_TAG, this.anthology$gravityDirection.getSerializedName());
            tag.putInt(TAG_PREFIX + GRAVITY_TRANSITION_DURATION_TAG, 0);
            tag.putInt(TAG_PREFIX + GRAVITY_TRANSITION_REMAINING_TAG, 0);
            tag.putBoolean(TAG_PREFIX + "GravityTransitionHasAxis", false);
        }
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void anthology$readGravityState(ValueInput tag, CallbackInfo ci) {
        this.anthology$gravityDirection = GravityDirection.parse(tag.getStringOr(anthology$tagKey(tag, GRAVITY_DIRECTION_TAG), ""))
                .orElse(GravityDirection.DOWN);
        this.anthology$prevGravityDirection = GravityDirection.parse(tag.getStringOr(anthology$tagKey(tag, PREV_GRAVITY_DIRECTION_TAG), ""))
                .orElse(this.anthology$gravityDirection);
        this.anthology$gravityForced = tag.getBooleanOr(anthology$tagKey(tag, GRAVITY_FORCED_TAG), false);
        this.anthology$gravityTransitionDuration = Math.max(0, tag.getIntOr(anthology$tagKey(tag, GRAVITY_TRANSITION_DURATION_TAG), 0));
        this.anthology$gravityTransitionRemaining = Math.max(0, tag.getIntOr(anthology$tagKey(tag, GRAVITY_TRANSITION_REMAINING_TAG), 0));
        this.anthology$gravityTransitionAxis = tag.getBooleanOr(TAG_PREFIX + "GravityTransitionHasAxis", false)
                ? new Vec3(tag.getDoubleOr(TAG_PREFIX + "GravityTransitionAxisX", 0.0D), tag.getDoubleOr(TAG_PREFIX + "GravityTransitionAxisY", 0.0D), tag.getDoubleOr(TAG_PREFIX + "GravityTransitionAxisZ", 0.0D)).normalize()
                : null;
        this.anthology$effectGravityManaged = tag.getBooleanOr(TAG_PREFIX + "GravityEffectManaged", false);
        this.anthology$gravityBeforeEffect = GravityDirection.parse(tag.getStringOr(TAG_PREFIX + "GravityBeforeEffect", ""))
                .orElse(GravityDirection.DOWN);
        GravityHooks.onGravityLoaded(this.anthology$entity());
    }

    @Unique
    private static String anthology$tagKey(ValueInput tag, String name) {
        String prefix = tag.getString(TAG_PREFIX + GRAVITY_DIRECTION_TAG).isPresent() ? TAG_PREFIX : LEGACY_TAG_PREFIX;
        return prefix + name;
    }

    @Inject(method = "baseTick", at = @At("TAIL"))
    private void anthology$tickGravityTransition(CallbackInfo ci) {
        if (this.anthology$gravityTransitionRemaining > 0) {
            this.anthology$gravityTransitionRemaining--;
        }
        if (this.anthology$gravityTransitionAxis != null && this.anthology$gravityTransitionRemaining <= 0
                && !(this.anthology$entity().getRootVehicle() instanceof TurningSlabEntity)) {
            GravityApi.finishTransition(this.anthology$entity());
        }
    }

    @Inject(method = "updateFluidInteraction", at = @At("TAIL"))
    private void anthology$resetFallDistanceInAntiwater(CallbackInfoReturnable<Boolean> cir) {
        Entity entity = this.anthology$entity();
        GravityDirection direction = this.anthology$gravityDirection;
        if (!direction.isInverted()) {
            return;
        }

        if (!anthology$isTouchingAntiwater(entity)) {
            return;
        }

        entity.resetFallDistance();
    }

    @Override
    public GravityDirection anthology$getGravityDirection() {
        return this.anthology$gravityDirection;
    }

    @Override
    public GravityDirection anthology$getPrevGravityDirection() {
        return this.anthology$prevGravityDirection;
    }

    @Override
    public boolean anthology$isGravityForced() {
        return this.anthology$gravityForced;
    }

    @Override
    public boolean anthology$isEffectGravityManaged() {
        return this.anthology$effectGravityManaged;
    }

    @Override
    public GravityDirection anthology$getGravityBeforeEffect() {
        return this.anthology$gravityBeforeEffect;
    }

    @Override
    public void anthology$setEffectGravityManaged(boolean managed, GravityDirection previousDirection) {
        this.anthology$effectGravityManaged = managed;
        this.anthology$gravityBeforeEffect = previousDirection;
    }
    @Override
    public int anthology$getGravityTransitionDuration() {
        return this.anthology$gravityTransitionDuration;
    }

    @Override
    public int anthology$getGravityTransitionRemaining() {
        return this.anthology$gravityTransitionRemaining;
    }

    @Override
    public Vec3 anthology$getGravityTransitionAxis() {
        return this.anthology$gravityTransitionAxis;
    }

    @Override
    public void anthology$setGravityState(GravityDirection direction, boolean forced, GravityTransition transition) {
        GravityDirection previousDirection = this.anthology$gravityDirection;
        boolean changed = this.anthology$gravityDirection != direction || this.anthology$gravityForced != forced;
        if (this.anthology$gravityDirection != direction) {
            this.anthology$adjustPositionForGravityChange(this.anthology$gravityDirection, direction);
            this.anthology$prevGravityDirection = this.anthology$gravityDirection;
            this.anthology$gravityDirection = direction;
            this.anthology$gravityTransitionDuration = transition.durationTicks();
            this.anthology$gravityTransitionRemaining = transition.durationTicks();
            this.anthology$gravityTransitionAxis = transition.worldAxis();
            this.anthology$refreshGravityBounds();
        } else if (transition.durationTicks() == 0) {
            this.anthology$gravityTransitionAxis = transition.worldAxis();
        }

        this.anthology$gravityForced = forced;
        if (changed && this.anthology$entity() instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        if (changed && !this.anthology$entity().level().isClientSide()) {
            GravityApi.notifyGravityStateChanged(this.anthology$entity());
        }
    }

    @Override
    public void anthology$setAirborneGravityState(GravityDirection direction, boolean forced, GravityTransition transition) {
        Entity entity = this.anthology$entity();
        Vec3 worldVelocity = GravityApi.getWorldVelocity(entity);
        this.anthology$setGravityState(direction, forced, transition);
        GravityApi.setWorldVelocity(entity, worldVelocity);
        entity.setOnGround(false);
        entity.resetFallDistance();
    }

    @Override
    public void anthology$applySyncedGravityState(
            GravityDirection direction,
            GravityDirection previousDirection,
            boolean forced,
            int transitionDuration,
            int transitionRemaining,
            Vec3 transitionAxis
    ) {
        GravityDirection oldDirection = this.anthology$gravityDirection;
        this.anthology$gravityDirection = direction;
        this.anthology$prevGravityDirection = previousDirection;
        this.anthology$gravityForced = forced;
        this.anthology$gravityTransitionDuration = Math.max(0, transitionDuration);
        this.anthology$gravityTransitionRemaining = Math.max(0, transitionRemaining);
        this.anthology$gravityTransitionAxis = transitionAxis;
        if (oldDirection != direction) {
            this.anthology$refreshGravityBounds();
        }
    }

    @Unique
    private Entity anthology$entity() {
        return (Entity) (Object) this;
    }

    @Unique
    private void anthology$refreshGravityBounds() {
        this.setBoundingBox(this.makeBoundingBox());
    }

    @Override
    public void anthology$resetGravityState() {
        this.anthology$gravityDirection = GravityDirection.DOWN;
        this.anthology$prevGravityDirection = GravityDirection.DOWN;
        this.anthology$gravityForced = false;
        this.anthology$effectGravityManaged = false;
        this.anthology$gravityBeforeEffect = GravityDirection.DOWN;
        this.anthology$gravityTransitionDuration = 0;
        this.anthology$gravityTransitionRemaining = 0;
        this.anthology$gravityTransitionAxis = null;
        this.anthology$refreshGravityBounds();
    }

    @Unique
    private void anthology$adjustPositionForGravityChange(GravityDirection oldDirection, GravityDirection newDirection) {
        if (oldDirection == newDirection) {
            return;
        }

        Entity entity = this.anthology$entity();
        double yOffset = newDirection.isInverted() ? entity.getBbHeight() : -entity.getBbHeight();
        entity.setPos(entity.getX(), entity.getY() + yOffset, entity.getZ());
        entity.setOnGround(false);
        entity.resetFallDistance();
    }

    @ModifyVariable(method = "updateFallDistanceAndCheckFallDamage", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private double anthology$invertFallDamageY(double worldY) {
        Entity entity = (Entity) (Object) this;
        if (!GravityApi.isGravityInverted(entity) || entity instanceof Player) {
            return worldY;
        }

        return -worldY;
    }

    @Unique
    private boolean anthology$isTouchingAntiwater(Entity entity) {
        return anthology$intersectsAntiwater(entity, entity.getBoundingBox().inflate(0.05D));
    }

    @Unique
    private boolean anthology$intersectsAntiwater(Entity entity, AABB box) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int y = min.getY(); y <= max.getY(); y++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    cursor.set(x, y, z);
                    FluidState fluidState = entity.level().getFluidState(cursor);
                    if (GravityHooks.isInvertedFluid(fluidState)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @ModifyVariable(method = "isSupportedBy", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private BlockPos anthology$mirrorSupportBlock(BlockPos pos) {
        Entity entity = (Entity) (Object) this;
        if (!GravityApi.isGravityInverted(entity)) {
            return pos;
        }

        return pos.above();
    }
}
