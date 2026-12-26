package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record PlayerListSyncS2CPayload(List<PlayerEntry> players) implements CustomPacketPayload {
    public enum ChessStatus {
        LOBBY,
        IN_GAME
    }

    public record PlayerEntry(
            UUID uuid,
            String name,
            boolean hasMod,
            ChessStatus status,
            String opponentName,
            UUID opponentUuid
    ) {
    }

    public static final Type<PlayerListSyncS2CPayload> TYPE =
            new Type<>(TwoDChessMod.id("player_list_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerListSyncS2CPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeVarInt(p.players.size());
                        for (PlayerEntry e : p.players) {
                            buf.writeUUID(e.uuid());
                            buf.writeUtf(e.name());
                            buf.writeBoolean(e.hasMod());
                            buf.writeByte(e.status().ordinal());
                            buf.writeUtf(e.opponentName());
                            buf.writeUUID(e.opponentUuid());
                        }
                    },
                    buf -> {
                        int count = buf.readVarInt();
                        List<PlayerEntry> list = new ArrayList<>(count);
                        ChessStatus[] statuses = ChessStatus.values();
                        for (int i = 0; i < count; i++) {
                            UUID uuid = buf.readUUID();
                            String name = buf.readUtf();
                            boolean hasMod = buf.readBoolean();
                            int ord = buf.readByte();
                            ChessStatus status = (ord >= 0 && ord < statuses.length) ? statuses[ord] : ChessStatus.LOBBY;
                            String oppName = buf.readUtf();
                            UUID oppUuid = buf.readUUID();
                            list.add(new PlayerEntry(uuid, name, hasMod, status, oppName, oppUuid));
                        }
                        return new PlayerListSyncS2CPayload(list);
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}