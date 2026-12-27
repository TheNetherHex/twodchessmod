package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ChessSpectateStartS2CPayload(
        String whiteName,
        UUID whiteUuid,
        String blackName,
        UUID blackUuid,
        String fen,
        String lastFrom,
        String lastTo,
        List<String> moveHistory,
        List<String> sanHistory,
        long whiteTimeMs,
        long blackTimeMs,
        long incrementMs,
        long lastMoveServerTimestamp,
        String timeControlId
) implements CustomPacketPayload {
    public static final Type<ChessSpectateStartS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_spectate_start"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessSpectateStartS2CPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUtf(p.whiteName);
                        buf.writeUUID(p.whiteUuid);
                        buf.writeUtf(p.blackName);
                        buf.writeUUID(p.blackUuid);
                        buf.writeUtf(p.fen);
                        buf.writeUtf(p.lastFrom);
                        buf.writeUtf(p.lastTo);
                        buf.writeVarInt(p.moveHistory.size());
                        for (String m : p.moveHistory) {
                            buf.writeUtf(m);
                        }
                        buf.writeVarInt(p.sanHistory.size());
                        for (String s : p.sanHistory) {
                            buf.writeUtf(s);
                        }
                        buf.writeLong(p.whiteTimeMs);
                        buf.writeLong(p.blackTimeMs);
                        buf.writeLong(p.incrementMs);
                        buf.writeLong(p.lastMoveServerTimestamp);
                        buf.writeUtf(p.timeControlId);
                    },
                    buf -> {
                        String whiteName = buf.readUtf();
                        UUID whiteUuid = buf.readUUID();
                        String blackName = buf.readUtf();
                        UUID blackUuid = buf.readUUID();
                        String fen = buf.readUtf();
                        String lastFrom = buf.readUtf();
                        String lastTo = buf.readUtf();
                        int mhSize = buf.readVarInt();
                        List<String> mh = new ArrayList<>(mhSize);
                        for (int i = 0; i < mhSize; i++) {
                            mh.add(buf.readUtf());
                        }
                        int shSize = buf.readVarInt();
                        List<String> sh = new ArrayList<>(shSize);
                        for (int i = 0; i < shSize; i++) {
                            sh.add(buf.readUtf());
                        }
                        long wt = buf.readLong();
                        long bt = buf.readLong();
                        long inc = buf.readLong();
                        long ts = buf.readLong();
                        String writeUtf = buf.readUtf();
                        return new ChessSpectateStartS2CPayload(
                                whiteName, whiteUuid, blackName, blackUuid,
                                fen, lastFrom, lastTo, mh, sh, wt, bt, inc, ts, writeUtf
                        );
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}