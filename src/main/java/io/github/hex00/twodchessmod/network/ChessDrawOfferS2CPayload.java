package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessDrawOfferS2CPayload(String senderName) implements CustomPacketPayload {
    public static final Type<ChessDrawOfferS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_draw_offer_s2c"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessDrawOfferS2CPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ChessDrawOfferS2CPayload::senderName,
                    ChessDrawOfferS2CPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}