package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessErrorS2CPayload(
        String translationKey,
        String fallbackMessage,
        String arg,
        boolean resyncFen,
        String fen
) implements CustomPacketPayload {
    public static final Type<ChessErrorS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_error"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessErrorS2CPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ChessErrorS2CPayload::translationKey,
                    ByteBufCodecs.STRING_UTF8, ChessErrorS2CPayload::fallbackMessage,
                    ByteBufCodecs.STRING_UTF8, ChessErrorS2CPayload::arg,
                    ByteBufCodecs.BOOL, ChessErrorS2CPayload::resyncFen,
                    ByteBufCodecs.STRING_UTF8, ChessErrorS2CPayload::fen,
                    ChessErrorS2CPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}