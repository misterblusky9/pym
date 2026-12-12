package com.misterblusky9.pym.internal.compat.sable_player_ragdoll.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.compat.sable_player_ragdoll.RagdollScale;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = "dev.leo.sableplayerragdoll.block.entity.RagdollPartBlockEntity$GrabConstraint", remap = false)
public abstract class RagdollGrabScaleMixin {
    @ModifyConstant(
            method = "physicsTick",
            constant = {@Constant(doubleValue = -0.6D), @Constant(doubleValue = 2.0D)},
            remap = false,
            require = 0
    )
    private double pym$scaleHoldOffsets(double blocks, @Local Player player) {
        double scale = RagdollScale.of(player);
        return RagdollScale.differs(scale) ? blocks * scale : blocks;
    }

    @ModifyArg(
            method = "physicsTick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;scale(D)Lnet/minecraft/world/phys/Vec3;"),
            remap = false,
            require = 0
    )
    private double pym$scaleHoldDistance(double blocks, @Local Player player) {
        double scale = RagdollScale.of(player);
        return RagdollScale.differs(scale) ? blocks * scale : blocks;
    }

    @WrapOperation(
            method = "physicsTick",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/api/physics/constraint/PhysicsConstraintHandle;setMotor("
                            + "Ldev/ryanhcode/sable/api/physics/constraint/ConstraintJointAxis;DDDZD)V"
            ),
            remap = false,
            require = 0
    )
    private void pym$scaleGrabMotor(
            PhysicsConstraintHandle handle, ConstraintJointAxis axis, double target, double stiffness,
            double damping, boolean limited, double maxForce, Operation<Void> original
    ) {
        RagdollScale.setMotor(handle, axis, target, stiffness, damping, limited, maxForce, original);
    }
}
