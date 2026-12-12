package com.misterblusky9.pym.internal.compat.sable_player_ragdoll.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.compat.sable_player_ragdoll.RagdollScale;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(
        targets = {
                "dev.leo.sableplayerragdoll.physics.RagdollAssemblyHelper",
                "dev.leo.sableplayerragdoll.physics.RagdollMotorEffects",
                "dev.leo.sableplayerragdoll.physics.RagdollControlHelper"
        },
        remap = false
)
public abstract class RagdollMotorScaleMixin {
    @WrapOperation(
            method = {"attach", "retargetWailing", "restoreBaseMotors", "applyArmGrab"},
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/api/physics/constraint/PhysicsConstraintHandle;setMotor("
                            + "Ldev/ryanhcode/sable/api/physics/constraint/ConstraintJointAxis;DDDZD)V"
            ),
            remap = false,
            require = 0
    )
    private static void pym$scaleMotor(
            PhysicsConstraintHandle handle, ConstraintJointAxis axis, double target, double stiffness,
            double damping, boolean limited, double maxForce, Operation<Void> original
    ) {
        RagdollScale.setMotor(handle, axis, target, stiffness, damping, limited, maxForce, original);
    }
}
