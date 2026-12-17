package com.craisinlord.anthology.slab;

import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class TurningSlabBlocks {
    private static Supplier<? extends Block> collision;

    private TurningSlabBlocks() {
    }

    public static void register(BiFunction<String, Supplier<Block>, Supplier<? extends Block>> registrar) {
        collision = registrar.apply("turning_slab_collision", TurningSlabCollisionBlock::new);
    }

    public static BlockState collisionState() {
        if (collision == null) {
            throw new IllegalStateException("Turning slab collision block is not registered");
        }
        return collision.get().defaultBlockState();
    }
}
