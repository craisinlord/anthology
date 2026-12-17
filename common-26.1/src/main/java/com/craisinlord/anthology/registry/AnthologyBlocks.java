package com.craisinlord.anthology.registry;

import com.craisinlord.anthology.slab.TurningSlabBlocks;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.registries.Registries;

public final class AnthologyBlocks {
    private AnthologyBlocks() {
    }

    public static void register(BiFunction<String, Supplier<Block>, Supplier<? extends Block>> registrar) {
        TurningSlabBlocks.register(registrar);
        LegacyIds.add(Registries.BLOCK, "turning_slab_collision");
    }
}
