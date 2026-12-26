package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.misterblusky9.pym.api.client.ScaledSound;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import rbasamoyai.createbigcannons.effects.sounds.ShellFlyingSoundInstance;
import rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile;

@Mixin(value = ShellFlyingSoundInstance.class, remap = false)
public abstract class ShellFlyingSoundMixin implements ScaledSound {
    @Shadow
    @Final
    private AbstractCannonProjectile entity;

    @Override
    public double soundScale() {
        return FireScale.of(this.entity);
    }
}
