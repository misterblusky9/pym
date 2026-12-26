package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.munitions.big_cannon.shrapnel.ShrapnelBurst;

@Mixin(value = ShrapnelBurst.class, remap = false)
public abstract class ShrapnelScaleMixin {
    @ModifyReturnValue(method = {"getSubProjectileWidth", "getSubProjectileHeight"}, at = @At("RETURN"))
    private double pym$fragmentSize(double size) {
        return size * pym$scale();
    }

    @WrapOperation(method = "onSubProjectileHitEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean pym$fragmentDamage(Entity entity, DamageSource source, float damage, Operation<Boolean> original) {
        return original.call(entity, source, (float) (damage * FireScale.power(pym$scale())));
    }

    @ModifyExpressionValue(method = "onSubProjectileHitBlock", at = @At(value = "INVOKE",
            target = "Lrbasamoyai/createbigcannons/munitions/config/components/BallisticPropertiesComponent;durabilityMass()F"))
    private float pym$fragmentMass(float mass) {
        return (float) (mass * FireScale.mass(pym$scale()));
    }

    @WrapOperation(method = "onSubProjectileHitBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/particles/ParticleOptions;ZDDDIDDDD)Z"))
    private boolean pym$fragmentDebris(
            ServerLevel level, ServerPlayer player, ParticleOptions options, boolean far,
            double x, double y, double z, int count, double dx, double dy, double dz, double speed,
            Operation<Boolean> original
    ) {
        double scale = pym$scale();
        return FireScale.shrunk(scale)
                ? FireScale.sendParticles(player, scale, options, x, y, z, count, dx, dy, dz, speed)
                : original.call(level, player, options, far, x, y, z, count, dx, dy, dz, speed);
    }

    @Unique
    private double pym$scale() {
        return FireScale.of((Entity) (Object) this);
    }
}
