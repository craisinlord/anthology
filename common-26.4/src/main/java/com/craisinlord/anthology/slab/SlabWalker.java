package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.gravity.GravityDirection;
import com.craisinlord.anthology.gravity.GravityRotationUtil;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class SlabWalker {
    private static final double EDGE_MARGIN = 1.0E-3D;
    private static final double EPSILON = 1.0E-7D;
    private static final double RESTING_FALL = -0.0784D;
    private static final int JUMP_DELAY = 10;

    private final TurningSlabSpec spec;
    private final SlabCells cells;
    private final GravityDirection gravity;
    private final Vec3 corner;
    private Vec3 offset;
    private Vec3 velocity;
    private boolean grounded;
    private boolean jumped;
    private boolean blocked;
    private int jumpDelay;
    private double stride;

    SlabWalker(TurningSlabSpec spec, SlabCells cells, GravityDirection gravity, Vec3 offset, Vec3 slabVelocity, boolean grounded) {
        this.spec = spec;
        this.cells = cells;
        this.gravity = gravity;
        this.corner = Vec3.atLowerCornerOf(spec.minCorner()).subtract(SlabGeometry.pivot(spec));
        this.offset = offset;
        this.grounded = grounded;
        Vec3 own = this.turn(slabVelocity);
        this.velocity = grounded ? new Vec3(own.x, RESTING_FALL, own.z) : own;
    }

    Vec3 offset() {
        return this.offset;
    }

    Vec3 slabVelocity() {
        return this.turn(this.velocity);
    }

    boolean isGrounded() {
        return this.grounded;
    }

    boolean hasJumped() {
        return this.jumped;
    }

    boolean isBlocked() {
        return this.blocked;
    }

    double stride() {
        return this.stride;
    }

    void step(Player player, boolean jumping) {
        this.jump(player, jumping);
        BlockState ground = groundState(this.cells, this.offset.subtract(this.corner), this.gravity);
        float friction = this.grounded ? ground.getBlock().getFriction() : 1.0F;
        float speed = this.grounded
                ? player.getSpeed() * (0.21600002F / (friction * friction * friction))
                : player.isSprinting() ? 0.025999999F : 0.02F;
        this.velocity = this.velocity.add(input(player, speed));
        Vec3 wanted = this.turn(this.velocity);
        Vec3 moved = this.move(player, wanted);
        this.offset = this.offset.add(moved);
        this.stride = moved.horizontalDistance();

        boolean blockedX = Math.abs(moved.x - wanted.x) > EPSILON;
        boolean blockedZ = Math.abs(moved.z - wanted.z) > EPSILON;
        boolean stopped = Math.abs(moved.y - wanted.y) > EPSILON;
        boolean landed = stopped && this.velocity.y < 0.0D;
        this.blocked = (blockedX || blockedZ) && this.stride < wanted.horizontalDistance() * 0.5D;
        this.grounded = landed;
        double gravityPull = player.getGravity();
        if (this.velocity.y <= 0.0D && player.hasEffect(MobEffects.SLOW_FALLING)) {
            gravityPull = Math.min(gravityPull, 0.01D);
        }
        double drag = friction * 0.91F * (landed ? ground.getBlock().getSpeedFactor() : 1.0F);
        this.velocity = new Vec3(blockedX ? 0.0D : this.velocity.x * drag, ((stopped ? 0.0D : this.velocity.y) - gravityPull) * 0.98F,
                blockedZ ? 0.0D : this.velocity.z * drag);
    }

    private void jump(Player player, boolean jumping) {
        this.jumped = false;
        if (this.jumpDelay > 0) {
            this.jumpDelay--;
        }
        if (!jumping) {
            this.jumpDelay = 0;
            return;
        }
        if (!this.grounded || this.jumpDelay > 0) {
            return;
        }
        float factor = groundState(this.cells, this.offset.subtract(this.corner), this.gravity).getBlock().getJumpFactor();
        double power = player.getAttributeValue(Attributes.JUMP_STRENGTH) * factor + player.getJumpBoostPower();
        if (power <= 1.0E-5D) {
            return;
        }
        Vec3 push = Vec3.ZERO;
        if (player.isSprinting()) {
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            push = new Vec3(-Mth.sin(yaw) * 0.2D, 0.0D, Mth.cos(yaw) * 0.2D);
        }
        this.velocity = new Vec3(this.velocity.x + push.x, power, this.velocity.z + push.z);
        this.jumped = true;
        this.jumpDelay = JUMP_DELAY;
    }

    private static Vec3 input(Player player, float speed) {
        Vec3 input = new Vec3(player.xxa, 0.0D, player.zza);
        double length = input.lengthSqr();
        if (length < EPSILON) {
            return Vec3.ZERO;
        }
        Vec3 scaled = (length > 1.0D ? input.normalize() : input).scale(speed);
        float sin = Mth.sin(player.getYRot() * Mth.DEG_TO_RAD);
        float cos = Mth.cos(player.getYRot() * Mth.DEG_TO_RAD);
        return new Vec3(scaled.x * cos - scaled.z * sin, 0.0D, scaled.z * cos + scaled.x * sin);
    }

    private Vec3 turn(Vec3 vector) {
        return GravityRotationUtil.vecPlayerToWorld(vector, this.gravity);
    }

    private Vec3 move(Player player, Vec3 wanted) {
        Vec3 feet = this.offset.subtract(this.corner);
        double up = this.gravity.isInverted() ? -1.0D : 1.0D;
        double half = player.getBbWidth() / 2.0D;
        double height = player.getBbHeight();
        AABB box = new AABB(feet.x - half, up > 0.0D ? feet.y : feet.y - height, feet.z - half,
                feet.x + half, up > 0.0D ? feet.y + height : feet.y, feet.z + half);
        double step = player.maxUpStep();
        List<VoxelShape> shapes = this.shapes(box.expandTowards(wanted).expandTowards(0.0D, up * step, 0.0D).inflate(EPSILON));
        Vec3 moved = collide(box, wanted, shapes);
        boolean blockedSideways = moved.x != wanted.x || moved.z != wanted.z;
        boolean onFloor = this.grounded || moved.y != wanted.y && wanted.y * up < 0.0D;
        if (blockedSideways && onFloor && step > 0.0D) {
            Vec3 raised = collide(box, new Vec3(0.0D, up * step, 0.0D), shapes);
            Vec3 across = collide(box.move(raised), new Vec3(wanted.x, 0.0D, wanted.z), shapes);
            if (across.horizontalDistanceSqr() > moved.horizontalDistanceSqr() + EPSILON) {
                Vec3 lowered = collide(box.move(raised).move(across), new Vec3(0.0D, wanted.y - raised.y, 0.0D), shapes);
                moved = raised.add(across).add(lowered);
            }
        }
        double x = Math.clamp(feet.x + moved.x, EDGE_MARGIN, this.spec.width() - EDGE_MARGIN);
        double z = Math.clamp(feet.z + moved.z, EDGE_MARGIN, this.spec.depth() - EDGE_MARGIN);
        double y = up > 0.0D ? Math.max(0.0D, feet.y + moved.y) : Math.min(this.spec.height(), feet.y + moved.y);
        return new Vec3(x - feet.x, y - feet.y, z - feet.z);
    }

    private List<VoxelShape> shapes(AABB area) {
        List<VoxelShape> shapes = new ArrayList<>();
        BlockPos from = BlockPos.containing(area.minX, area.minY - 0.5D, area.minZ);
        BlockPos to = BlockPos.containing(area.maxX, area.maxY + 0.5D, area.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            VoxelShape shape = this.cells.getBlockState(pos).getCollisionShape(this.cells, pos);
            if (!shape.isEmpty()) {
                shapes.add(shape.move(pos.getX(), pos.getY(), pos.getZ()));
            }
        }
        return shapes;
    }

    private static Vec3 collide(AABB box, Vec3 move, List<VoxelShape> shapes) {
        double y = Shapes.collide(Direction.Axis.Y, box, shapes, move.y);
        AABB current = box.move(0.0D, y, 0.0D);
        double x = move.x;
        double z = move.z;
        if (Math.abs(x) < Math.abs(z)) {
            z = Shapes.collide(Direction.Axis.Z, current, shapes, z);
            x = Shapes.collide(Direction.Axis.X, current.move(0.0D, 0.0D, z), shapes, x);
        } else {
            x = Shapes.collide(Direction.Axis.X, current, shapes, x);
            z = Shapes.collide(Direction.Axis.Z, current.move(x, 0.0D, 0.0D), shapes, z);
        }
        return new Vec3(x, y, z);
    }

    static BlockState groundState(SlabCells cells, Vec3 feet, GravityDirection gravity) {
        return cells.getBlockState(BlockPos.containing(feet.x, feet.y + (gravity.isInverted() ? 0.5D : -0.5D), feet.z));
    }
}
