package com.craisinlord.anthology.portal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public final class PortalRegistry {
    private PortalRegistry() {
    }

    static void track(PortalEntity portal) {
        Map<UUID, PortalEntity> portals = portalsIn(portal.level());
        if (portals != null) {
            portals.put(portal.getUUID(), portal);
        }
    }

    static void untrack(PortalEntity portal) {
        Map<UUID, PortalEntity> portals = portalsIn(portal.level());
        if (portals != null) {
            portals.remove(portal.getUUID(), portal);
        }
    }

    public static boolean hasAny(Level level) {
        Map<UUID, PortalEntity> portals = portalsIn(level);
        return portals != null && !portals.isEmpty();
    }

    public static Collection<PortalEntity> all(Level level) {
        Map<UUID, PortalEntity> portals = portalsIn(level);
        return portals == null ? List.of() : portals.values();
    }

    public static PortalEntity find(Level level, UUID portalId) {
        if (portalId == null) {
            return null;
        }
        Map<UUID, PortalEntity> portals = portalsIn(level);
        if (portals == null) {
            return null;
        }
        PortalEntity portal = portals.get(portalId);
        return portal != null && portal.isAlive() ? portal : null;
    }

    public static List<PortalEntity> near(Level level, AABB bounds) {
        Map<UUID, PortalEntity> portals = portalsIn(level);
        if (portals == null || portals.isEmpty()) {
            return List.of();
        }
        List<PortalEntity> nearby = null;
        for (PortalEntity portal : portals.values()) {
            if (portal.isAlive() && portal.getPortalInsides().intersects(bounds)) {
                if (nearby == null) {
                    nearby = new ArrayList<>(2);
                }
                nearby.add(portal);
            }
        }
        return nearby == null ? List.of() : nearby;
    }

    private static Map<UUID, PortalEntity> portalsIn(Level level) {
        return level == null ? null : ((PortalLevelAccess) level).anthology$portals();
    }
}
