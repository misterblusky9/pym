package com.misterblusky9.pym.internal.compat.createbigcannons;


import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.compat.createbigcannons.mixin.CannonProjectileAccessor;
import com.misterblusky9.pym.internal.entity.EntityScaleTracker;
import com.misterblusky9.pym.internal.network.EffectScalePayload;
import com.misterblusky9.pym.internal.network.ScaledParticlesPayload;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import rbasamoyai.createbigcannons.effects.particles.explosions.CannonBlastWaveEffectParticleData;
import rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile;
import rbasamoyai.createbigcannons.munitions.big_cannon.smoke_shell.SmokeEmitterEntity;
import rbasamoyai.createbigcannons.munitions.fragment_burst.CBCProjectileBurst;
import rbasamoyai.createbigcannons.network.ClientboundCBCExplodePacket;
import rbasamoyai.createbigcannons.network.ClientboundFluidExplodePacket;
import rbasamoyai.createbigcannons.network.ClientboundPlayBlockHitEffectPacket;
import rbasamoyai.createbigcannons.network.RootPacket;

public final class FireScale {
    private static final double SPEED_EXPONENT = -0.25D;
    private static final double POWER_EXPONENT = 0.5D;
    private static final double PARTICLE_RANGE = 512.0D;

    private static final ThreadLocal<Double> CURRENT = ThreadLocal.withInitial(() -> 1.0D);

    public static boolean shrunk(double scale) {
        return ScaleBounds.isValid(scale) && scale < 1.0D - ScaleBounds.EPSILON;
    }

    public static double current() {
        return CURRENT.get();
    }

    public static void within(double scale, Runnable action) {
        double outer = CURRENT.get();
        CURRENT.set(shrunk(scale) ? scale : 1.0D);
        try {
            action.run();
        } finally {
            CURRENT.set(outer);
        }
    }

    public static double of(Entity entity) {
        double scale = EntityScaleTracker.factor(entity);
        return shrunk(scale) ? scale : 1.0D;
    }

    public static double of(SubLevel subLevel) {
        if (subLevel == null || subLevel.isRemoved()) return 1.0D;
        double scale = subLevel.logicalPose().scale().x();
        return shrunk(scale) ? scale : 1.0D;
    }

    public static double at(Level level, Vec3 position) {
        return of(Sable.HELPER.getContaining(level, position));
    }

    public static double launchSpeed(double scale) {
        return Math.pow(scale, SPEED_EXPONENT);
    }

    public static double power(double scale) {
        return Math.pow(scale, POWER_EXPONENT);
    }

    public static double mass(double scale) {
        return power(scale) / launchSpeed(scale);
    }

    public static boolean scales(Entity entity) {
        return entity instanceof AbstractCannonProjectile
                || entity instanceof CBCProjectileBurst
                || entity instanceof SmokeEmitterEntity;
    }

    public static void fire(AbstractCannonProjectile shell, double scale) {
        EntityScaleTracker.multiply(shell, scale, 0);
        shell.setProjectileMass((float) (shell.getProjectileMass() * mass(scale)));
        CannonProjectileAccessor access = (CannonProjectileAccessor) shell;
        access.pym$setDamage((float) (access.pym$getDamage() * power(scale)));
    }

    public static void inherit(Entity spawned) {
        double scale = current();
        if (!shrunk(scale)) return;
        if (spawned instanceof SmokeEmitterEntity smoke) {
            smoke.setSize((float) (smoke.getMeanSize() * scale));
            EntityScaleTracker.multiply(smoke, scale, 0);
        } else if (spawned instanceof CBCProjectileBurst) {
            EntityScaleTracker.multiply(spawned, scale, 0);
        }
    }

    public static EffectScalePayload marker(RootPacket packet, double scale) {
        if (!shrunk(scale)) return null;
        if (packet instanceof ClientboundCBCExplodePacket blast) {
            return new EffectScalePayload(blast.x(), blast.y(), blast.z(), scale);
        }
        if (packet instanceof ClientboundFluidExplodePacket blast) {
            return new EffectScalePayload(blast.x(), blast.y(), blast.z(), scale);
        }
        if (packet instanceof ClientboundPlayBlockHitEffectPacket hit) {
            return new EffectScalePayload(hit.x(), hit.y(), hit.z(), scale);
        }
        return null;
    }

    public static ClientboundLevelParticlesPacket inHand(ClientboundLevelParticlesPacket packet, double scale) {
        if (!shrunk(scale) || !(packet.getParticle() instanceof CannonBlastWaveEffectParticleData blast)) return packet;
        return new ClientboundLevelParticlesPacket(
                new CannonBlastWaveEffectParticleData(blast.blastRadius() / scale, blast.soundEvent(), blast.soundSource(),
                        blast.volume(), blast.pitch(), blast.airAbsorption(), (float) (blast.power() * power(scale) / scale)),
                packet.isOverrideLimiter(), packet.getX(), packet.getY(), packet.getZ(),
                packet.getXDist(), packet.getYDist(), packet.getZDist(), packet.getMaxSpeed(), packet.getCount());
    }

    public static boolean sendParticles(
            ServerPlayer player, double scale, ParticleOptions options,
            double x, double y, double z, int count,
            double dx, double dy, double dz, double speed
    ) {
        if (!player.blockPosition().closerToCenterThan(new Vec3(x, y, z), PARTICLE_RANGE)) return false;
        double spread = count == 0 ? 1.0D : scale;
        PacketDistributor.sendToPlayer(player, new ScaledParticlesPayload(scale, new ClientboundLevelParticlesPacket(
                options, true, x, y, z,
                (float) (dx * spread), (float) (dy * spread), (float) (dz * spread),
                (float) speed, count)));
        return true;
    }

    private FireScale() {}
}
