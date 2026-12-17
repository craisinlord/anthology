package com.craisinlord.anthology.slab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class TurningSlabCollisionBlock extends Block {
    private static final int CHECK_TICKS = 40;
    private static final BooleanProperty ORPHANED = BooleanProperty.create("orphaned");

    public TurningSlabCollisionBlock(Properties properties) {
        super(properties.strength(-1.0F, 3600000.0F).noLootTable().noOcclusion().dynamicShape()
                .pushReaction(PushReaction.IMMOVEABLE).isValidSpawn((state, level, pos, type) -> false));
        this.registerDefaultState(this.defaultBlockState().setValue(ORPHANED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ORPHANED);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        level.scheduleTick(pos, this, CHECK_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean orphaned = !((SlabLevelAccess) level).anthology$slabShapes().containsKey(pos);
        if (orphaned && state.getValue(ORPHANED)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE_ALL);
            return;
        }
        if (orphaned != state.getValue(ORPHANED)) {
            level.setBlock(pos, state.setValue(ORPHANED, orphaned), UPDATE_CLIENTS);
        }
        level.scheduleTick(pos, this, CHECK_TICKS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level instanceof SlabLevelAccess access) {
            return access.anthology$slabShapes().getOrDefault(pos, Shapes.empty());
        }
        return Shapes.block();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.getShape(state, level, pos, context);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }
}
