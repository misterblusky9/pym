package com.misterblusky9.pym.internal.compat.simulated.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.scale.ScaleState;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.RotaryConstraintHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SwivelBearingBlockEntity.class, remap = false)
public abstract class SwivelBearingServoScaleMixin {
    @WrapOperation(method = "updateServoCoefficients", at = @At(value = "INVOKE",
            target = "Ldev/ryanhcode/sable/api/physics/constraint/RotaryConstraintHandle;setMotor("
                    + "Ldev/ryanhcode/sable/api/physics/constraint/ConstraintJointAxis;DDDZD)V"), remap = false)
    private void pym$holdAgainstScaledGravity(RotaryConstraintHandle handle, ConstraintJointAxis axis, double target,
                                             double stiffness, double damping, boolean limited, double maxForce,
                                             Operation<Void> original) {
        double s = Sable.HELPER.getContaining((BlockEntity) (Object) this) instanceof ServerSubLevel containing
                ? ScaleState.getServerScale(containing) : 1.0D;
        if (!(s > 0.0D) || s >= 1.0D) {
            original.call(handle, axis, target, stiffness, damping, limited, maxForce);
            return;
        }
        original.call(handle, axis, target, stiffness / (s * s), damping / s, limited, maxForce);
    }
}
