package com.craisinlord.anthology.fabric;

import com.craisinlord.anthology.Anthology;
import com.craisinlord.anthology.effect.AnthologyEffects;
import com.craisinlord.anthology.registry.AnthologyBlocks;
import com.craisinlord.anthology.registry.AnthologyDataSerializers;
import com.craisinlord.anthology.registry.AnthologyEntities;
import com.craisinlord.anthology.registry.ContentBootstrap;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityDataRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;

public final class AnthologyFabricContent implements ContentBootstrap {
    @Override
    public void bootstrap() {
        FabricEntityDataRegistry.register(Anthology.id("compound_tag"), AnthologyDataSerializers.COMPOUND_TAG);
        AnthologyEffects.register((name, effect) -> Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, Anthology.id(name), effect.get()));
        AnthologyEntities.register((name, type) -> {
            EntityType<?> registered = Registry.register(BuiltInRegistries.ENTITY_TYPE, Anthology.id(name), type.get());
            return () -> registered;
        });
        AnthologyBlocks.register((name, block) -> {
            Block registered = Registry.register(BuiltInRegistries.BLOCK, Anthology.id(name), block.get());
            return () -> registered;
        });
        AnthologyFabricEntities.register();
    }
}
