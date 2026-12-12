package com.misterblusky9.pym.internal.compat.sable_player_ragdoll.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.compat.sable_player_ragdoll.RagdollScale;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Pseudo
@Mixin(targets = "dev.leo.sableplayerragdoll.physics.RagdollControlHelper", remap = false)
public abstract class RagdollControlScaleMixin {
    @ModifyConstant(
            method = {"applyLevitation", "applySlowFalling"},
            constant = {@Constant(doubleValue = 3.0D), @Constant(doubleValue = -1.7D)},
            remap = false,
            require = 0
    )
    private static double pym$froudeSpeedCap(double speed, @Local(argsOnly = true) ServerSubLevel torso) {
        double scale = RagdollScale.of(torso);
        return RagdollScale.differs(scale) ? speed * Math.sqrt(scale) : speed;
    }

    @ModifyConstant(
            method = {"apply", "applyArm"},
            constant = @Constant(doubleValue = 8.0D),
            remap = false,
            require = 0
    )
    private static double pym$froudeSpinCap(double spin, @Local(argsOnly = true) ServerSubLevel part) {
        double scale = RagdollScale.of(part);
        return RagdollScale.differs(scale) ? spin / Math.sqrt(scale) : spin;
    }

    @ModifyExpressionValue(
            method = "gripOverstrained",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/leo/sableplayerragdoll/config/RagdollSettings;grabBreakDistance()D"
            ),
            remap = false,
            require = 0
    )
    private static double pym$scaleBreakDistance(double distance, @Local(argsOnly = true) ServerSubLevel arm) {
        double scale = RagdollScale.of(arm);
        return RagdollScale.differs(scale) ? distance * scale : distance;
    }
}
