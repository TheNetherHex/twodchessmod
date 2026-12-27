package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessIgnoreSyncS2CPayload(String playerName, boolean ignored) implements CustomPacketPayload {
    public static final Type<ChessIgnoreSyncS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_ignore_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessIgnoreSyncS2CPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ChessIgnoreSyncS2CPayload::playerName,
                    ByteBufCodecs.BOOL, ChessIgnoreSyncS2CPayload::ignored,
                    ChessIgnoreSyncS2CPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}