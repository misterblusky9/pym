package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.client.ParticleEmitterSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.effects.particles.explosions.BlastWaveEffectParticle;

@Mixin(value = {
        BlastWaveEffectParticle.CannonBlastProvider.class,
        BlastWaveEffectParticle.ShellBlastProvider.class
}, remap = false)
public abstract class BlastWaveScaleMixin {
    @WrapOperation(method = "*", at = @At(value = "NEW",
            target = "rbasamoyai/createbigcannons/effects/particles/explosions/BlastWaveEffectParticle"))
    private BlastWaveEffectParticle pym$shakeAtFireScale(
            ClientLevel level, double x, double y, double z, double radius, SoundEvent sound, SoundSource source,
            float volume, float pitch, float absorption, float shakePower, float shakeLimit,
            Operation<BlastWaveEffectParticle> original
    ) {
        double scale = ParticleEmitterSource.currentScale();
        if (!FireScale.shrunk(scale)) scale = 1.0D;
        return original.call(level, x, y, z, radius * scale, sound, source, volume, pitch, absorption,
                (float) (shakePower * scale), shakeLimit);
    }
}
