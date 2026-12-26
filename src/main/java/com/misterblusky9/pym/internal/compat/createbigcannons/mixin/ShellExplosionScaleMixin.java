package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScaledExplosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rbasamoyai.createbigcannons.remix.CustomExplosion;

@Mixin(value = CustomExplosion.Impl.class, remap = false)
public abstract class ShellExplosionScaleMixin implements FireScaledExplosion {
    @Shadow
    @Final
    protected Level level;

    @Shadow
    @Final
    @Mutable
    protected float blockSize;

    @Shadow
    @Final
    @Mutable
    protected float entitySize;

    @Unique
    private double pym$fireScale = 1.0D;

    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFFZLnet/minecraft/world/level/Explosion$BlockInteraction;)V", at = @At("RETURN"))
    private void pym$blastAtShellScale(CallbackInfo ci) {
        double scale = FireScale.current();
        if (this.level.isClientSide() || !FireScale.shrunk(scale)) return;
        this.pym$fireScale = scale;
        this.blockSize = (float) (this.blockSize * FireScale.power(scale));
        this.entitySize = (float) (this.entitySize * FireScale.power(scale));
        ((ExplosionRadiusAccessor) this).pym$setRadius(this.blockSize);
    }

    @Override
    public double pym$fireScale() {
        return this.pym$fireScale;
    }
}
