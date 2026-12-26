package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.entity.EntityScaleTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.munitions.autocannon.AbstractAutocannonProjectile;
import rbasamoyai.createbigcannons.munitions.autocannon.AutocannonProjectileRenderer;

@Mixin(value = AutocannonProjectileRenderer.class, remap = false)
public abstract class TracerLengthMixin {
    @ModifyExpressionValue(method = "render(Lrbasamoyai/createbigcannons/munitions/autocannon/AbstractAutocannonProjectile;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(DD)D"))
    private double pym$streakCoversItsPath(
            double length,
            @Local(argsOnly = true) AbstractAutocannonProjectile shell, @Local(argsOnly = true, ordinal = 1) float partialTick
    ) {
        double scale = EntityScaleTracker.renderScale(shell, partialTick);
        return FireScale.shrunk(scale) ? length / scale : length;
    }
}
