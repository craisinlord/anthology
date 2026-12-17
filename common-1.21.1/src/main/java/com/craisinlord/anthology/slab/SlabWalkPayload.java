package com.craisinlord.anthology.slab;

import com.craisinlord.anthology.Anthology;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public record SlabWalkPayload(int slabId, Vec3 offset, boolean jumped) implements CustomPacketPayload {
    public static final Type<SlabWalkPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Anthology.MODID, "slab_walk"));
    public static final StreamCodec<ByteBuf, SlabWalkPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeInt(payload.slabId);
                buffer.writeDouble(payload.offset.x);
                buffer.writeDouble(payload.offset.y);
                buffer.writeDouble(payload.offset.z);
                buffer.writeBoolean(payload.jumped);
            },
            buffer -> new SlabWalkPayload(buffer.readInt(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readBoolean())
    );

    @Override
    public Type<SlabWalkPayload> type() {
        return TYPE;
    }
}
