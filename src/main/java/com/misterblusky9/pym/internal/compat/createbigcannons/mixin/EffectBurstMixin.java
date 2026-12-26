package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.compat.createbigcannons.EffectSeed;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.effects.particles.impacts.DebrisMatterParticle;
import rbasamoyai.createbigcannons.effects.particles.impacts.DebrisSmokeBurstParticle;
import rbasamoyai.createbigcannons.effects.particles.impacts.SparkBurstParticle;
import rbasamoyai.createbigcannons.effects.particles.impacts.SplinterBurstParticle;
import rbasamoyai.createbigcannons.effects.particles.splashes.ProjectileSplashParticle;

@Mixin(value = {
        DebrisMatterParticle.class,
        DebrisSmokeBurstParticle.class,
        SparkBurstParticle.class,
        SplinterBurstParticle.class,
        ProjectileSplashParticle.class
}, remap = false)
public abstract class EffectBurstMixin {
    @Unique
    private boolean pym$restored;

    @WrapMethod(method = "tick")
    private void pym$tickAtFireScale(Operation<Void> original) {
        if (!this.pym$restored) {
            this.pym$restored = true;
            EffectSeed.restoreVelocity((Particle) (Object) this);
        }
        EffectSeed.tick(this, original::call);
    }

    @WrapOperation(method = "tick", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V"))
    private void pym$forcedPuff(
            ClientLevel level, ParticleOptions options, boolean always,
            double x, double y, double z, double dx, double dy, double dz, Operation<Void> original
    ) {
        Vec3 at = EffectSeed.offset(this, x, y, z);
        original.call(level, options, always, at.x, at.y, at.z, dx, dy, dz);
    }

    @WrapOperation(method = "tick", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void pym$puff(
            ClientLevel level, ParticleOptions options,
            double x, double y, double z, double dx, double dy, double dz, Operation<Void> original
    ) {
        Vec3 at = EffectSeed.offset(this, x, y, z);
        original.call(level, options, at.x, at.y, at.z, dx, dy, dz);
    }
}
