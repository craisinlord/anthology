package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.boss.BossClock;
import com.craisinlord.anthology.boss.MotionPath.Ease;
import com.craisinlord.anthology.gravity.GravityAccess;
import com.craisinlord.anthology.gravity.GravityApi;
import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityTransition;
import com.craisinlord.anthology.network.AnthologyNetwork;
import com.craisinlord.anthology.registry.AnthologyDataSerializers;
import com.craisinlord.anthology.registry.AnthologyEntities;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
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
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public final class TurningSlabEntity extends Entity {
    private static final EntityDataAccessor<CompoundTag> SPEC = SynchedEntityData.defineId(TurningSlabEntity.class, AnthologyDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> RIDERS = SynchedEntityData.defineId(TurningSlabEntity.class, AnthologyDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> MOTION = SynchedEntityData.defineId(TurningSlabEntity.class, AnthologyDataSerializers.COMPOUND_TAG);
    private static final TurningSlabSpec DEFAULT_SPEC = new TurningSlabSpec(BlockPos.ZERO, 1, 1, 1, TurningSlabSpec.Axis.X, false);
    private static final int QUIET_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final int LINGER_TICKS = 3;
    private static final int REST_TICKS = 2;
    public static final int LANDING_TICKS = LINGER_TICKS + REST_TICKS;
    private static final double STAND_TOLERANCE = 0.25D;
    private static final double NUDGE_STEP = 0.25D;
    private static final double NUDGE_DISTANCE = 4.0D;
    private static final double PUSH_REACH = 0.75D;
    private static final double PUSH_ACCELERATION = 0.12D;
    private static final double PUSH_SPEED = 0.45D;
    private static final double EDGE_SHOVE = 0.6D;
    private static final int EDGE_SHOVE_TICKS = 3;
    private static final double REJOIN_DISTANCE = 3.0D;
    private static final double FACE_GAP = 1.0E-5D;
    private static final double JUMP_CATCH = 1.5D;
    private static final double BOARDING_DISTANCE = 1.5D;
    private static final double BOARDING_HEIGHT = 0.9D;
    private static final double MAX_WALK_HEIGHT = 16.0D;
    private static final double MAX_WALK_STEP = 10.0D;
    private static final double STEP_SOUND_DISTANCE = 1.67D;
    private static final int RIDER_SYNC_TICKS = 10;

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
    private boolean ridersMoved;
    @Nullable
    private SlabWalker walker;
    @Nullable
    private UUID walkerId;
    @Nullable
    private Vec3 boardingPosition;
    private Vec3 boardingVelocity = Vec3.ZERO;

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
        this.releaseRiders();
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

    public Vec3 turned(Vec3 offset) {
        return SlabGeometry.rotate(offset, this.angleAt(BossClock.now(this.level())), this.spec.axis());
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
        return this.easing.apply(Math.clamp((gameTime - this.startTime) / this.duration, 0.0D, 1.0D));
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
            this.followRiders();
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
                if (now >= this.startTime + this.duration + REST_TICKS) {
                    this.finishMotion();
                } else {
                    this.pushEntities();
                    if (this.ridersMoved && now % RIDER_SYNC_TICKS == 0L) {
                        this.syncRiders();
                    }
                }
            }
            case SETTLED -> {
                if (!this.riders.isEmpty() && now > this.startTime) {
                    this.releaseRiders();
                }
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
        Vec3 face = new Vec3(entity.getX(), inverted ? area.minY - FACE_GAP : area.maxY + FACE_GAP, entity.getZ());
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
        for (Entity entity : this.level().getEntities(this, box.inflate(0.0D, JUMP_CATCH, 0.0D), this::canCarry)) {
            double face = GravityApi.isGravityInverted(entity) ? box.minY : box.maxY;
            boolean inFootprint = entity.getX() >= box.minX && entity.getX() < box.maxX && entity.getZ() >= box.minZ && entity.getZ() < box.maxZ;
            double above = (entity.getY() - face) * (GravityApi.isGravityInverted(entity) ? -1.0D : 1.0D);
            boolean airborne = above > STAND_TOLERANCE;
            if (!inFootprint || above < -STAND_TOLERANCE || airborne && !isJumping(entity, above)) {
                continue;
            }
            Map<UUID, Original> originals = new HashMap<>();
            entity.getSelfAndPassengers().forEach(member -> originals.put(member.getUUID(), Original.of(member)));
            this.riders.put(entity.getUUID(), new Rider(new Vec3(entity.getX(), airborne ? entity.getY() : face, entity.getZ()).subtract(this.position()), originals));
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
        standing.forEach(this::boardAtOnce);
    }

    private void boardAtOnce(Entity entity) {
        List<SynchedEntityData.DataValue<?>> data = this.entityData.getNonDefaultValues();
        if (entity instanceof ServerPlayer player && player.getVehicle() == this && data != null) {
            player.connection.send(new ClientboundSetEntityDataPacket(this.getId(), data));
            player.connection.send(new ClientboundSetPassengersPacket(this));
        }
    }

    private static boolean isJumping(Entity entity, double above) {
        return entity instanceof Player player && above <= JUMP_CATCH && !player.getAbilities().flying && !player.isFallFlying();
    }

    private boolean canCarry(Entity entity) {
        return entity.isAlive() && !entity.isSpectator() && entity.getVehicle() == null && !TurningSlabs.isExcluded(entity)
                && (entity instanceof LivingEntity || entity instanceof ItemEntity);
    }

    private void turnGravity(Entity entity) {
        Original original = Original.of(entity);
        GravityApi.setGravityDirection(entity, original.direction().isInverted() ? GravityDirection.DOWN : GravityDirection.UP,
                original.forced(), new GravityTransition(this.duration + LANDING_TICKS, this.gravityAxis()));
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
            if (!original.forced() && !original.managed()) {
                SlabInversion.clearHeld(player);
            }
            int total = this.duration + LANDING_TICKS;
            int remaining = (int) Math.max(1L, this.startTime + total - this.level().getGameTime());
            GravityApi.resumeTransition(player, original.direction(), original.forced(), total, remaining, this.gravityAxis());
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
            Vec3 position = (free == null ? landing : free).add(outOfFace(entity).scale(FACE_GAP));
            if (rider != null) {
                entity.getSelfAndPassengers().forEach(member -> SlabInversion.land(member, rider.isForced(member)));
            }
            entity.stopRiding();
            if (entity instanceof ServerPlayer player) {
                player.setPos(landing);
                player.connection.send(new ClientboundSetPassengersPacket(this));
            }
            entity.getSelfAndPassengers().forEach(GravityApi::finishTransition);
            entity.setDeltaMovement(Vec3.ZERO);
            entity.resetFallDistance();
            if (entity instanceof ServerPlayer player) {
                player.connection.teleport(new PositionMoveRotation(position.subtract(landing), Vec3.ZERO, 0.0F, 0.0F), Relative.ALL);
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
                && entity.getPistonPushReaction() != PushReaction.IGNORE_ENTITY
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
                entity.needsSync = true;
                entity.syncVelocity = true;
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
        if (!this.level().isClientSide() && reason.shouldDestroy() && !this.isRemoved() && !this.riders.isEmpty()) {
            this.releaseRiders();
        }
        super.remove(reason);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction moveFunction) {
        Rider rider = this.riders.get(passenger.getUUID());
        if (rider == null) {
            return;
        }
        Vec3 position = this.position().add(this.turned(rider.offset()));
        moveFunction.accept(passenger, position.x, position.y, position.z);
    }

    public void walk(Player player, boolean jumping) {
        Rider rider = this.riders.get(player.getUUID());
        if (rider == null || !this.isCarrying()) {
            return;
        }
        if (this.walker == null) {
            this.walker = this.startWalking(player, rider);
            this.walkerId = player.getUUID();
        }
        this.walker.step(player, jumping);
        boolean moved = !this.walker.offset().equals(rider.offset());
        rider.moveTo(this.walker.offset());
        rider.stride = this.walker.stride();
        player.setOnGround(this.walker.isGrounded());
        player.horizontalCollision = this.walker.isBlocked();
        player.minorHorizontalCollision = false;
        if (this.walker.isGrounded()) {
            this.playSteps(player, rider);
        }
        if (moved && this.level().isClientSide()) {
            AnthologyNetwork.sendToServer(new SlabWalkPayload(this.getId(), this.walker.offset(), this.walker.hasJumped()));
        }
    }

    private SlabWalker startWalking(Player player, Rider rider) {
        Original original = rider.originals().get(player.getUUID());
        GravityDirection gravity = original == null ? GravityApi.getPrevGravityDirection(player) : original.direction();
        AABB footprint = SlabGeometry.box(this.spec).move(this.position().scale(-1.0D));
        double face = gravity.isInverted() ? footprint.minY : footprint.maxY;
        Vec3 start = rider.offset();
        Vec3 velocity = Vec3.ZERO;
        if (this.boardingPosition != null) {
            Vec3 boarded = this.boardingPosition.subtract(this.position());
            Vec3 gap = boarded.subtract(start);
            if (gap.horizontalDistance() <= BOARDING_DISTANCE && Math.abs(gap.y) <= BOARDING_HEIGHT
                    && boarded.x > footprint.minX && boarded.x < footprint.maxX && boarded.z > footprint.minZ && boarded.z < footprint.maxZ) {
                start = boarded;
                velocity = this.boardingVelocity;
            }
        }
        boolean grounded = (start.y - face) * (gravity.isInverted() ? -1.0D : 1.0D) <= FACE_GAP * 2.0D;
        if (grounded && Math.abs(start.y - face) <= STAND_TOLERANCE) {
            start = new Vec3(start.x, face, start.z);
        }
        return new SlabWalker(this.spec, this.cells, gravity, start, velocity, grounded);
    }

    void acceptWalk(ServerPlayer player, Vec3 offset, boolean jumped) {
        Rider rider = this.riders.get(player.getUUID());
        if (rider == null || !this.isCarrying() || !this.isWalkable(rider, player, offset)) {
            return;
        }
        double distance = offset.subtract(rider.offset()).horizontalDistance();
        boolean level = Math.abs(offset.y - rider.offset().y) < 1.0E-4D;
        rider.moveTo(offset);
        rider.stride = distance;
        this.ridersMoved = true;
        if (jumped) {
            player.jumpFromGround();
            player.setDeltaMovement(Vec3.ZERO);
        }
        if (level) {
            this.playSteps(player, rider);
            if (player.isSprinting()) {
                player.causeFoodExhaustion((float) distance * 0.1F);
            }
        }
        AnthologyNetwork.sendToTrackingAndSelf(player, new SlabRiderPayload(this.getId(), player.getId(), offset));
    }

    private boolean isCarrying() {
        return this.phase == Phase.TURNING || this.phase == Phase.SETTLED;
    }

    private boolean isWalkable(Rider rider, Player player, Vec3 offset) {
        if (!Double.isFinite(offset.x) || !Double.isFinite(offset.y) || !Double.isFinite(offset.z)) {
            return false;
        }
        Original original = rider.originals().get(player.getUUID());
        boolean inverted = original != null && original.direction().isInverted();
        AABB box = SlabGeometry.box(this.spec).move(this.position().scale(-1.0D));
        double height = inverted ? box.maxY - offset.y : offset.y - box.minY;
        return offset.x >= box.minX && offset.x <= box.maxX && offset.z >= box.minZ && offset.z <= box.maxZ
                && height >= -FACE_GAP && height <= this.spec.height() + MAX_WALK_HEIGHT
                && offset.distanceTo(rider.offset()) <= MAX_WALK_STEP;
    }

    private void playSteps(Player player, Rider rider) {
        rider.walked += rider.stride;
        if (rider.walked < STEP_SOUND_DISTANCE) {
            return;
        }
        rider.walked = 0.0D;
        Original original = rider.originals().get(player.getUUID());
        Vec3 feet = rider.offset().add(this.position()).subtract(Vec3.atLowerCornerOf(this.spec.minCorner()));
        BlockState ground = SlabWalker.groundState(this.cells, feet, original == null ? GravityDirection.DOWN : original.direction());
        if (!ground.isAir() && !player.isShiftKeyDown()) {
            ground.getSounds(this.level()).stepSound().ifPresent(sound -> player.playSound(sound.value(), ground.getSounds(this.level()).volume() * 0.15F,
                    ground.getSounds(this.level()).pitch()));
        }
    }

    void followRider(@Nullable Entity entity, Vec3 offset) {
        Rider rider = entity == null ? null : this.riders.get(entity.getUUID());
        if (rider != null) {
            rider.target = offset;
        }
    }

    private void followRiders() {
        this.riders.forEach((id, rider) -> {
            if (!id.equals(this.walkerId)) {
                Vec3 before = rider.offset;
                rider.offset = before.distanceToSqr(rider.target) < 1.0E-6D ? rider.target : before.lerp(rider.target, 0.5D);
                rider.stride = rider.offset.subtract(before).horizontalDistance();
            }
        });
    }

    public double strideOf(Entity entity) {
        Rider rider = this.riders.get(entity.getUUID());
        return rider == null ? 0.0D : rider.stride;
    }

    public float bobOf(Player player) {
        return this.walker != null && this.walker.isGrounded() && player.getUUID().equals(this.walkerId)
                ? Math.min(0.1F, (float) this.walker.stride()) : 0.0F;
    }

    @Override
    protected void addPassenger(Entity passenger) {
        if (this.level().isClientSide() && this.walker == null && passenger instanceof Player player && player.isLocalPlayer()) {
            this.boardingPosition = player.position();
            this.boardingVelocity = GravityApi.getWorldVelocity(player);
        }
        super.addPassenger(passenger);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.riders.containsKey(passenger.getUUID());
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (this.level().isClientSide() && this.walker != null && passenger.getUUID().equals(this.walkerId)) {
            GravityApi.setWorldVelocity(passenger, SlabGeometry.rotate(this.walker.slabVelocity(), this.targetAngle, this.spec.axis()));
        }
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
                GravityApi.setGravityDirection(member, original.direction(), original.forced() || original.managed(), GravityTransition.INSTANT);
                if (original.managed()) {
                    ((GravityAccess) member).anthology$setEffectGravityManaged(true, GravityDirection.DOWN);
                }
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

    public void saveRider(Entity passenger, ValueOutput tag) {
        Rider rider = this.riders.get(passenger.getUUID());
        if (rider == null || !(passenger instanceof Player)) {
            return;
        }
        Vec3 landing = this.landing(rider);
        tag.store("Pos", Vec3.CODEC, landing);
        tag.store("Rotation", Vec2.CODEC, new Vec2(passenger.getYRot() + GravityApi.transitionYaw(passenger), passenger.getXRot()));
        if (!rider.isForced(passenger)) {
            SlabInversion.saveLanded(tag, (Player) passenger, GravityApi.isGravityInverted(passenger));
        }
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
        return PushReaction.IMMOVEABLE;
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
        builder.define(SPEC, new CompoundTag());
        builder.define(RIDERS, new CompoundTag());
        builder.define(MOTION, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (!this.level().isClientSide()) {
            return;
        }
        if (SPEC.equals(accessor)) {
            this.clearHeld();
            this.readSpec(this.entityData.get(SPEC));
        } else if (RIDERS.equals(accessor)) {
            this.readRiders(this.entityData.get(RIDERS));
        } else if (MOTION.equals(accessor)) {
            this.clearHeld();
            this.readMotion(this.entityData.get(MOTION));
            this.updateClientShapes();
        }
    }

    private void syncSpec() {
        this.entityData.set(SPEC, this.writeSpec());
    }

    private void syncMotion() {
        this.entityData.set(MOTION, this.writeMotion());
    }

    private void syncRiders() {
        this.ridersMoved = false;
        this.entityData.set(RIDERS, this.writeRiders());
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
                pick(TurningSlabSpec.Axis.values(), tag.getIntOr("Axis", 0)), pick(TurningSlabSpec.Hinge.values(), tag.getIntOr("Hinge", 0)),
                tag.getBooleanOr("CarryRiders", false));
        this.cells = SlabCells.load(this.level().holderLookup(Registries.BLOCK), tag.getCompoundOrEmpty("Blocks"));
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
        this.phase = pick(Phase.values(), tag.getIntOr("Phase", 0));
        this.startTime = tag.getLongOr("Start", 0L);
        this.duration = Math.max(1, tag.getIntOr("Duration", 1));
        this.fromAngle = tag.getFloatOr("From", 0.0F);
        this.targetAngle = tag.getFloatOr("To", 0.0F);
        this.easing = pick(Ease.values(), tag.getIntOr("Easing", 0));
    }

    private CompoundTag writeRiders() {
        ListTag list = new ListTag();
        this.riders.forEach((id, rider) -> {
            CompoundTag entry = new CompoundTag();
            entry.store("Id", UUIDUtil.CODEC, id);
            entry.store("Offset", Vec3.CODEC, rider.offset());
            ListTag originals = new ListTag();
            rider.originals().forEach((member, original) -> {
                CompoundTag value = new CompoundTag();
                value.store("Id", UUIDUtil.CODEC, member);
                value.putString("Direction", original.direction().getSerializedName());
                value.putBoolean("Forced", original.forced());
                value.putBoolean("Managed", original.managed());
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
        Map<UUID, Rider> known = new HashMap<>(this.riders);
        this.riders.clear();
        tag.getListOrEmpty("List").compoundStream().forEach(entry -> {
            UUID id = entry.read("Id", UUIDUtil.CODEC).orElse(null);
            if (id == null) {
                return;
            }
            Map<UUID, Original> originals = new HashMap<>();
            entry.getListOrEmpty("Gravity").compoundStream().forEach(gravity -> gravity.read("Id", UUIDUtil.CODEC).ifPresent(member ->
                    originals.put(member, new Original(GravityDirection.parse(gravity.getStringOr("Direction", "")).orElse(GravityDirection.DOWN),
                            gravity.getBooleanOr("Forced", false), gravity.getBooleanOr("Managed", false)))));
            Rider rider = new Rider(entry.read("Offset", Vec3.CODEC).orElse(Vec3.ZERO), originals);
            Rider previous = known.get(id);
            if (previous != null) {
                rider.offset = previous.offset;
                rider.target = previous.target;
                rider.stride = previous.stride;
                rider.walked = previous.walked;
            }
            this.riders.put(id, rider);
        });
    }

    private static <T> T pick(T[] values, int index) {
        return values[Math.clamp(index, 0, values.length - 1)];
    }

    @Override
    protected void readAdditionalSaveData(ValueInput tag) {
        this.readSpec(tag.read("Spec", CompoundTag.CODEC).orElseGet(CompoundTag::new));
        this.readMotion(tag.read("Motion", CompoundTag.CODEC).orElseGet(CompoundTag::new));
        this.readRiders(tag.read("Riders", CompoundTag.CODEC).orElseGet(CompoundTag::new));
        this.setPos(SlabGeometry.pivot(this.spec));
        this.finishOnLoad = true;
        this.syncSpec();
        this.syncMotion();
        this.syncRiders();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput tag) {
        tag.store("Spec", CompoundTag.CODEC, this.writeSpec());
        tag.store("Motion", CompoundTag.CODEC, this.writeMotion());
        tag.store("Riders", CompoundTag.CODEC, this.writeRiders());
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

    private static final class Rider {
        private final Map<UUID, Original> originals;
        private Vec3 offset;
        private Vec3 target;
        private double stride;
        private double walked;

        private Rider(Vec3 offset, Map<UUID, Original> originals) {
            this.offset = offset;
            this.target = offset;
            this.originals = originals;
        }

        private Vec3 offset() {
            return this.offset;
        }

        private Map<UUID, Original> originals() {
            return this.originals;
        }

        private boolean isForced(Entity member) {
            Original original = this.originals.get(member.getUUID());
            return original == null || original.forced();
        }

        private void moveTo(Vec3 position) {
            this.offset = position;
            this.target = position;
        }
    }

    private record Original(GravityDirection direction, boolean forced, boolean managed) {
        private static Original of(Entity entity) {
            GravityAccess access = (GravityAccess) entity;
            boolean managed = access.anthology$isEffectGravityManaged();
            return new Original(access.anthology$getGravityDirection(), access.anthology$isGravityForced() && !managed, managed);
        }
    }
}
