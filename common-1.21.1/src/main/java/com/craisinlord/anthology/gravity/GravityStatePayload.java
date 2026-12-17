package com.craisinlord.anthology.gravity;

import com.craisinlord.anthology.Anthology;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public record GravityStatePayload(
        int entityId,
        int directionId,
        int previousDirectionId,
        boolean forced,
        int transitionDuration,
        int transitionRemaining,
        double axisX,
        double axisY,
        double axisZ,
        boolean hasAxis
) implements CustomPacketPayload {
    public static final Type<GravityStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Anthology.MODID, "gravity_state"));
    public static final StreamCodec<ByteBuf, GravityStatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeInt(payload.entityId);
                buffer.writeInt(payload.directionId);
                buffer.writeInt(payload.previousDirectionId);
                buffer.writeBoolean(payload.forced);
                buffer.writeInt(payload.transitionDuration);
                buffer.writeInt(payload.transitionRemaining);
                buffer.writeDouble(payload.axisX);
                buffer.writeDouble(payload.axisY);
                buffer.writeDouble(payload.axisZ);
                buffer.writeBoolean(payload.hasAxis);
            },
            buffer -> new GravityStatePayload(buffer.readInt(), buffer.readInt(), buffer.readInt(), buffer.readBoolean(),
                    buffer.readInt(), buffer.readInt(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readBoolean())
    );

    public GravityStatePayload(int entityId, GravityDirection direction, GravityDirection previousDirection, boolean forced, int transitionDuration, int transitionRemaining) {
        this(entityId, direction.getId(), previousDirection.getId(), forced, transitionDuration, transitionRemaining, 0.0D, 0.0D, 0.0D, false);
    }

    public GravityStatePayload(int entityId, GravityDirection direction, GravityDirection previousDirection, boolean forced, int transitionDuration, int transitionRemaining, Vec3 axis) {
        this(entityId, direction.getId(), previousDirection.getId(), forced, transitionDuration, transitionRemaining,
                axis == null ? 0.0D : axis.x, axis == null ? 0.0D : axis.y, axis == null ? 0.0D : axis.z, axis != null);
    }

    public Vec3 transitionAxis() {
        return this.hasAxis ? new Vec3(this.axisX, this.axisY, this.axisZ) : null;
    }

    public GravityDirection direction() {
        return GravityDirection.byId(this.directionId);
    }

    public GravityDirection previousDirection() {
        return GravityDirection.byId(this.previousDirectionId);
    }

    @Override
    public Type<GravityStatePayload> type() {
        return TYPE;
    }
}
