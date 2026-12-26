package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessInviteC2SPayload(String targetName, String timeControlId) implements CustomPacketPayload {
    public static final Type<ChessInviteC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_invite"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessInviteC2SPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ChessInviteC2SPayload::targetName,
                    ByteBufCodecs.STRING_UTF8, ChessInviteC2SPayload::timeControlId,
                    ChessInviteC2SPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}