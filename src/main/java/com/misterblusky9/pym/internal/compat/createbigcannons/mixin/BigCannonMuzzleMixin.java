package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.api.Hosted;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.network.ScaledParticlesPayload;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.cannon_control.contraption.AbstractMountedCannonContraption;
import rbasamoyai.createbigcannons.cannon_control.contraption.MountedBigCannonContraption;

@Mixin(value = MountedBigCannonContraption.class, remap = false)
public abstract class BigCannonMuzzleMixin {
    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/particles/ParticleOptions;ZDDDIDDDD)Z"))
    private boolean pym$plumeAtCraftScale(
            ServerLevel level, ServerPlayer player, ParticleOptions options, boolean far,
            double x, double y, double z, int count, double dx, double dy, double dz, double speed,
            Operation<Boolean> original
    ) {
        double scale = pym$scale();
        if (!FireScale.shrunk(scale)) {
            return original.call(level, player, options, far, x, y, z, count, dx, dy, dz, speed);
        }
        Vec3 direction = new Vec3(dx, dy, dz).normalize();
        return FireScale.sendParticles(player, scale, options, x, y, z, count,
                direction.x, direction.y, direction.z, speed);
    }

    @WrapOperation(method = "fireShot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void pym$blastWaveAtCraftScale(
            ServerGamePacketListenerImpl connection, Packet<?> packet, Operation<Void> original
    ) {
        double scale = pym$scale();
        if (FireScale.shrunk(scale) && packet instanceof ClientboundLevelParticlesPacket particles) {
            if (pym$carries(connection.player)) particles = FireScale.inHand(particles, scale);
            original.call(connection, new ClientboundCustomPayloadPacket(new ScaledParticlesPayload(scale, particles)));
            return;
        }
        original.call(connection, packet);
    }

    @Unique
    private boolean pym$carries(ServerPlayer player) {
        var cannon = ((AbstractMountedCannonContraption) (Object) this).entity;
        return cannon != null && Hosted.wornBy(Sable.HELPER.getContaining(cannon.level(), cannon.position()), player);
    }

    @Unique
    private double pym$scale() {
        var cannon = ((AbstractMountedCannonContraption) (Object) this).entity;
        return cannon == null ? 1.0D : FireScale.at(cannon.level(), cannon.position());
    }
}
