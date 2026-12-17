package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.Anthology;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class TurningSlabBlocks {
    private static final ResourceKey<Block> COLLISION =
            ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Anthology.MODID, "turning_slab_collision"));
    private static Supplier<? extends Block> collision;

    private TurningSlabBlocks() {
    }

    public static void register(BiFunction<String, Supplier<Block>, Supplier<? extends Block>> registrar) {
        collision = registrar.apply(COLLISION.identifier().getPath(),
                () -> new TurningSlabCollisionBlock(BlockBehaviour.Properties.of().setId(COLLISION)));
    }

    public static BlockState collisionState() {
        if (collision == null) {
            throw new IllegalStateException("Turning slab collision block is not registered");
        }
        return collision.get().defaultBlockState();
    }
}
