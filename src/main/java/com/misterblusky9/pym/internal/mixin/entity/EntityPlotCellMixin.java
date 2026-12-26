package com.misterblusky9.pym.internal.mixin.entity;

import com.bawnorton.mixinsquared.TargetHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.collision.PlotScanBounds;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Entity.class, priority = 1200)
public abstract class EntityPlotCellMixin {
    @TargetHandler(mixin = "dev.ryanhcode.sable.mixin.entity.entities_stick_sublevels.effects.EntityMixin", name = "sable$preGetOnPos")
    @WrapOperation(
            method = "@MixinSquared:Handler",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/Pose3d;transformPositionInverse(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", ordinal = 0),
            remap = false
    )
    private Vec3 pym$onPosNearTracked(Pose3d pose, Vec3 feet, Operation<Vec3> original,
                                      @Local(name = "trackingSubLevel") SubLevel subLevel) {
        return PlotScanBounds.nearestCell(subLevel, original.call(pose, feet));
    }

    @TargetHandler(mixin = "dev.ryanhcode.sable.mixin.entity.entities_stick_sublevels.effects.EntityMixin", name = "sable$preGetOnPos")
    @WrapOperation(
            method = "@MixinSquared:Handler",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/Pose3d;transformPositionInverse(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", ordinal = 1),
            remap = false
    )
    private Vec3 pym$onPosNearTouched(Pose3d pose, Vec3 feet, Operation<Vec3> original,
                                      @Local(name = "subLevel") SubLevel subLevel) {
        return PlotScanBounds.nearestCell(subLevel, original.call(pose, feet));
    }

    @WrapOperation(method = "getInBlockState", at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/Pose3d;transformPositionInverse(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", remap = false))
    private Vec3 pym$inBlockNearTouched(Pose3d pose, Vec3 at, Operation<Vec3> original,
                                        @Local(name = "subLevel") SubLevel subLevel) {
        return PlotScanBounds.nearestCell(subLevel, original.call(pose, at));
    }

    @TargetHandler(mixin = "dev.ryanhcode.sable.neoforge.mixin.entity.entity_swimming.EntityMixin", name = "sable$subLevelFluidOnEyes")
    @WrapOperation(
            method = "@MixinSquared:Handler",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/Pose3dc;transformPositionInverse(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"),
            remap = false
    )
    private Vec3 pym$eyesNearTouched(Pose3dc pose, Vec3 eyes, Operation<Vec3> original,
                                     @Local(name = "subLevel") SubLevel subLevel) {
        return PlotScanBounds.nearestCell(subLevel, original.call(pose, eyes));
    }

    @WrapOperation(method = "canStartSwimming", at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/Pose3dc;transformPositionInverse(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"), remap = false)
    private Vec3 pym$swimNearTouched(Pose3dc pose, Vec3 at, Operation<Vec3> original,
                                     @Local(name = "subLevel") SubLevel subLevel) {
        return PlotScanBounds.nearestCell(subLevel, original.call(pose, at));
    }
}
