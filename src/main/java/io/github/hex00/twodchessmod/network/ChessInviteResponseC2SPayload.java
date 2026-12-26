package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessInviteResponseC2SPayload(String inviterName, boolean accept) implements CustomPacketPayload {
    public static final Type<ChessInviteResponseC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_invite_response"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessInviteResponseC2SPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ChessInviteResponseC2SPayload::inviterName,
                    ByteBufCodecs.BOOL, ChessInviteResponseC2SPayload::accept,
                    ChessInviteResponseC2SPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}