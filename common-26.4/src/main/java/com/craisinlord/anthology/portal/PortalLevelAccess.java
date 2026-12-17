package com.craisinlord.anthology.portal;

import java.util.Map;
import java.util.UUID;

public interface PortalLevelAccess {
    Map<UUID, PortalEntity> anthology$portals();
}
