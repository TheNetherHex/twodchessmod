package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessDrawResponseC2SPayload(boolean accept) implements CustomPacketPayload {
    public static final Type<ChessDrawResponseC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_draw_response"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessDrawResponseC2SPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, ChessDrawResponseC2SPayload::accept,
                    ChessDrawResponseC2SPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}