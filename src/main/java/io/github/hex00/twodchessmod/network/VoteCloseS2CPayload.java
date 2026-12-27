package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record VoteCloseS2CPayload(
        String translationKey,
        String fallbackMessage,
        String arg
) implements CustomPacketPayload {
    public static final Type<VoteCloseS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("vote_close"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoteCloseS2CPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, VoteCloseS2CPayload::translationKey,
                    ByteBufCodecs.STRING_UTF8, VoteCloseS2CPayload::fallbackMessage,
                    ByteBufCodecs.STRING_UTF8, VoteCloseS2CPayload::arg,
                    VoteCloseS2CPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}