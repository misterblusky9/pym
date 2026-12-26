package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.entity.EntityScaleTracker;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.cannon_control.contraption.AbstractMountedCannonContraption;
import rbasamoyai.createbigcannons.cannon_control.contraption.MountedAutocannonContraption;

@Mixin(value = MountedAutocannonContraption.class, remap = false)
public abstract class AutocannonMuzzleMixin {
    @Unique
    private static final double PLUME_SPEED = 1.25D;

    @WrapOperation(method = "fireShot", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/particles/ParticleOptions;ZDDDIDDDD)Z"))
    private boolean pym$plumeAtCraftScale(
            ServerLevel level, ServerPlayer player, ParticleOptions options, boolean far,
            double x, double y, double z, int count, double dx, double dy, double dz, double speed,
            Operation<Boolean> original
    ) {
        double scale = pym$scale();
        if (!FireScale.shrunk(scale)) {
            return original.call(level, player, options, far, x, y, z, count, dx, dy, dz, speed);
        }
        Vec3 direction = new Vec3(dx, dy, dz).normalize().scale(PLUME_SPEED);
        return FireScale.sendParticles(player, scale, options, x, y, z, count,
                direction.x, direction.y, direction.z, speed);
    }

    @WrapOperation(method = "fireShot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean pym$casingAtCraftScale(ServerLevel level, Entity entity, Operation<Boolean> original) {
        double scale = pym$scale();
        if (entity instanceof ItemEntity && FireScale.shrunk(scale)) EntityScaleTracker.multiply(entity, scale, 0);
        return original.call(level, entity);
    }

    @Unique
    private double pym$scale() {
        var cannon = ((AbstractMountedCannonContraption) (Object) this).entity;
        return cannon == null ? 1.0D : FireScale.at(cannon.level(), cannon.position());
    }
}
