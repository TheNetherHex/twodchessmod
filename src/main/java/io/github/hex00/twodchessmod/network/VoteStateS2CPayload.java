package io.github.hex00.twodchessmod.network;

import com.github.bhlangonijr.chesslib.Side;
import io.github.hex00.twodchessmod.TwoDChessMod;
import io.github.hex00.twodchessmod.chess.TimeControl;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

public record VoteStateS2CPayload(
        UUID opponentUuid,
        String opponentName,
        long remainingMs,
        TimeControl myTime,
        Side mySide,
        boolean myReady,
        TimeControl opponentTime,
        Side opponentSide,
        boolean opponentReady
) implements CustomPacketPayload {
    public static final Type<VoteStateS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("vote_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoteStateS2CPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUUID(p.opponentUuid);
                        buf.writeUtf(p.opponentName);
                        buf.writeLong(p.remainingMs);
                        writeTime(buf, p.myTime);
                        writeSide(buf, p.mySide);
                        buf.writeBoolean(p.myReady);
                        writeTime(buf, p.opponentTime);
                        writeSide(buf, p.opponentSide);
                        buf.writeBoolean(p.opponentReady);
                    },
                    buf -> new VoteStateS2CPayload(
                            buf.readUUID(),
                            buf.readUtf(),
                            buf.readLong(),
                            readTime(buf),
                            readSide(buf),
                            buf.readBoolean(),
                            readTime(buf),
                            readSide(buf),
                            buf.readBoolean()
                    )
            );

    private static void writeTime(RegistryFriendlyByteBuf buf, TimeControl tc) {
        buf.writeBoolean(tc != null);
        if (tc != null) {
            buf.writeUtf(tc.getId());
        }
    }

    private static TimeControl readTime(RegistryFriendlyByteBuf buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        TimeControl parsed = TimeControl.fromId(buf.readUtf());
        return parsed.isTimed() ? parsed : null;
    }

    private static void writeSide(RegistryFriendlyByteBuf buf, Side side) {
        buf.writeBoolean(side != null);
        if (side != null) {
            buf.writeBoolean(side == Side.WHITE);
        }
    }

    private static Side readSide(RegistryFriendlyByteBuf buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        return buf.readBoolean() ? Side.WHITE : Side.BLACK;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}