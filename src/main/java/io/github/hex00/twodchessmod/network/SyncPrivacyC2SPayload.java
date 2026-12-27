package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

public record SyncPrivacyC2SPayload(
        boolean whitelistMode,
        List<String> ignoredPlayers,
        List<String> whitelistPlayers
) implements CustomPacketPayload {
    public static final Type<SyncPrivacyC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("sync_privacy"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncPrivacyC2SPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeBoolean(p.whitelistMode);
                        buf.writeVarInt(p.ignoredPlayers.size());
                        for (String s : p.ignoredPlayers) {
                            buf.writeUtf(s);
                        }
                        buf.writeVarInt(p.whitelistPlayers.size());
                        for (String s : p.whitelistPlayers) {
                            buf.writeUtf(s);
                        }
                    },
                    buf -> {
                        boolean wl = buf.readBoolean();
                        int igCount = Math.min(512, buf.readVarInt());
                        List<String> ig = new ArrayList<>(igCount);
                        for (int i = 0; i < igCount; i++) {
                            ig.add(buf.readUtf());
                        }
                        int wlCount = Math.min(512, buf.readVarInt());
                        List<String> wList = new ArrayList<>(wlCount);
                        for (int i = 0; i < wlCount; i++) {
                            wList.add(buf.readUtf());
                        }
                        return new SyncPrivacyC2SPayload(wl, ig, wList);
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}