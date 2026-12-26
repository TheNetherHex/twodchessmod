package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChessMatchUpdateS2CPayload(
        String fen,
        String lastFrom,
        String lastTo,
        String statusCode,
        String winnerSide,
        long whiteTimeMs,
        long blackTimeMs,
        long incrementMs,
        long lastMoveServerTimestamp
) implements CustomPacketPayload {
    public static final Type<ChessMatchUpdateS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_match_update"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessMatchUpdateS2CPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUtf(p.fen);
                        buf.writeUtf(p.lastFrom);
                        buf.writeUtf(p.lastTo);
                        buf.writeUtf(p.statusCode);
                        buf.writeUtf(p.winnerSide);
                        buf.writeLong(p.whiteTimeMs);
                        buf.writeLong(p.blackTimeMs);
                        buf.writeLong(p.incrementMs);
                        buf.writeLong(p.lastMoveServerTimestamp);
                    },
                    buf -> new ChessMatchUpdateS2CPayload(
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readLong(),
                            buf.readLong(),
                            buf.readLong(),
                            buf.readLong()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}