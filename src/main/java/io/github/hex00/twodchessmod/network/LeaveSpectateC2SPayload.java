package io.github.hex00.twodchessmod.network;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record LeaveSpectateC2SPayload() implements CustomPacketPayload {
    public static final Type<LeaveSpectateC2SPayload> TYPE =
            new Type<>(TwoDChessMod.id("leave_spectate"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LeaveSpectateC2SPayload> CODEC =
            StreamCodec.unit(new LeaveSpectateC2SPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}