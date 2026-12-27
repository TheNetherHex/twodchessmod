package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

public record ChessInviteRemovedS2CPayload(
        UUID inviterUuid,
        boolean clearAll
) implements CustomPacketPayload {
    public static final Type<ChessInviteRemovedS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("chess_invite_removed"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChessInviteRemovedS2CPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUUID(p.inviterUuid);
                        buf.writeBoolean(p.clearAll);
                    },
                    buf -> new ChessInviteRemovedS2CPayload(
                            buf.readUUID(),
                            buf.readBoolean()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}