package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.compat.createbigcannons.EffectSeed;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.effects.particles.explosions.FlakCloudParticle;
import rbasamoyai.createbigcannons.effects.particles.explosions.ShellExplosionCloudParticle;
import rbasamoyai.createbigcannons.effects.particles.explosions.ShrapnelCloudParticle;
import rbasamoyai.createbigcannons.effects.particles.plumes.AutocannonPlumeParticle;
import rbasamoyai.createbigcannons.effects.particles.plumes.BigCannonPlumeParticle;
import rbasamoyai.createbigcannons.effects.particles.plumes.DropMortarPlumeParticle;
import rbasamoyai.createbigcannons.effects.particles.smoke.QuickFiringBreechSmokeParticle;
import rbasamoyai.createbigcannons.munitions.big_cannon.fluid_shell.FluidBlobParticle;

@Mixin(value = {
        BigCannonPlumeParticle.class,
        AutocannonPlumeParticle.class,
        DropMortarPlumeParticle.class,
        ShellExplosionCloudParticle.class,
        FlakCloudParticle.class,
        ShrapnelCloudParticle.class,
        FluidBlobParticle.class,
        QuickFiringBreechSmokeParticle.class
}, remap = false)
public abstract class EffectCloudMixin {
    @WrapMethod(method = "tick")
    private void pym$tickAtFireScale(Operation<Void> original) {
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
