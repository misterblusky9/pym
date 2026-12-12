package com.misterblusky9.pym.internal.mixin.physics;

import com.misterblusky9.pym.api.Hosted;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerSubLevel.class, remap = false)
public abstract class HostedQueueMixin {
    @Inject(method = "applyQueuedForces", at = @At("RETURN"), remap = false)
    private void pym$settleHostedThrust(SubLevelPhysicsSystem system, RigidBodyHandle handle, double timeStep, CallbackInfo ci) {
        Hosted.queued((ServerSubLevel) (Object) this);
    }
}
