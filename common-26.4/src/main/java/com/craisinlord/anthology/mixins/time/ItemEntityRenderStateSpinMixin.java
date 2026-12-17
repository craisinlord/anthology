package com.craisinlord.anthology.mixins.time;

import com.craisinlord.anthology.time.client.ItemEntityRenderStateAccess;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemEntityRenderState.class)
public abstract class ItemEntityRenderStateSpinMixin implements ItemEntityRenderStateAccess {
    @Unique
    private ItemEntity anthology$itemEntity;

    @Override
    public ItemEntity anthology$getItemEntity() {
        return this.anthology$itemEntity;
    }

    @Override
    public void anthology$setItemEntity(ItemEntity item) {
        this.anthology$itemEntity = item;
    }
}
