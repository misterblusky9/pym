package com.misterblusky9.pym.internal.compat.loconautics.mixin;

import com.lycoris.loconautics.trainphysics.spawn.ArticulationLinks;
import com.lycoris.loconautics.trainphysics.state.SableTrainRegistry;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(value = ArticulationLinks.class, remap = false)
public abstract class ArticulationHingeTrainOnlyMixin {
    @Inject(method = "hinged", at = @At("HEAD"), cancellable = true, remap = false)
    private static void pym$onlyTrainCars(ServerLevel level, UUID a, UUID b, CallbackInfoReturnable<Boolean> cir) {
        if (SableTrainRegistry.bySubLevel(a) == null || SableTrainRegistry.bySubLevel(b) == null) cir.setReturnValue(false);
    }
}
