package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessResignC2SPayload() implements CustomPacketPayload {
    public static final Type<ChessResignC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_resign"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessResignC2SPayload> CODEC =
            StreamCodec.unit(new ChessResignC2SPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}