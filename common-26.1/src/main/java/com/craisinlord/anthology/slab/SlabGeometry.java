package com.craisinlord.anthology.slab;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class SlabGeometry {
    private static final int SAMPLES = 4;
    private static final int FULL_MASK = 0xFFFF;
    private static final Map<Integer, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    private SlabGeometry() {
    }

    public static Vec3 pivot(TurningSlabSpec spec) {
        double x = spec.minCorner().getX() + spec.width() / 2.0D;
        double y = spec.minCorner().getY() + spec.height() / 2.0D;
        double z = spec.minCorner().getZ() + spec.depth() / 2.0D;
        if (spec.hinge() != TurningSlabSpec.Hinge.CENTER) {
            boolean far = spec.hinge() == TurningSlabSpec.Hinge.EDGE_MAX;
            if (spec.axis() == TurningSlabSpec.Axis.X) {
                z = spec.minCorner().getZ() + (far ? spec.depth() : 0);
            } else {
                x = spec.minCorner().getX() + (far ? spec.width() : 0);
            }
        }
        return new Vec3(x, y, z);
    }

    public static AABB box(TurningSlabSpec spec) {
        BlockPos min = spec.minCorner();
        return new AABB(min.getX(), min.getY(), min.getZ(),
                min.getX() + spec.width(), min.getY() + spec.height(), min.getZ() + spec.depth());
    }

    public static Vec3 rotate(Vec3 offset, double degrees, TurningSlabSpec.Axis axis) {
        double sin = sin(degrees);
        double cos = sin(degrees + 90.0D);
        if (axis == TurningSlabSpec.Axis.X) {
            return new Vec3(offset.x, offset.y * cos - offset.z * sin, offset.y * sin + offset.z * cos);
        }
        return new Vec3(offset.x * cos - offset.y * sin, offset.x * sin + offset.y * cos, offset.z);
    }

    public static AABB turnedBox(TurningSlabSpec spec, double degrees) {
        Vec3 pivot = pivot(spec);
        AABB box = box(spec).move(pivot.scale(-1.0D));
        Vec3 first = rotate(new Vec3(box.minX, box.minY, box.minZ), degrees, spec.axis());
        AABB result = new AABB(first, first);
        for (int corner = 1; corner < 8; corner++) {
            Vec3 point = rotate(new Vec3((corner & 1) == 0 ? box.minX : box.maxX, (corner & 2) == 0 ? box.minY : box.maxY,
                    (corner & 4) == 0 ? box.minZ : box.maxZ), degrees, spec.axis());
            result = result.minmax(new AABB(point, point));
        }
        return result.move(pivot);
    }

    public static double radius(TurningSlabSpec spec) {
        Vec3 pivot = pivot(spec);
        AABB box = box(spec);
        double across = spec.axis() == TurningSlabSpec.Axis.X
                ? Math.max(pivot.z - box.minZ, box.maxZ - pivot.z)
                : Math.max(pivot.x - box.minX, box.maxX - pivot.x);
        return Math.sqrt(across * across + spec.height() * spec.height() / 4.0D);
    }

    public static BlockPos turnedPos(TurningSlabSpec spec, int x, int y, int z, boolean half) {
        BlockPos min = spec.minCorner();
        if (!half) {
            return min.offset(x, y, z);
        }
        Vec3 pivot = pivot(spec);
        Vec3 offset = new Vec3(min.getX() + x + 0.5D, min.getY() + y + 0.5D, min.getZ() + z + 0.5D).subtract(pivot);
        return BlockPos.containing(rotate(offset, 180.0D, spec.axis()).add(pivot));
    }

    public static Map<BlockPos, VoxelShape> heldShapes(TurningSlabSpec spec, SlabCells cells, double degrees) {
        Map<BlockPos, VoxelShape> shapes = new HashMap<>();
        Vec3 pivot = pivot(spec);
        BlockPos min = spec.minCorner();
        AABB bounds = turnedBox(spec, degrees).deflate(1.0E-4D);
        boolean alongX = spec.axis() == TurningSlabSpec.Axis.X;
        BlockPos from = BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ);
        BlockPos to = BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ);
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            int mask = 0;
            for (int v = 0; v < SAMPLES; v++) {
                for (int u = 0; u < SAMPLES; u++) {
                    double across = (u + 0.5D) / SAMPLES;
                    Vec3 sample = new Vec3(pos.getX() + (alongX ? 0.5D : across), pos.getY() + (v + 0.5D) / SAMPLES,
                            pos.getZ() + (alongX ? across : 0.5D));
                    Vec3 source = rotate(sample.subtract(pivot), -degrees, spec.axis()).add(pivot);
                    if (cells.isFilled(Mth.floor(source.x) - min.getX(), Mth.floor(source.y) - min.getY(), Mth.floor(source.z) - min.getZ())) {
                        mask |= 1 << (v * SAMPLES + u);
                    }
                }
            }
            if (mask != 0) {
                shapes.put(pos.immutable(), shape(mask, alongX));
            }
        }
        return shapes;
    }

    private static VoxelShape shape(int mask, boolean alongX) {
        if (mask == FULL_MASK) {
            return Shapes.block();
        }
        return SHAPES.computeIfAbsent(mask | (alongX ? 1 << 16 : 0), key -> buildShape(mask, alongX));
    }

    private static VoxelShape buildShape(int mask, boolean alongX) {
        VoxelShape shape = Shapes.empty();
        double size = 1.0D / SAMPLES;
        for (int v = 0; v < SAMPLES; v++) {
            int u = 0;
            while (u < SAMPLES) {
                if (!isSet(mask, u, v)) {
                    u++;
                    continue;
                }
                int start = u;
                while (u < SAMPLES && isSet(mask, u, v)) {
                    u++;
                }
                shape = Shapes.or(shape, alongX
                        ? Shapes.box(0.0D, v * size, start * size, 1.0D, (v + 1) * size, u * size)
                        : Shapes.box(start * size, v * size, 0.0D, u * size, (v + 1) * size, 1.0D));
            }
        }
        return shape.optimize();
    }

    private static boolean isSet(int mask, int u, int v) {
        return (mask & 1 << (v * SAMPLES + u)) != 0;
    }

    public static BlockState halfTurn(BlockState state, TurningSlabSpec.Axis axis) {
        BlockState turned = state.mirror(axis == TurningSlabSpec.Axis.X ? Mirror.LEFT_RIGHT : Mirror.FRONT_BACK);
        if (turned.hasProperty(BlockStateProperties.HALF)) {
            turned = turned.setValue(BlockStateProperties.HALF,
                    turned.getValue(BlockStateProperties.HALF) == Half.TOP ? Half.BOTTOM : Half.TOP);
        }
        if (turned.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            turned = turned.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                    turned.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                            ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
        }
        if (turned.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            SlabType type = turned.getValue(BlockStateProperties.SLAB_TYPE);
            if (type != SlabType.DOUBLE) {
                turned = turned.setValue(BlockStateProperties.SLAB_TYPE, type == SlabType.TOP ? SlabType.BOTTOM : SlabType.TOP);
            }
        }
        if (turned.hasProperty(BlockStateProperties.FACING)) {
            Direction facing = turned.getValue(BlockStateProperties.FACING);
            if (facing.getAxis() == Direction.Axis.Y) {
                turned = turned.setValue(BlockStateProperties.FACING, facing.getOpposite());
            }
        }
        if (turned.hasProperty(BlockStateProperties.ATTACH_FACE)) {
            AttachFace face = turned.getValue(BlockStateProperties.ATTACH_FACE);
            if (face != AttachFace.WALL) {
                turned = turned.setValue(BlockStateProperties.ATTACH_FACE, face == AttachFace.FLOOR ? AttachFace.CEILING : AttachFace.FLOOR);
            }
        }
        if (turned.hasProperty(BlockStateProperties.UP) && turned.hasProperty(BlockStateProperties.DOWN)) {
            boolean up = turned.getValue(BlockStateProperties.UP);
            boolean down = turned.getValue(BlockStateProperties.DOWN);
            turned = turned.setValue(BlockStateProperties.UP, down).setValue(BlockStateProperties.DOWN, up);
        }
        return turned;
    }

    private static double sin(double degrees) {
        double wrapped = ((degrees % 360.0D) + 360.0D) % 360.0D;
        if (wrapped == 0.0D || wrapped == 180.0D) {
            return 0.0D;
        }
        if (wrapped == 90.0D) {
            return 1.0D;
        }
        return wrapped == 270.0D ? -1.0D : Math.sin(Math.toRadians(wrapped));
    }
}
