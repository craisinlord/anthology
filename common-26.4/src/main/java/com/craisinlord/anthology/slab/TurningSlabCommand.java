package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.boss.MotionPath.Ease;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public final class TurningSlabCommand {
    private static final int GRID_COUNT = 5;
    private static final int PLATE_SIZE = 12;
    private static final int PLATE_HEIGHT = 2;
    private static final int GRID_PITCH = 13;

    private TurningSlabCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var grid = Commands.literal("grid").then(Commands.argument("origin", BlockPosArgument.blockPos())
                .executes(context -> buildGrid(context.getSource().getLevel(), BlockPosArgument.getLoadedBlockPos(context, "origin"), context.getSource())));
        var reset = Commands.literal("reset").then(Commands.argument("origin", BlockPosArgument.blockPos())
                .executes(context -> buildGrid(context.getSource().getLevel(), BlockPosArgument.getLoadedBlockPos(context, "origin"), context.getSource())));
        var wave = Commands.literal("wave").then(Commands.argument("origin", BlockPosArgument.blockPos())
                .then(Commands.argument("ticks", IntegerArgument.integer(1, 1200))
                        .executes(context -> wave(context.getSource(), BlockPosArgument.getLoadedBlockPos(context, "origin"),
                                IntegerArgument.getInteger(context, "ticks")))));
        var turn = operation("turn", false);
        var hold = operation("hold", true);
        var back = Commands.literal("back").then(Commands.argument("origin", BlockPosArgument.blockPos())
                .then(Commands.argument("ix", IntegerArgument.integer(0, 4)).then(Commands.argument("iz", IntegerArgument.integer(0, 4))
                        .then(Commands.argument("degrees", FloatArgument.floatArg(-360.0F, 360.0F))
                                .then(Commands.argument("ticks", IntegerArgument.integer(1, 1200))
                                        .executes(context -> turnHeld(context.getSource(), BlockPosArgument.getLoadedBlockPos(context, "origin"),
                                                IntegerArgument.getInteger(context, "ix"), IntegerArgument.getInteger(context, "iz"),
                                                FloatArgument.getFloat(context, "degrees"), IntegerArgument.getInteger(context, "ticks"))))))));
        dispatcher.register(Commands.literal("anthology").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
                .then(Commands.literal("slab").then(grid).then(reset).then(wave).then(turn).then(hold).then(back)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> operation(String name, boolean hold) {
        var ticks = Commands.argument("ticks", IntegerArgument.integer(1, 1200));
        var x = axisOperation(TurningSlabSpec.Axis.X, hold);
        var z = axisOperation(TurningSlabSpec.Axis.Z, hold);
        ticks.then(x);
        ticks.then(z);
        var degrees = Commands.argument("degrees", FloatArgument.floatArg(-360.0F, 360.0F)).then(ticks);
        var iz = Commands.argument("iz", IntegerArgument.integer(0, 4)).then(degrees);
        var ix = Commands.argument("ix", IntegerArgument.integer(0, 4)).then(iz);
        return Commands.literal(name).then(Commands.argument("origin", BlockPosArgument.blockPos()).then(ix));
    }

    private static int executeOperation(CommandSourceStack source, CommandContext<CommandSourceStack> context,
            TurningSlabSpec.Axis axis, TurningSlabSpec.Hinge hinge, boolean hold) throws CommandSyntaxException {
        BlockPos origin = BlockPosArgument.getLoadedBlockPos(context, "origin");
        int ix = IntegerArgument.getInteger(context, "ix");
        int iz = IntegerArgument.getInteger(context, "iz");
        float degrees = FloatArgument.getFloat(context, "degrees");
        int ticks = IntegerArgument.getInteger(context, "ticks");
        BlockPos min = origin.offset(ix * GRID_PITCH, 0, iz * GRID_PITCH);
        if (hasActiveSlab(source.getLevel(), min)) {
            source.sendFailure(Component.literal("Plate " + ix + "," + iz + " is already turning or held"));
            return 0;
        }
        if (!hasTurnableBlocks(source.getLevel(), min)) {
            source.sendFailure(Component.literal("No turnable blocks found in plate " + ix + "," + iz + " at " + min.toShortString()));
            return 0;
        }
        TurningSlabSpec spec = new TurningSlabSpec(min, PLATE_SIZE, PLATE_HEIGHT, PLATE_SIZE, axis, hinge, !hold);
        try {
            TurningSlabEntity slab;
            if (hold) {
                slab = TurningSlabs.hold(source.getLevel(), spec, degrees, ticks);
                source.sendSuccess(() -> Component.literal("Holding plate " + ix + "," + iz + " around " + axis), true);
            } else {
                slab = TurningSlabs.turn(source.getLevel(), spec, degrees, ticks);
                source.sendSuccess(() -> Component.literal("Turning plate " + ix + "," + iz + " around " + axis + " (riders "
                        + slab.riderCount() + ")"), true);
            }
        } catch (IllegalArgumentException | IllegalStateException exception) {
            source.sendFailure(Component.literal("Could not start plate " + ix + "," + iz + ": " + exception.getMessage()));
            return 0;
        }
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> axisOperation(TurningSlabSpec.Axis axis, boolean hold) {
        String name = axis == TurningSlabSpec.Axis.X ? "x" : "z";
        var axisBuilder = Commands.literal(name).executes(context -> executeOperation(context.getSource(), context, axis, TurningSlabSpec.Hinge.CENTER, hold));
        axisBuilder.then(Commands.literal("edge_min").executes(context -> executeOperation(context.getSource(), context, axis, TurningSlabSpec.Hinge.EDGE_MIN, hold)));
        axisBuilder.then(Commands.literal("edge_max").executes(context -> executeOperation(context.getSource(), context, axis, TurningSlabSpec.Hinge.EDGE_MAX, hold)));
        return axisBuilder;
    }

    private static int buildGrid(ServerLevel level, BlockPos origin, CommandSourceStack source) {
        AABB bounds = new AABB(origin.getX(), origin.getY(), origin.getZ(), origin.getX() + GRID_COUNT * GRID_PITCH,
                origin.getY() + PLATE_HEIGHT + 8, origin.getZ() + GRID_COUNT * GRID_PITCH);
        for (TurningSlabEntity slab : TurningSlabs.active(level)) {
            if (bounds.contains(slab.position())) {
                slab.forceComplete();
            }
        }
        for (int x = 0; x < GRID_COUNT * GRID_PITCH; x++) {
            for (int z = 0; z < GRID_COUNT * GRID_PITCH; z++) {
                boolean plate = x % GRID_PITCH < PLATE_SIZE && z % GRID_PITCH < PLATE_SIZE;
                for (int y = 0; y < PLATE_HEIGHT; y++) {
                    BlockPos pos = origin.offset(x, y, z);
                    level.setBlock(pos, plate ? Blocks.STONE.defaultBlockState() : Blocks.STAINED_GLASS.magenta().defaultBlockState(), 3);
                }
            }
        }
        source.sendSuccess(() -> Component.literal("Built the 5 by 5 turning slab grid at " + origin.toShortString()), true);
        return GRID_COUNT * GRID_COUNT;
    }

    private static int turnHeld(CommandSourceStack source, BlockPos origin, int ix, int iz, float degrees, int ticks) {
        BlockPos min = origin.offset(ix * GRID_PITCH, 0, iz * GRID_PITCH);
        for (TurningSlabEntity slab : TurningSlabs.active(source.getLevel())) {
            if (slab.spec().minCorner().equals(min) && slab.phase() == TurningSlabEntity.Phase.HELD) {
                try {
                    slab.turnTo(degrees, ticks, Ease.SMOOTH);
                } catch (IllegalArgumentException | IllegalStateException exception) {
                    source.sendFailure(Component.literal("Could not turn plate " + ix + "," + iz + ": " + exception.getMessage()));
                    return 0;
                }
                source.sendSuccess(() -> Component.literal("Turning held plate " + ix + "," + iz + " to " + degrees), true);
                return 1;
            }
        }
        source.sendFailure(Component.literal("Plate " + ix + "," + iz + " is not held"));
        return 0;
    }

    private static int wave(CommandSourceStack source, BlockPos origin, int ticks) {
        int started = 0;
        for (int ix = 0; ix < GRID_COUNT; ix++) {
            for (int iz = 0; iz < GRID_COUNT; iz++) {
                BlockPos min = origin.offset(ix * GRID_PITCH, 0, iz * GRID_PITCH);
                if (hasActiveSlab(source.getLevel(), min) || !hasTurnableBlocks(source.getLevel(), min)) {
                    continue;
                }
                try {
                    TurningSlabs.turn(source.getLevel(), new TurningSlabSpec(min, PLATE_SIZE, PLATE_HEIGHT, PLATE_SIZE,
                            TurningSlabSpec.Axis.X, true), 180.0F, ticks, (ix + iz) * 6);
                    started++;
                } catch (IllegalArgumentException | IllegalStateException exception) {
                    source.sendFailure(Component.literal("Could not start wave at plate " + ix + "," + iz + ": " + exception.getMessage()));
                    return 0;
                }
            }
        }
        if (started == 0) {
            source.sendFailure(Component.literal("No turnable plates found in the 5 by 5 area at " + origin.toShortString()));
            return 0;
        }
        int count = started;
        source.sendSuccess(() -> Component.literal("Started a staggered turning wave across " + count + " plates"), true);
        return started;
    }

    private static boolean hasActiveSlab(ServerLevel level, BlockPos min) {
        return TurningSlabs.active(level).stream().anyMatch(slab -> slab.spec().minCorner().equals(min));
    }

    private static boolean hasTurnableBlocks(ServerLevel level, BlockPos min) {
        for (int x = 0; x < PLATE_SIZE; x++) {
            for (int y = 0; y < PLATE_HEIGHT; y++) {
                for (int z = 0; z < PLATE_SIZE; z++) {
                    var state = level.getBlockState(min.offset(x, y, z));
                    if (!state.isAir() && !state.is(TurningSlabBlocks.collisionState().getBlock())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
