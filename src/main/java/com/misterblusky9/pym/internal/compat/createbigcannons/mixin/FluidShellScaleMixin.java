package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import rbasamoyai.createbigcannons.munitions.big_cannon.fluid_shell.FluidShellProjectile;

@Mixin(value = FluidShellProjectile.class, remap = false)
public abstract class FluidShellScaleMixin {
    @ModifyArg(method = "detonate", at = @At(value = "INVOKE",
            target = "Lrbasamoyai/createbigcannons/munitions/big_cannon/fluid_shell/FluidBlobBurst;setBlobSize(B)V"))
    private byte pym$blobReach(byte size) {
        return (byte) Math.round(size * FireScale.current());
    }
}
