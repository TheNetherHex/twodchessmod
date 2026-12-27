package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

public record ChessInviteReceivedS2CPayload(
        UUID inviterUuid,
        String inviterName,
        long ttlMs
) implements CustomPacketPayload {
    public static final Type<ChessInviteReceivedS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_invite_received"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessInviteReceivedS2CPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUUID(p.inviterUuid);
                        buf.writeUtf(p.inviterName);
                        buf.writeLong(p.ttlMs);
                    },
                    buf -> new ChessInviteReceivedS2CPayload(
                            buf.readUUID(),
                            buf.readUtf(),
                            buf.readLong()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}