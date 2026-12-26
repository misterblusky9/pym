package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.munitions.big_cannon.AbstractBigCannonProjectile;

@Mixin(value = AbstractBigCannonProjectile.class, remap = false)
public abstract class SpallDepthMixin {
    @ModifyExpressionValue(method = "calculateBlockPenetration", at = @At(value = "CONSTANT", args = "doubleValue=2.0"))
    private double pym$spallDepth(double depth) {
        return depth * FireScale.of((Entity) (Object) this);
    }
}
