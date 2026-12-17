package com.craisinlord.anthology.mixins.portal.client;

import net.minecraft.client.Camera;
import net.minecraft.world.level.material.FogType;
import net.minecraft.client.renderer.Projection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Camera.class)
public interface CameraPortalViewAccessor {
    @Accessor("initialized")
    void anthology$setInitialized(boolean initialized);

    @Accessor("detached")
    void anthology$setDetached(boolean detached);
    @Accessor("projection")
    Projection anthology$getProjection();
    @Accessor("fogType")
    void anthology$setFogType(FogType fogType);

    @Invoker("calculateFogType")
    FogType anthology$calculateFogType();
}
