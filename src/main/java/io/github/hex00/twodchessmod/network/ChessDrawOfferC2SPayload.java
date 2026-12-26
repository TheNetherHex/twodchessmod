package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessDrawOfferC2SPayload() implements CustomPacketPayload {
    public static final Type<ChessDrawOfferC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_draw_offer"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessDrawOfferC2SPayload> CODEC =
            StreamCodec.unit(new ChessDrawOfferC2SPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}