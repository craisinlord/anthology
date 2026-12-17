package com.craisinlord.anthology.slab;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.VoxelShape;

public record SlabLevelState(Map<BlockPos, VoxelShape> shapes, Set<TurningSlabEntity> active) {
    public static SlabLevelState create() {
        return new SlabLevelState(new ConcurrentHashMap<>(), ConcurrentHashMap.newKeySet());
    }
}
