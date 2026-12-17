package com.craisinlord.anthology.mixins.portal;

import com.craisinlord.anthology.portal.PortalEntity;
import com.craisinlord.anthology.portal.PortalLevelAccess;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Level.class)
public abstract class LevelPortalMixin implements PortalLevelAccess {
    @Unique
    private final Map<UUID, PortalEntity> anthology$portals = new ConcurrentHashMap<>();

    @Override
    public Map<UUID, PortalEntity> anthology$portals() {
        return this.anthology$portals;
    }
}
