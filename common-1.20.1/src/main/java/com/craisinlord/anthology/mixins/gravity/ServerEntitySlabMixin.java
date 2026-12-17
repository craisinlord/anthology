package com.craisinlord.anthology.mixins.gravity;

import com.craisinlord.anthology.slab.TurningSlabEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
public abstract class ServerEntitySlabMixin {
    @Shadow
    @Final
    private Entity entity;

    @WrapOperation(method = "sendChanges",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerEntity;removedPassengers(Ljava/util/List;Ljava/util/List;)Ljava/util/stream/Stream;"))
    private Stream<Entity> anthology$landWithoutSnapping(List<Entity> current, List<Entity> previous, Operation<Stream<Entity>> original) {
        return this.entity instanceof TurningSlabEntity slab && slab.isSettled() ? Stream.empty() : original.call(current, previous);
    }
}
