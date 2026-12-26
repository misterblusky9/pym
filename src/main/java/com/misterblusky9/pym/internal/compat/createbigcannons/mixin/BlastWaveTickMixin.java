package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.misterblusky9.pym.internal.compat.createbigcannons.EffectSeed;
import org.spongepowered.asm.mixin.Mixin;
import rbasamoyai.createbigcannons.effects.particles.explosions.BlastWaveEffectParticle;

@Mixin(value = BlastWaveEffectParticle.class, remap = false)
public abstract class BlastWaveTickMixin {
    @WrapMethod(method = "tick")
    private void pym$soundAtFireScale(Operation<Void> original) {
        EffectSeed.tick(this, original::call);
    }
}
