package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RequestPlayerListC2SPayload() implements CustomPacketPayload {
    public static final Type<RequestPlayerListC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("request_player_list"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestPlayerListC2SPayload> CODEC =
            StreamCodec.unit(new RequestPlayerListC2SPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}