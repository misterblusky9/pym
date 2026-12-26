package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Explosion.class)
public interface ExplosionRadiusAccessor {
    @Mutable
    @Accessor("radius")
    void pym$setRadius(float radius);
}
