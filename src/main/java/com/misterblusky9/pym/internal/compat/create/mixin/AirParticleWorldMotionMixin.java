package com.misterblusky9.pym.internal.compat.create.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.client.ParticleMotionScale;
import com.simibubi.create.foundation.particle.AirParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AirParticle.class, remap = false, priority = 1100)
public abstract class AirParticleWorldMotionMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/foundation/particle/AirParticle;move(DDD)V"))
    private void pym$moveInWorldUnits(AirParticle particle, double x, double y, double z, Operation<Void> original) {
        double scale = ParticleMotionScale.movementScale(particle);
        original.call(particle, x / scale, y / scale, z / scale);
    }
}
