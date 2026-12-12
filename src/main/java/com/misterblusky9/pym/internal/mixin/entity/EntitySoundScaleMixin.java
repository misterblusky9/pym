package com.misterblusky9.pym.internal.mixin.entity;

import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.network.ScaledSoundPayload;
import com.misterblusky9.pym.internal.sound.SoundEmitters;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ServerLevel.class)
public abstract class EntitySoundScaleMixin {
    @ModifyArg(
            method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"),
            index = 6)
    private Packet<?> pym$soundAtEmitterScale(
            Player except, double x, double y, double z, double range, ResourceKey<Level> dimension, Packet<?> packet
    ) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (!(packet instanceof ClientboundSoundPacket sound) || !level.getServer().isSameThread()) return packet;
        Entity emitter = SoundEmitters.at(level, x, y, z, sound.getSource());
        if (emitter == null) return packet;
        double scale = Pym.entities().scaleOf(emitter);
        if (!ScaleBounds.isValid(scale) || ScaleBounds.same(scale, ScaleBounds.FULL)) return packet;
        return new ClientboundCustomPayloadPacket(new ScaledSoundPayload(scale, sound));
    }
}
