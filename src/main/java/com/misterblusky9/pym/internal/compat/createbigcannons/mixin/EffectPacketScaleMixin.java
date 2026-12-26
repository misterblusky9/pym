package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.network.EffectScalePayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rbasamoyai.createbigcannons.multiloader.NetworkPlatform;
import rbasamoyai.createbigcannons.network.RootPacket;

@Mixin(value = NetworkPlatform.class, remap = false)
public abstract class EffectPacketScaleMixin {
    @Inject(method = "sendToClientPlayer", at = @At("HEAD"))
    private static void pym$scaleForPlayer(RootPacket packet, ServerPlayer player, CallbackInfo ci) {
        EffectScalePayload marker = FireScale.marker(packet, FireScale.current());
        if (marker != null) PacketDistributor.sendToPlayer(player, marker);
    }

    @Inject(method = "sendToClientTracking", at = @At("HEAD"))
    private static void pym$scaleForTracking(RootPacket packet, Entity tracked, CallbackInfo ci) {
        EffectScalePayload marker = FireScale.marker(packet, FireScale.current());
        if (marker != null) PacketDistributor.sendToPlayersTrackingEntity(tracked, marker);
    }
}
