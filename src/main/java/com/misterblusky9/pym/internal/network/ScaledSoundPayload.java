package com.misterblusky9.pym.internal.network;

import com.misterblusky9.pym.internal.PymMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;

public record ScaledSoundPayload(double scale, ClientboundSoundPacket packet) implements CustomPacketPayload {
    public static final Type<ScaledSoundPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PymMod.MOD_ID, "scaled_sound")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, ScaledSoundPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.DOUBLE, ScaledSoundPayload::scale,
                    ClientboundSoundPacket.STREAM_CODEC, ScaledSoundPayload::packet,
                    ScaledSoundPayload::new
            );

    @Override
    public Type<ScaledSoundPayload> type() {
        return TYPE;
    }
}
