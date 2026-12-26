package com.misterblusky9.pym.internal.compat.simulated.mixin;

import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import dev.simulated_team.simulated.content.blocks.rope.strand.server.ServerRopeStrand;
import net.minecraft.server.level.ServerLevel;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerRopeStrand.class, remap = false)
public abstract class RopeStrandRefusedJointMixin {
    @Shadow
    private PhysicsConstraintHandle constraint;

    @Inject(
            method = "reattachConstraints",
            at = @At(
                    value = "FIELD",
                    target = "Ldev/simulated_team/simulated/content/blocks/rope/strand/server/ServerRopeStrand;constraint:Ldev/ryanhcode/sable/api/physics/constraint/PhysicsConstraintHandle;",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER
            ),
            cancellable = true,
            remap = false
    )
    private void pym$skipRefusedJoint(ServerLevel level, CallbackInfo ci) {
        if (constraint == null) ci.cancel();
    }
}
