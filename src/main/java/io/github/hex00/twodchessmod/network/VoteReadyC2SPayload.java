package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record VoteReadyC2SPayload() implements CustomPacketPayload {
    public static final Type<VoteReadyC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("vote_ready"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoteReadyC2SPayload> CODEC =
            StreamCodec.unit(new VoteReadyC2SPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}