package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessMoveC2SPayload(String uciMove) implements CustomPacketPayload {
    public static final Type<ChessMoveC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_move"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessMoveC2SPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ChessMoveC2SPayload::uciMove,
                    ChessMoveC2SPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}