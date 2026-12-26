package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile;

@Mixin(value = AbstractCannonProjectile.class, remap = false)
public interface CannonProjectileAccessor {
    @Accessor("damage")
    float pym$getDamage();

    @Accessor("damage")
    void pym$setDamage(float damage);
}
