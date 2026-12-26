package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.munitions.big_cannon.smoke_shell.SmokeEmitterEntity;

@Mixin(value = SmokeEmitterEntity.class, remap = false)
public abstract class SmokeCloudDensityMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lrbasamoyai/createbigcannons/munitions/big_cannon/smoke_shell/SmokeEmitterEntity;getMeanSize()F"))
    private float pym$puffsFillCloud(float size) {
        return (float) (size / FireScale.of((Entity) (Object) this));
    }
}
