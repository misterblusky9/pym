package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.munitions.big_cannon.fluid_shell.FluidBlobBurst;

@Mixin(value = FluidBlobBurst.class, remap = false)
public abstract class FluidBlobScaleMixin {
    @ModifyReturnValue(method = {"getSubProjectileWidth", "getSubProjectileHeight"}, at = @At("RETURN"))
    private double pym$blobSize(double size) {
        return size * FireScale.of((Entity) (Object) this);
    }
}
