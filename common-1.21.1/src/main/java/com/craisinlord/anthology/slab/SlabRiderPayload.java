package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.Anthology;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public record SlabRiderPayload(int slabId, int riderId, Vec3 offset) implements CustomPacketPayload {
    public static final Type<SlabRiderPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Anthology.MODID, "slab_rider"));
    public static final StreamCodec<ByteBuf, SlabRiderPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeInt(payload.slabId);
                buffer.writeInt(payload.riderId);
                buffer.writeDouble(payload.offset.x);
                buffer.writeDouble(payload.offset.y);
                buffer.writeDouble(payload.offset.z);
            },
            buffer -> new SlabRiderPayload(buffer.readInt(), buffer.readInt(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()))
    );

    @Override
    public Type<SlabRiderPayload> type() {
        return TYPE;
    }
}
