package com.orbitalis.core.network;

import com.orbitalis.Orbitalis;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client → serveur, pendant la montée : le pilote tient-il lui-même la fusée, et vers où pousse-t-il son nez.
 * <p>
 * La direction est donnée dans le monde, d'après l'écran du pilote : W pousse le nez vers le haut de l'écran, D vers sa
 * droite, quelle que soit l'orientation du pas de tir ou de la caméra. Nulle, le pilote ne touche à rien : la fusée garde
 * son orientation.
 *
 * @param manual vrai si le pilote tient la fusée ; faux, l'ordinateur de bord suit la trajectoire
 */
public record SteerPayload(boolean manual, float x, float y, float z) implements CustomPacketPayload {
    public static final Type<SteerPayload> TYPE = new Type<>(Orbitalis.id("steer"));

    public static final StreamCodec<ByteBuf, SteerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, SteerPayload::manual,
            ByteBufCodecs.FLOAT, SteerPayload::x,
            ByteBufCodecs.FLOAT, SteerPayload::y,
            ByteBufCodecs.FLOAT, SteerPayload::z,
            SteerPayload::new);

    @Override
    public Type<SteerPayload> type() {
        return TYPE;
    }
}
