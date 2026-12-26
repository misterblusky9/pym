package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.misterblusky9.pym.internal.compat.createbigcannons.EffectSeed;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.effects.particles.smoke.SmokeShellSmokeParticle;

@Mixin(value = SmokeShellSmokeParticle.class, remap = false)
public abstract class SmokePuffGrowthMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lrbasamoyai/createbigcannons/effects/particles/smoke/SmokeShellSmokeParticle;maxSize:F"))
    private float pym$growToFireScale(float size) {
        return (float) (size * EffectSeed.scale(this));
    }
}
