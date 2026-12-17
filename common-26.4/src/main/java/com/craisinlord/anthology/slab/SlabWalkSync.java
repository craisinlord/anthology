package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.network.AnthologyNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class SlabWalkSync {
    private SlabWalkSync() {
    }

    public static void register() {
        AnthologyNetwork.registerServerbound(SlabWalkPayload.TYPE, SlabWalkPayload.STREAM_CODEC, SlabWalkSync::handleWalk);
        AnthologyNetwork.registerClientbound(SlabRiderPayload.TYPE, SlabRiderPayload.STREAM_CODEC, SlabWalkSync::handleRider);
    }

    private static void handleWalk(SlabWalkPayload payload, ServerPlayer player) {
        if (player.getVehicle() instanceof TurningSlabEntity slab && slab.getId() == payload.slabId()) {
            slab.acceptWalk(player, payload.offset(), payload.jumped());
        }
    }

    private static void handleRider(SlabRiderPayload payload, Player player) {
        if (payload.riderId() != player.getId() && player.level().getEntity(payload.slabId()) instanceof TurningSlabEntity slab) {
            slab.followRider(player.level().getEntity(payload.riderId()), payload.offset());
        }
    }
}
