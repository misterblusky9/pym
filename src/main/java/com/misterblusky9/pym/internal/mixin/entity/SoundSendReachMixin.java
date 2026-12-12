package com.misterblusky9.pym.internal.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.sound.SoundReach;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ServerLevel.class)
public abstract class SoundSendReachMixin {
    @ModifyArg(
            method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"),
            index = 4)
    private double pym$sendFurtherFromPosition(
            Player except, double x, double y, double z, double range, ResourceKey<Level> dimension, Packet<?> packet,
            @Local(argsOnly = true) SoundSource source
    ) {
        return pym$onThread() ? range * SoundReach.sentFrom((ServerLevel) (Object) this, x, y, z, source) : range;
    }

    @ModifyArg(
            method = "levelEvent(Lnet/minecraft/world/entity/player/Player;ILnet/minecraft/core/BlockPos;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"),
            index = 4)
    private double pym$sendFurtherFromBlock(
            Player except, double x, double y, double z, double range, ResourceKey<Level> dimension, Packet<?> packet
    ) {
        return pym$onThread() ? range * SoundReach.sentFrom((ServerLevel) (Object) this, x, y, z, null) : range;
    }

    @ModifyExpressionValue(
            method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/sounds/SoundEvent;getRange(F)F"))
    private float pym$sendFurtherFromEntity(float range, @Local(argsOnly = true, ordinal = 0) Entity entity) {
        return pym$onThread() ? (float) (range * SoundReach.sentFrom(entity)) : range;
    }

    @ModifyExpressionValue(
            method = "explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/Holder;)Lnet/minecraft/world/level/Explosion;",
            at = @At(value = "CONSTANT", args = "doubleValue=4096.0"))
    private double pym$sendFurtherFromExplosion(double rangeSquared, @Local(argsOnly = true) Entity source) {
        if (!pym$onThread()) return rangeSquared;
        double reach = SoundReach.sentFrom(source);
        return rangeSquared * reach * reach;
    }

    @Unique
    private boolean pym$onThread() {
        return ((ServerLevel) (Object) this).getServer().isSameThread();
    }
}
