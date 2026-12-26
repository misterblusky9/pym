package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import dev.ryanhcode.sable.api.entity.EntitySubLevelUtil;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile;

@Mixin(value = EntitySubLevelUtil.class, remap = false)
public abstract class CannonLaunchMixin {
    @WrapMethod(method = "kickEntity")
    private static void pym$launchAtCraftScale(SubLevel subLevel, Entity entity, Operation<Void> original) {
        double scale = entity instanceof AbstractCannonProjectile shell && !shell.level().isClientSide()
                && shell.tickCount == 0 && !shell.isInGround() ? FireScale.of(subLevel) : 1.0D;
        if (!FireScale.shrunk(scale)) {
            original.call(subLevel, entity);
            return;
        }
        FireScale.fire((AbstractCannonProjectile) entity, scale);
        Vec3 carried = subLevel.logicalPose().transformNormal(entity.getDeltaMovement());
        original.call(subLevel, entity);
        entity.setDeltaMovement(entity.getDeltaMovement()
                .add(carried.scale(FireScale.launchSpeed(scale) / scale - 1.0D)));
    }
}
