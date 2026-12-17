package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.boss.BossClock;
import com.craisinlord.anthology.boss.MotionPath.Ease;
import com.craisinlord.anthology.gravity.GravityAccess;
import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityTransition;
import com.craisinlord.anthology.registry.AnthologyEntities;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public final class TurningSlabEntity extends Entity {
    private static final EntityDataAccessor<String> SPEC = SynchedEntityData.defineId(TurningSlabEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> RIDERS = SynchedEntityData.defineId(TurningSlabEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> MOTION = SynchedEntityData.defineId(TurningSlabEntity.class, EntityDataSerializers.STRING);
    private static final TurningSlabSpec DEFAULT_SPEC = new TurningSlabSpec(BlockPos.ZERO, 1, 1, 1, TurningSlabSpec.Axis.X, false);
    private static final int QUIET_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final int LINGER_TICKS = 3;
    private static final double STAND_TOLERANCE = 0.25D;
    private static final double NUDGE_STEP = 0.25D;
    private static final double NUDGE_DISTANCE = 4.0D;
    private static final double PUSH_REACH = 0.75D;
    private static final double PUSH_ACCELERATION = 0.12D;
    private static final double PUSH_SPEED = 0.45D;
    private static final double EDGE_SHOVE = 0.6D;
    private static final int EDGE_SHOVE_TICKS = 3;
    private static final double REJOIN_DISTANCE = 3.0D;

    private final Map<UUID, Rider> riders = new HashMap<>();
    private TurningSlabSpec spec = DEFAULT_SPEC;
    private SlabCells cells = SlabCells.EMPTY;
    private Phase phase = Phase.WAITING;
    private long startTime;
    private int duration = 1;
    private float fromAngle;
    private float targetAngle;
    private Ease easing = Ease.LINEAR;
    private Map<BlockPos, VoxelShape> heldShapes = Map.of();
    private boolean finishOnLoad;
    private boolean releasing;

    public TurningSlabEntity(EntityType<? extends TurningSlabEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    static TurningSlabEntity create(ServerLevel level, TurningSlabSpec spec, float targetAngle, int durationTicks, Ease easing, int startDelayTicks) {
        checkMotion(targetAngle, durationTicks);
        if (startDelayTicks < 0) {
            throw new IllegalArgumentException("The start delay cannot be negative");
        }
        SlabCells.capture(level, spec);
        AABB source = SlabGeometry.box(spec).deflate(0.01D);
        AABB destination = SlabGeometry.turnedBox(spec, targetAngle).deflate(0.01D);
        for (TurningSlabEntity other : activeSlabs(level)) {
            if (other.claims(source) || other.claims(destination)) {
                throw new IllegalStateException("Another turning slab is already using this space");
            }
        }
        TurningSlabEntity slab = new TurningSlabEntity(AnthologyEntities.turningSlab(), level);
        slab.spec = spec;
        slab.setPos(SlabGeometry.pivot(spec));
        slab.startTime = level.getGameTime() + startDelayTicks;
        slab.duration = durationTicks;
        slab.targetAngle = targetAngle;
        slab.easing = easing;
        slab.syncSpec();
        slab.syncMotion();
        if (!level.addFreshEntity(slab)) {
            throw new IllegalStateException("The turning slab could not be added to the level");
        }
        slab.access().anthology$activeSlabs().add(slab);
        if (startDelayTicks == 0) {
            slab.begin();
        }
        return slab;
    }

    static List<TurningSlabEntity> activeSlabs(Level level) {
        Set<TurningSlabEntity> active = ((SlabLevelAccess) level).anthology$activeSlabs();
        active.removeIf(slab -> slab.isRemoved() || slab.phase == Phase.SETTLED);
        return List.copyOf(active);
    }

    private static void checkMotion(float targetAngle, int durationTicks) {
        if (durationTicks < 1 || !(Math.abs(targetAngle) <= 360.0F)) {
            throw new IllegalArgumentException("Invalid turning slab duration or target angle");
        }
    }

    public void turnTo(float angle, int durationTicks, Ease ease) {
        if (this.level().isClientSide()) {
            return;
        }
        checkMotion(angle, durationTicks);
        if (this.phase != Phase.HELD) {
            throw new IllegalStateException("Only a held slab can be turned again");
        }
        AABB destination = SlabGeometry.turnedBox(this.spec, angle).deflate(0.01D);
        for (TurningSlabEntity other : activeSlabs(this.level())) {
            if (other != this && other.claims(destination)) {
                throw new IllegalStateException("Another turning slab is already using this space");
            }
        }
        this.clearHeld();
        this.fromAngle = this.targetAngle;
        this.targetAngle = angle;
        this.duration = durationTicks;
        this.easing = ease;
        this.startTime = this.level().getGameTime();
        this.setPhase(Phase.TURNING);
    }

    public void forceComplete() {
        if (this.level().isClientSide() || this.phase == Phase.SETTLED) {
            return;
        }
        if (this.phase == Phase.WAITING) {
            this.discard();
            return;
        }
        this.settle(settledAngle(this.targetAngle));
    }

    public TurningSlabSpec spec() {
        return this.spec;
    }

    public SlabCells cells() {
        return this.cells;
    }

    public Phase phase() {
        return this.phase;
    }

    public TurningSlabSpec.Axis axis() {
        return this.spec.axis();
    }

    public float targetAngle() {
        return this.targetAngle;
    }

    public int riderCount() {
        return this.getPassengers().size();
    }

    public boolean isSettled() {
        return this.phase == Phase.SETTLED;
    }

    public Map<BlockPos, VoxelShape> heldShapes() {
        return Map.copyOf(this.heldShapes);
    }

    public double angleAt(double gameTime) {
        return switch (this.phase) {
            case WAITING -> 0.0D;
            case TURNING -> Mth.lerp(this.progressAt(gameTime), this.fromAngle, this.targetAngle);
            case HELD, SETTLED -> this.targetAngle;
        };
    }

    public double renderAngle(float partialTick) {
        return this.angleAt(BossClock.renderTime(partialTick));
    }

    public float riderProgress(float partialTick) {
        return switch (this.phase) {
            case WAITING -> 0.0F;
            case TURNING -> (float) this.progressAt(this.level().isClientSide() ? BossClock.renderTime(partialTick) : this.level().getGameTime());
            case HELD, SETTLED -> 1.0F;
        };
    }

    private double progressAt(double gameTime) {
        double fraction = Mth.clamp((gameTime - this.startTime) / this.duration, 0.0D, 1.0D);
        return switch (this.easing) {
            case LINEAR -> fraction;
            case SMOOTH -> fraction * fraction * (3.0D - 2.0D * fraction);
            case IN -> fraction * fraction;
            case OUT -> 1.0D - (1.0D - fraction) * (1.0D - fraction);
        };
    }

    private SlabLevelAccess access() {
        return (SlabLevelAccess) this.level();
    }

    private boolean claims(AABB box) {
        return SlabGeometry.box(this.spec).intersects(box) || SlabGeometry.turnedBox(this.spec, this.targetAngle).intersects(box);
    }

    private static float settledAngle(float angle) {
        return Math.round(angle / 180.0F) * 180.0F;
    }

    private void setPhase(Phase phase) {
        this.phase = phase;
        this.syncMotion();
    }

    @Override
    public void tick() {
        this.firstTick = false;
        if (this.level().isClientSide()) {
            this.updateClientShapes();
            if (this.phase == Phase.TURNING) {
                this.pushEntities();
            }
            return;
        }
        if (this.phase != Phase.SETTLED) {
            this.access().anthology$activeSlabs().add(this);
        }
        if (this.finishOnLoad) {
            this.finishOnLoad = false;
            this.restoreAfterLoad();
            return;
        }
        long now = this.level().getGameTime();
        switch (this.phase) {
            case WAITING -> {
                if (now >= this.startTime) {
                    this.beginDelayed();
                }
            }
            case TURNING -> {
                this.resumeRejoinedRiders();
                if (now >= this.startTime + this.duration) {
                    this.finishMotion();
                } else {
                    this.pushEntities();
                }
            }
            case SETTLED -> {
                if (now >= this.startTime + LINGER_TICKS) {
                    this.discard();
                }
            }
            case HELD -> {
            }
        }
    }

    private void restoreAfterLoad() {
        if (this.cells.isEmpty() && this.phase != Phase.WAITING) {
            this.discard();
        } else if (this.phase == Phase.TURNING) {
            this.finishMotion();
        } else if (this.phase == Phase.HELD) {
            this.heldShapes = SlabGeometry.heldShapes(this.spec, this.cells, this.targetAngle);
            this.access().anthology$slabShapes().putAll(this.heldShapes);
        }
    }

    private void beginDelayed() {
        try {
            this.begin();
        } catch (IllegalArgumentException | IllegalStateException exception) {
            this.discard();
        }
    }

    private void begin() {
        this.cells = SlabCells.capture(this.level(), this.spec);
        this.syncSpec();
        this.crumbleAttached();
        List<BlockPos> removed = new ArrayList<>();
        this.cells.forEach((x, y, z, state) -> {
            BlockPos pos = this.spec.minCorner().offset(x, y, z);
            this.level().setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET_FLAGS);
            removed.add(pos);
        });
        this.updateAround(removed, SlabGeometry.box(this.spec));
        this.startTime = this.level().getGameTime();
        this.setPhase(Phase.TURNING);
        if (this.spec.carryRiders() && this.spec.hinge() == TurningSlabSpec.Hinge.CENTER && Math.abs(this.targetAngle) == 180.0F) {
            this.collectRiders();
        }
        TurningSlabs.fireStarted(this);
    }

    private void updateAround(List<BlockPos> positions, AABB inside) {
        for (BlockPos pos : positions) {
            BlockState state = this.level().getBlockState(pos);
            this.level().sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = pos.relative(direction);
                if (!inside.contains(Vec3.atCenterOf(neighbor))) {
                    this.level().neighborShapeChanged(direction.getOpposite(), neighbor, pos, state, Block.UPDATE_CLIENTS, Block.UPDATE_LIMIT);
                }
            }
        }
    }

    private void crumbleAttached() {
        BlockPos min = this.spec.minCorner();
        for (int x = 0; x < this.spec.width(); x++) {
            for (int z = 0; z < this.spec.depth(); z++) {
                this.crumble(min.offset(x, -1, z));
                this.crumble(min.offset(x, this.spec.height(), z));
            }
        }
    }

    private void crumble(BlockPos pos) {
        BlockState state = this.level().getBlockState(pos);
        if (!state.isAir() && !state.liquid() && !this.isUnbreakable(pos, state)) {
            this.level().destroyBlock(pos, true);
        }
    }

    private boolean isUnbreakable(BlockPos pos, BlockState state) {
        return state.getDestroySpeed(this.level(), pos) < 0.0F;
    }

    private void finishMotion() {
        if (this.targetAngle % 180.0F == 0.0F) {
            this.settle(this.targetAngle);
        } else {
            this.hold();
        }
    }

    private void hold() {
        this.heldShapes = SlabGeometry.heldShapes(this.spec, this.cells, this.targetAngle);
        this.access().anthology$slabShapes().putAll(this.heldShapes);
        for (BlockPos pos : this.heldShapes.keySet()) {
            if (this.level().isInWorldBounds(pos) && this.level().getBlockState(pos).isAir()) {
                this.level().setBlock(pos, TurningSlabBlocks.collisionState(), Block.UPDATE_ALL);
            }
        }
        this.setPhase(Phase.HELD);
        for (Entity entity : this.level().getEntities(this, SlabGeometry.turnedBox(this.spec, this.targetAngle), this::isPushable)) {
            this.freeFromHeldSlab(entity);
        }
        TurningSlabs.fireHeld(this);
    }

    private void clearHeld() {
        for (Map.Entry<BlockPos, VoxelShape> entry : this.heldShapes.entrySet()) {
            BlockPos pos = entry.getKey();
            this.access().anthology$slabShapes().remove(pos, entry.getValue());
            if (!this.level().isClientSide() && this.level().getBlockState(pos).is(TurningSlabBlocks.collisionState().getBlock())) {
                this.level().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        this.heldShapes = Map.of();
    }

    private void settle(float angle) {
        this.clearHeld();
        this.targetAngle = angle;
        this.startTime = this.level().getGameTime();
        this.setPhase(Phase.SETTLED);
        this.access().anthology$activeSlabs().remove(this);
        boolean half = angle % 360.0F != 0.0F;
        List<BlockPos> placed = new ArrayList<>();
        this.cells.forEach((x, y, z, state) -> {
            BlockPos pos = SlabGeometry.turnedPos(this.spec, x, y, z, half);
            if (this.place(pos, half ? SlabGeometry.halfTurn(state, this.spec.axis()) : state)) {
                placed.add(pos);
            }
        });
        AABB area = SlabGeometry.turnedBox(this.spec, angle);
        this.updateAround(placed, area);
        this.releaseRiders();
        for (Entity entity : this.level().getEntities(this, area, this::isPushable)) {
            this.freeFromSettledSlab(entity, area);
        }
        TurningSlabs.fireSettled(this);
    }

    private boolean place(BlockPos pos, BlockState state) {
        BlockState existing = this.level().getBlockState(pos);
        if (!existing.canBeReplaced()) {
            if (this.isUnbreakable(pos, existing)) {
                Block.dropResources(state, this.level(), BlockPos.containing(this.position()));
                return false;
            }
            this.level().destroyBlock(pos, true);
        }
        return this.level().setBlock(pos, state, QUIET_FLAGS);
    }

    private void freeFromSettledSlab(Entity entity, AABB area) {
        if (this.isFree(entity)) {
            return;
        }
        boolean inverted = GravityApi.isGravityInverted(entity);
        Vec3 face = new Vec3(entity.getX(), inverted ? area.minY : area.maxY, entity.getZ());
        Vec3 free = this.freePosition(entity, face, outOfFace(entity));
        if (free != null) {
            entity.teleportTo(free.x, free.y, free.z);
            entity.resetFallDistance();
        }
    }

    private void freeFromHeldSlab(Entity entity) {
        if (this.isFree(entity)) {
            return;
        }
        Vec3 outward = this.across().scale(this.side(entity));
        Vec3 best = null;
        for (Vec3 direction : List.of(outward, outward.scale(-1.0D), outOfFace(entity))) {
            Vec3 free = this.freePosition(entity, entity.position(), direction);
            if (free != null && (best == null || free.distanceToSqr(entity.position()) < best.distanceToSqr(entity.position()))) {
                best = free;
            }
        }
        if (best != null) {
            entity.teleportTo(best.x, best.y, best.z);
        }
    }

    private static Vec3 outOfFace(Entity entity) {
        return new Vec3(0.0D, GravityApi.isGravityInverted(entity) ? -1.0D : 1.0D, 0.0D);
    }

    private boolean isFree(Entity entity) {
        return this.level().noCollision(entity, entity.getBoundingBox().deflate(1.0E-4D));
    }

    @Nullable
    private Vec3 freePosition(Entity entity, Vec3 from, Vec3 direction) {
        AABB local = entity.getBoundingBox().move(entity.position().scale(-1.0D)).deflate(1.0E-4D);
        for (double distance = 0.0D; distance <= NUDGE_DISTANCE; distance += NUDGE_STEP) {
            Vec3 position = from.add(direction.scale(distance));
            if (this.level().noCollision(entity, local.move(position))) {
                return position;
            }
        }
        return null;
    }

    private void collectRiders() {
        AABB box = SlabGeometry.box(this.spec);
        List<Entity> standing = new ArrayList<>();
        for (Entity entity : this.level().getEntities(this, box.inflate(0.0D, 1.0D, 0.0D), this::canCarry)) {
            double face = GravityApi.isGravityInverted(entity) ? box.minY : box.maxY;
            boolean inFootprint = entity.getX() >= box.minX && entity.getX() < box.maxX && entity.getZ() >= box.minZ && entity.getZ() < box.maxZ;
            if (!inFootprint || Math.abs(entity.getY() - face) > STAND_TOLERANCE) {
                continue;
            }
            Map<UUID, Original> originals = new HashMap<>();
            entity.getSelfAndPassengers().forEach(member -> originals.put(member.getUUID(), Original.of(member)));
            this.riders.put(entity.getUUID(), new Rider(new Vec3(entity.getX(), face, entity.getZ()).subtract(this.position()), originals));
            standing.add(entity);
        }
        for (Entity entity : standing) {
            if (entity.startRiding(this, true, true)) {
                entity.getSelfAndPassengers().forEach(this::turnGravity);
            } else {
                this.riders.remove(entity.getUUID());
            }
        }
        this.syncRiders();
    }

    private boolean canCarry(Entity entity) {
        return entity.isAlive() && !entity.isSpectator() && entity.getVehicle() == null && !TurningSlabs.isExcluded(entity)
                && (entity instanceof LivingEntity || entity instanceof ItemEntity);
    }

    private void turnGravity(Entity entity) {
        Original original = Original.of(entity);
        GravityApi.setGravityDirection(entity, original.direction().isInverted() ? GravityDirection.DOWN : GravityDirection.UP,
                original.forced(), new GravityTransition(this.duration, this.gravityAxis()));
    }

    private Vec3 gravityAxis() {
        double sign = this.targetAngle < 0.0F ? -1.0D : 1.0D;
        return this.spec.axis() == TurningSlabSpec.Axis.X ? new Vec3(sign, 0.0D, 0.0D) : new Vec3(0.0D, 0.0D, sign);
    }

    private void resumeRejoinedRiders() {
        for (Map.Entry<UUID, Rider> entry : this.riders.entrySet()) {
            Player player = this.level().getPlayerByUUID(entry.getKey());
            if (player == null || player.isPassenger() || !player.isAlive()
                    || player.position().distanceTo(this.landing(entry.getValue())) > REJOIN_DISTANCE) {
                continue;
            }
            Original original = entry.getValue().originals().get(player.getUUID());
            if (original == null || !player.startRiding(this, true, true)) {
                continue;
            }
            int remaining = (int) Math.max(1L, this.startTime + this.duration - this.level().getGameTime());
            GravityApi.resumeTransition(player, original.direction(), original.forced(), this.duration, remaining, this.gravityAxis());
        }
    }

    private Vec3 landing(Rider rider) {
        return this.position().add(SlabGeometry.rotate(rider.offset(), this.targetAngle, this.spec.axis()));
    }

    private void releaseRiders() {
        this.releasing = true;
        for (Entity entity : List.copyOf(this.getPassengers())) {
            Rider rider = this.riders.get(entity.getUUID());
            Vec3 landing = rider == null ? entity.position() : this.landing(rider);
            Vec3 free = this.freePosition(entity, landing, outOfFace(entity));
            Vec3 position = free == null ? landing : free;
            entity.stopRiding();
            entity.getSelfAndPassengers().forEach(GravityApi::finishTransition);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.resetFallDistance();
            if (entity instanceof ServerPlayer player) {
                player.connection.teleport(position.x, position.y, position.z, player.getYRot(), player.getXRot());
            } else {
                entity.teleportTo(position.x, position.y, position.z);
            }
        }
        this.releasing = false;
        this.riders.clear();
        this.syncRiders();
        TurningSlabs.fireRidersReleased(this);
    }

    private boolean isPushable(Entity entity) {
        return entity.isAlive() && !entity.isSpectator() && !entity.noPhysics && !entity.isPassenger()
                && entity.getPistonPushReaction() != PushReaction.IGNORE
                && !(entity instanceof Projectile) && !TurningSlabs.isExcluded(entity);
    }

    private Vec3 across() {
        return this.spec.axis() == TurningSlabSpec.Axis.X ? new Vec3(0.0D, 0.0D, 1.0D) : new Vec3(1.0D, 0.0D, 0.0D);
    }

    private double side(Entity entity) {
        return entity.position().subtract(this.position()).dot(this.across()) < 0.0D ? -1.0D : 1.0D;
    }

    private void pushEntities() {
        double radius = SlabGeometry.radius(this.spec) + PUSH_REACH;
        AABB slab = SlabGeometry.box(this.spec).move(this.position().scale(-1.0D));
        AABB area = this.spec.axis() == TurningSlabSpec.Axis.X
                ? new AABB(slab.minX, -radius, -radius, slab.maxX, radius, radius)
                : new AABB(-radius, -radius, slab.minZ, radius, radius, slab.maxZ);
        double now = BossClock.now(this.level());
        double angle = this.angleAt(now);
        boolean shove = this.spec.hinge() != TurningSlabSpec.Hinge.CENTER && now - this.startTime < EDGE_SHOVE_TICKS;
        for (Entity entity : this.level().getEntities(this, area.move(this.position()), this::isPushable)) {
            if (entity instanceof Player player ? !player.isLocalPlayer() : this.level().isClientSide()) {
                continue;
            }
            AABB box = entity.getBoundingBox();
            Vec3 local = SlabGeometry.rotate(box.getCenter().subtract(this.position()), -angle, this.spec.axis());
            double reach = Math.max(box.getYsize(), box.getXsize()) * 0.5D + PUSH_REACH;
            if (!slab.inflate(reach).contains(local)) {
                continue;
            }
            Vec3 outward = this.across().scale(this.side(entity));
            Vec3 velocity = GravityApi.getWorldVelocity(entity);
            double current = velocity.dot(outward);
            double wanted = shove ? EDGE_SHOVE : Math.min(PUSH_SPEED, current + PUSH_ACCELERATION);
            if (wanted > current) {
                GravityApi.setWorldVelocity(entity, velocity.add(outward.scale(wanted - current)));
                entity.hurtMarked = true;
            }
        }
    }

    private void updateClientShapes() {
        if (this.phase == Phase.HELD && this.heldShapes.isEmpty() && !this.cells.isEmpty()) {
            this.heldShapes = SlabGeometry.heldShapes(this.spec, this.cells, this.targetAngle);
            this.access().anthology$slabShapes().putAll(this.heldShapes);
        }
    }

    @Override
    public void onClientRemoval() {
        this.clearHeld();
        super.onClientRemoval();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide() && reason.shouldDestroy() && !this.isRemoved() && !this.cells.isEmpty()
                && (this.phase == Phase.TURNING || this.phase == Phase.HELD)) {
            this.settle(settledAngle(this.targetAngle));
        }
        super.remove(reason);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction moveFunction) {
        Rider rider = this.riders.get(passenger.getUUID());
        if (rider == null) {
            return;
        }
        Vec3 position = this.position().add(SlabGeometry.rotate(rider.offset(), this.angleAt(BossClock.now(this.level())), this.spec.axis()));
        moveFunction.accept(passenger, position.x, position.y, position.z);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.riders.containsKey(passenger.getUUID());
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (this.level().isClientSide() || this.releasing || this.phase != Phase.TURNING) {
            return;
        }
        if (passenger instanceof ServerPlayer player && player.hasDisconnected()) {
            return;
        }
        Rider rider = this.riders.remove(passenger.getUUID());
        this.syncRiders();
        if (rider == null || passenger.isRemoved()) {
            return;
        }
        passenger.getSelfAndPassengers().forEach(member -> {
            Original original = rider.originals().get(member.getUUID());
            if (original != null) {
                GravityApi.setGravityDirection(member, original.direction(), original.forced(), GravityTransition.INSTANT);
            }
        });
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
    }

    @Override
    public boolean hasExactlyOnePlayerPassenger() {
        return false;
    }

    public void saveRider(Entity passenger, CompoundTag tag) {
        Rider rider = this.riders.get(passenger.getUUID());
        if (rider == null || !(passenger instanceof Player)) {
            return;
        }
        Vec3 landing = this.landing(rider);
        tag.put("Pos", doubleList(landing.x, landing.y, landing.z));
        tag.put("Rotation", floatList(passenger.getYRot() + GravityApi.transitionYaw(passenger), passenger.getXRot()));
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    public AABB getBoundingBoxForCulling() {
        double radius = SlabGeometry.radius(this.spec);
        AABB slab = SlabGeometry.box(this.spec);
        return this.spec.axis() == TurningSlabSpec.Axis.X
                ? new AABB(slab.minX, this.getY() - radius, this.getZ() - radius, slab.maxX, this.getY() + radius, this.getZ() + radius)
                : new AABB(this.getX() - radius, this.getY() - radius, slab.minZ, this.getX() + radius, this.getY() + radius, slab.maxZ);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SPEC, "");
        builder.define(RIDERS, "");
        builder.define(MOTION, "");
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (!this.level().isClientSide()) {
            return;
        }
        if (SPEC.equals(accessor)) {
            this.clearHeld();
            this.readSpec(parseCompound(this.entityData.get(SPEC)));
        } else if (RIDERS.equals(accessor)) {
            this.readRiders(parseCompound(this.entityData.get(RIDERS)));
        } else if (MOTION.equals(accessor)) {
            this.clearHeld();
            this.readMotion(parseCompound(this.entityData.get(MOTION)));
            this.updateClientShapes();
        }
    }

    private void syncSpec() {
        this.entityData.set(SPEC, this.writeSpec().toString());
    }

    private void syncMotion() {
        this.entityData.set(MOTION, this.writeMotion().toString());
    }

    private void syncRiders() {
        this.entityData.set(RIDERS, this.writeRiders().toString());
    }

    private CompoundTag writeSpec() {
        CompoundTag tag = new CompoundTag();
        BlockPos min = this.spec.minCorner();
        tag.putIntArray("Min", new int[] {min.getX(), min.getY(), min.getZ()});
        tag.putIntArray("Size", new int[] {this.spec.width(), this.spec.height(), this.spec.depth()});
        tag.putInt("Axis", this.spec.axis().ordinal());
        tag.putInt("Hinge", this.spec.hinge().ordinal());
        tag.putBoolean("CarryRiders", this.spec.carryRiders());
        tag.put("Blocks", this.cells.save());
        return tag;
    }

    private void readSpec(CompoundTag tag) {
        int[] min = tag.getIntArray("Min").orElse(new int[0]);
        int[] size = tag.getIntArray("Size").orElse(new int[0]);
        if (min.length != 3 || size.length != 3) {
            return;
        }
        this.spec = new TurningSlabSpec(new BlockPos(min[0], min[1], min[2]), size[0], size[1], size[2],
                pick(TurningSlabSpec.Axis.values(), tag.getInt("Axis").orElse(0)), pick(TurningSlabSpec.Hinge.values(), tag.getInt("Hinge").orElse(0)),
                tag.getBoolean("CarryRiders").orElse(false));
        this.cells = SlabCells.load(this.level().holderLookup(Registries.BLOCK), tag.getCompound("Blocks").orElseGet(CompoundTag::new));
    }

    private CompoundTag writeMotion() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", this.phase.ordinal());
        tag.putLong("Start", this.startTime);
        tag.putInt("Duration", this.duration);
        tag.putFloat("From", this.fromAngle);
        tag.putFloat("To", this.targetAngle);
        tag.putInt("Easing", this.easing.ordinal());
        return tag;
    }

    private void readMotion(CompoundTag tag) {
        this.phase = pick(Phase.values(), tag.getInt("Phase").orElse(0));
        this.startTime = tag.getLong("Start").orElse(0L);
        this.duration = Math.max(1, tag.getInt("Duration").orElse(1));
        this.fromAngle = tag.getFloat("From").orElse(0.0F);
        this.targetAngle = tag.getFloat("To").orElse(0.0F);
        this.easing = pick(Ease.values(), tag.getInt("Easing").orElse(0));
    }

    private CompoundTag writeRiders() {
        ListTag list = new ListTag();
        this.riders.forEach((id, rider) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", id.toString());
            entry.put("Offset", doubleList(rider.offset().x, rider.offset().y, rider.offset().z));
            ListTag originals = new ListTag();
            rider.originals().forEach((member, original) -> {
                CompoundTag value = new CompoundTag();
                value.putString("Id", member.toString());
                value.putString("Direction", original.direction().getSerializedName());
                value.putBoolean("Forced", original.forced());
                originals.add(value);
            });
            entry.put("Gravity", originals);
            list.add(entry);
        });
        CompoundTag tag = new CompoundTag();
        tag.put("List", list);
        return tag;
    }

    private void readRiders(CompoundTag tag) {
        this.riders.clear();
        for (Tag element : tag.getList("List").orElseGet(ListTag::new)) {
            CompoundTag entry = (CompoundTag) element;
            ListTag offset = entry.getList("Offset").orElseGet(ListTag::new);
            Map<UUID, Original> originals = new HashMap<>();
            for (Tag value : entry.getList("Gravity").orElseGet(ListTag::new)) {
                CompoundTag gravity = (CompoundTag) value;
                String id = gravity.getString("Id").orElse("");
                try {
                    originals.put(UUID.fromString(id), new Original(
                            GravityDirection.parse(gravity.getString("Direction").orElse("")).orElse(GravityDirection.DOWN), gravity.getBoolean("Forced").orElse(false)));
                } catch (IllegalArgumentException exception) {
                }
            }
            String id = entry.getString("Id").orElse("");
            if (offset.size() >= 3) {
                try {
                    this.riders.put(UUID.fromString(id), new Rider(new Vec3(offset.getDouble(0).orElse(0.0D), offset.getDouble(1).orElse(0.0D), offset.getDouble(2).orElse(0.0D)), originals));
                } catch (IllegalArgumentException exception) {
                }
            }
        }
    }

    private static <T> T pick(T[] values, int index) {
        return values[Mth.clamp(index, 0, values.length - 1)];
    }

    @Override
    protected void readAdditionalSaveData(ValueInput tag) {
        this.readSpec(parseCompound(tag.getStringOr("Spec", "")));
        this.readMotion(parseCompound(tag.getStringOr("Motion", "")));
        this.readRiders(parseCompound(tag.getStringOr("Riders", "")));
        this.setPos(SlabGeometry.pivot(this.spec));
        this.finishOnLoad = true;
        this.syncSpec();
        this.syncMotion();
        this.syncRiders();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput tag) {
        tag.putString("Spec", this.writeSpec().toString());
        tag.putString("Motion", this.writeMotion().toString());
        tag.putString("Riders", this.writeRiders().toString());
    }

    private static CompoundTag parseCompound(String value) {
        try {
            return TagParser.parseCompoundFully(value);
        } catch (Exception exception) {
            return new CompoundTag();
        }
    }

    private static ListTag doubleList(double... values) {
        ListTag list = new ListTag();
        for (double value : values) {
            list.add(DoubleTag.valueOf(value));
        }
        return list;
    }

    private static ListTag floatList(float... values) {
        ListTag list = new ListTag();
        for (float value : values) {
            list.add(FloatTag.valueOf(value));
        }
        return list;
    }

    @Override
    public boolean shouldBeSaved() {
        return this.phase != Phase.SETTLED && super.shouldBeSaved();
    }

    public enum Phase {
        WAITING,
        TURNING,
        HELD,
        SETTLED
    }

    private record Rider(Vec3 offset, Map<UUID, Original> originals) {
    }

    private record Original(GravityDirection direction, boolean forced) {
        private static Original of(Entity entity) {
            GravityAccess access = (GravityAccess) entity;
            return new Original(access.anthology$getGravityDirection(), access.anthology$isGravityForced() && !access.anthology$isEffectGravityManaged());
        }
    }
}
