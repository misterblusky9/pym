package com.misterblusky9.pym.internal.mixin.sable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.api.Hosted;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SubLevelPhysicsSystem.class, remap = false)
public abstract class HostedLastPoseMixin {
    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/sublevel/ServerSubLevel;updateLastPose()V"),
            remap = false
    )
    private void pym$presentedKeepLastPose(ServerSubLevel subLevel, Operation<Void> original) {
        if (!Hosted.isPresented(subLevel)) original.call(subLevel);
    }
}
