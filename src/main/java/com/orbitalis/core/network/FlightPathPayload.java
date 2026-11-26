package com.orbitalis.core.network;

import com.orbitalis.Orbitalis;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Serveur → équipage, au décollage puis de temps en temps : la trajectoire idéale de la montée, que le pilote suit quand
 * il tient lui-même la fusée (voir {@code FlightCorridor}). Ce sont les positions de la capsule, un point tous les
 * {@code stride} ticks, par rapport à {@code origin} (sa place au décollage), en blocs.
 */
public record FlightPathPayload(BlockPos table, double originX, double originY, double originZ, int stride, float[] path)
        implements CustomPacketPayload {
    public static final Type<FlightPathPayload> TYPE = new Type<>(Orbitalis.id("flight_path"));

    public static final StreamCodec<ByteBuf, FlightPathPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                BlockPos.STREAM_CODEC.encode(buffer, payload.table());
                buffer.writeDouble(payload.originX());
                buffer.writeDouble(payload.originY());
                buffer.writeDouble(payload.originZ());
                ByteBufCodecs.VAR_INT.encode(buffer, payload.stride());
                ByteBufCodecs.VAR_INT.encode(buffer, payload.path().length);
                for (float value : payload.path()) {
                    buffer.writeFloat(value);
                }
            },
            buffer -> {
                BlockPos table = BlockPos.STREAM_CODEC.decode(buffer);
                double x = buffer.readDouble();
                double y = buffer.readDouble();
                double z = buffer.readDouble();
                int stride = ByteBufCodecs.VAR_INT.decode(buffer);
                int length = Math.min(ByteBufCodecs.VAR_INT.decode(buffer), 30_000);
                float[] path = new float[length];
                for (int k = 0; k < length; k++) {
                    path[k] = buffer.readFloat();
                }
                return new FlightPathPayload(table, x, y, z, stride, path);
            });

    @Override
    public Type<FlightPathPayload> type() {
        return TYPE;
    }
}
