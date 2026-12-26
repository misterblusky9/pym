package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.network.ScaledSoundPayload;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ServerLevel.class)
public abstract class ShellFireScaleMixin {
    @WrapMethod(method = "tickNonPassenger")
    private void pym$shellTicksAtItsScale(Entity entity, Operation<Void> original) {
        double scale = FireScale.scales(entity) ? FireScale.of(entity) : 1.0D;
        if (!FireScale.shrunk(scale)) {
            original.call(entity);
            return;
        }
        FireScale.within(scale, () -> original.call(entity));
    }

    @WrapMethod(method = "addFreshEntity")
    private boolean pym$inheritFireScale(Entity entity, Operation<Boolean> original) {
        FireScale.inherit(entity);
        return original.call(entity);
    }

    @ModifyArg(
            method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcast(Lnet/minecraft/world/entity/player/Player;DDDDLnet/minecraft/resources/ResourceKey;Lnet/minecraft/network/protocol/Packet;)V"),
            index = 6)
    private Packet<?> pym$soundAtFireScale(Packet<?> packet) {
        double scale = FireScale.current();
        return FireScale.shrunk(scale) && packet instanceof ClientboundSoundPacket sound
                ? new ClientboundCustomPayloadPacket(new ScaledSoundPayload(scale, sound)) : packet;
    }
}
