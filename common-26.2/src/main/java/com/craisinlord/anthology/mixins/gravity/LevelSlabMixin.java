package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.slab.SlabLevelAccess;
import com.craisinlord.anthology.slab.SlabLevelState;
import com.craisinlord.anthology.slab.TurningSlabEntity;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Level.class)
public abstract class LevelSlabMixin implements SlabLevelAccess {
    @Unique
    private final SlabLevelState anthology$slabState = SlabLevelState.create();

    @Override
    public Map<BlockPos, VoxelShape> anthology$slabShapes() {
        return this.anthology$slabState.shapes();
    }

    @Override
    public Set<TurningSlabEntity> anthology$activeSlabs() {
        return this.anthology$slabState.active();
    }
}
