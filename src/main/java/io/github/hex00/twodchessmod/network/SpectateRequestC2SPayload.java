package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record SpectateRequestC2SPayload(String targetName) implements CustomPacketPayload {
    public static final Type<SpectateRequestC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("spectate_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SpectateRequestC2SPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, SpectateRequestC2SPayload::targetName,
                    SpectateRequestC2SPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}