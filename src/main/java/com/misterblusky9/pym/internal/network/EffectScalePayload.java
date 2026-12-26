package com.misterblusky9.pym.internal.network;

import com.misterblusky9.pym.internal.PymMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record EffectScalePayload(double x, double y, double z, double scale) implements CustomPacketPayload {
    public static final Type<EffectScalePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PymMod.MOD_ID, "effect_scale")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, EffectScalePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.DOUBLE, EffectScalePayload::x,
                    ByteBufCodecs.DOUBLE, EffectScalePayload::y,
                    ByteBufCodecs.DOUBLE, EffectScalePayload::z,
                    ByteBufCodecs.DOUBLE, EffectScalePayload::scale,
                    EffectScalePayload::new
            );

    @Override
    public Type<EffectScalePayload> type() {
        return TYPE;
    }
}
