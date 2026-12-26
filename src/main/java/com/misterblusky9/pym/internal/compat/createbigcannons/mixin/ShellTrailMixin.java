package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.effects.particles.smoke.TrailSmokeParticleData;
import rbasamoyai.createbigcannons.munitions.autocannon.AbstractAutocannonProjectile;
import rbasamoyai.createbigcannons.munitions.big_cannon.AbstractBigCannonProjectile;

@Mixin(value = {AbstractBigCannonProjectile.class, AbstractAutocannonProjectile.class}, remap = false)
public abstract class ShellTrailMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;ZDDDDDD)V"))
    private void pym$fillThinTrail(
            Level level, ParticleOptions options, boolean always,
            double x, double y, double z, double dx, double dy, double dz, Operation<Void> original
    ) {
        Entity shell = (Entity) (Object) this;
        double scale = level.isClientSide() ? FireScale.of(shell) : 1.0D;
        if (!FireScale.shrunk(scale) || !(options instanceof TrailSmokeParticleData trail)) {
            original.call(level, options, always, x, y, z, dx, dy, dz);
            return;
        }
        int puffs = Math.min(8, (int) Math.ceil(1.0D / scale));
        ParticleOptions thin = new TrailSmokeParticleData(
                Math.max(1, (int) Math.round(trail.lifetime() * Math.sqrt(scale))));
        double step = 0.1D / puffs;
        double sx = (shell.getX() - shell.xOld) * step;
        double sy = (shell.getY() - shell.yOld) * step;
        double sz = (shell.getZ() - shell.zOld) * step;
        for (int i = 0; i < puffs; i++) {
            original.call(level, thin, always, x + sx * i, y + sy * i, z + sz * i, dx, dy, dz);
        }
    }
}
