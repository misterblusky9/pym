package com.misterblusky9.pym.internal.compat.create.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.client.ParticleMotionScale;
import com.simibubi.create.content.kinetics.fan.AirFlowParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = AirFlowParticle.class, remap = false)
public abstract class AirFlowParticleWorldMotionMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/kinetics/fan/AirFlowParticle;move(DDD)V"))
    private void pym$moveInWorldUnits(AirFlowParticle particle, double x, double y, double z, Operation<Void> original) {
        double scale = ParticleMotionScale.movementScale(particle);
        original.call(particle, x / scale, y / scale, z / scale);
    }
}
