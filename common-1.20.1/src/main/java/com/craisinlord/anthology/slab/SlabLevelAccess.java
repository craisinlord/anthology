package com.craisinlord.anthology.slab;

import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.VoxelShape;

public interface SlabLevelAccess {
    Map<BlockPos, VoxelShape> anthology$slabShapes();

    Set<TurningSlabEntity> anthology$activeSlabs();
}
