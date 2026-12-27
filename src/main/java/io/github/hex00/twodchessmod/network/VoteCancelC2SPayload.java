package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record VoteCancelC2SPayload() implements CustomPacketPayload {
    public static final Type<VoteCancelC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("vote_cancel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VoteCancelC2SPayload> CODEC =
            StreamCodec.unit(new VoteCancelC2SPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}