package com.misterblusky9.pym.internal.mixin.physics;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.api.Hosted;
import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "dev.ryanhcode.sable.physics.impl.rapier.RapierPhysicsPipeline", remap = false)
public abstract class HostedPushMixin {
    @WrapOperation(method = "applyImpulse", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/physics/impl/rapier/Rapier3D;applyForce(JIDDDDDDZ)V"), remap = false)
    private void pym$pushImpulse(long scene, int id, double px, double py, double pz, double x, double y, double z,
                                 boolean wakeUp, Operation<Void> original,
                                 @Local(argsOnly = true) PhysicsPipelineBody body) {
        original.call(scene, id, px, py, pz, x, y, z, wakeUp);
        Hosted.pushed(body, px, py, pz, x, y, z, 0.0D, 0.0D, 0.0D);
    }

    @WrapOperation(method = "applyLinearAndAngularImpulse", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/physics/impl/rapier/Rapier3D;applyForceAndTorque(JIDDDDDDZ)V"), remap = false)
    private void pym$pushLinear(long scene, int id, double x, double y, double z, double tx, double ty, double tz,
                                boolean wakeUp, Operation<Void> original,
                                @Local(argsOnly = true) PhysicsPipelineBody body) {
        original.call(scene, id, x, y, z, tx, ty, tz, wakeUp);
        Hosted.pushed(body, 0.0D, 0.0D, 0.0D, x, y, z, tx, ty, tz);
    }
}
