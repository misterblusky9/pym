package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.entity.EntityScaleTracker;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.ritchiesprojectilelib.projectile_burst.ProjectileBurst;
import rbasamoyai.ritchiesprojectilelib.projectile_burst.ProjectileBurstRenderer;

@Mixin(value = ProjectileBurstRenderer.class, remap = false)
public abstract class FragmentSpreadRenderMixin {
    @WrapOperation(method = "render(Lrbasamoyai/ritchiesprojectilelib/projectile_burst/ProjectileBurst;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"))
    private void pym$keepWorldSpread(
            PoseStack poseStack, double x, double y, double z, Operation<Void> original,
            @Local(argsOnly = true) ProjectileBurst burst, @Local(argsOnly = true, ordinal = 1) float partialTick
    ) {
        double scale = EntityScaleTracker.renderScale(burst, partialTick);
        if (!FireScale.shrunk(scale)) scale = 1.0D;
        original.call(poseStack, x / scale, y / scale, z / scale);
    }
}
