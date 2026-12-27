package io.github.hex00.twodchessmod.network;

import com.github.bhlangonijr.chesslib.Side;
import io.github.hex00.twodchessmod.TwoDChessMod;
import io.github.hex00.twodchessmod.chess.TimeControl;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record VoteSelectC2SPayload(TimeControl timeControl, Side side) implements CustomPacketPayload {
    public static final Type<VoteSelectC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("vote_select"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoteSelectC2SPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeBoolean(p.timeControl != null);
                        if (p.timeControl != null) {
                            buf.writeUtf(p.timeControl.getId());
                        }
                        buf.writeBoolean(p.side != null);
                        if (p.side != null) {
                            buf.writeBoolean(p.side == Side.WHITE);
                        }
                    },
                    buf -> {
                        TimeControl tc = null;
                        if (buf.readBoolean()) {
                            TimeControl parsed = TimeControl.fromId(buf.readUtf());
                            if (parsed.isTimed()) {
                                tc = parsed;
                            }
                        }
                        Side s = null;
                        if (buf.readBoolean()) {
                            s = buf.readBoolean() ? Side.WHITE : Side.BLACK;
                        }
                        return new VoteSelectC2SPayload(tc, s);
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}