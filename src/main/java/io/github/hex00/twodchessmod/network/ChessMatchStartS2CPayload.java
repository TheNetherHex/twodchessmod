package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessMatchStartS2CPayload(
        String opponentName,
        boolean whiteSide,
        String fen,
        long whiteTimeMs,
        long blackTimeMs,
        long incrementMs,
        long lastMoveServerTimestamp,
        String timeControlId
) implements CustomPacketPayload {
    public static final Type<ChessMatchStartS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_match_start"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessMatchStartS2CPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUtf(p.opponentName);
                        buf.writeBoolean(p.whiteSide);
                        buf.writeUtf(p.fen);
                        buf.writeLong(p.whiteTimeMs);
                        buf.writeLong(p.blackTimeMs);
                        buf.writeLong(p.incrementMs);
                        buf.writeLong(p.lastMoveServerTimestamp);
                        buf.writeUtf(p.timeControlId);
                    },
                    buf -> new ChessMatchStartS2CPayload(
                            buf.readUtf(),
                            buf.readBoolean(),
                            buf.readUtf(),
                            buf.readLong(),
                            buf.readLong(),
                            buf.readLong(),
                            buf.readLong(),
                            buf.readUtf()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}