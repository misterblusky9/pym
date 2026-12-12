package com.misterblusky9.pym.internal.compat.sable_player_ragdoll.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.misterblusky9.pym.internal.compat.sable_player_ragdoll.RagdollScale;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.leo.sableplayerragdoll.physics.SableConstraintCompat", remap = false)
public abstract class RagdollConstraintScaleMixin {
    @ModifyReturnValue(
            method = "addConstraint(Ldev/ryanhcode/sable/api/physics/PhysicsPipeline;Ljava/lang/Object;"
                    + "Ljava/lang/Object;Ldev/ryanhcode/sable/api/physics/constraint/PhysicsConstraintConfiguration;)"
                    + "Ldev/ryanhcode/sable/api/physics/constraint/PhysicsConstraintHandle;",
            at = @At("RETURN"),
            remap = false,
            require = 0
    )
    private static PhysicsConstraintHandle pym$trackPartScale(
            PhysicsConstraintHandle handle, PhysicsPipeline pipeline, Object first, Object second,
            PhysicsConstraintConfiguration<?> configuration
    ) {
        RagdollScale.track(handle, first, second);
        return handle;
    }
}
