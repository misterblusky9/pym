package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile;

@Mixin(value = AbstractCannonProjectile.class, remap = false)
public abstract class CannonProjectileScaleMixin {
    @ModifyReturnValue(method = "getKnockback", at = @At("RETURN"))
    private float pym$knockbackFollowsMass(float knockback) {
        return (float) (knockback * FireScale.of((Entity) (Object) this));
    }
}
