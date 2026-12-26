package com.misterblusky9.pym.internal.mixin.entity;

import com.bawnorton.mixinsquared.TargetHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.misterblusky9.pym.internal.collision.PlotScanBounds;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Explosion.class, priority = 1200)
public abstract class ExplosionPlotCellMixin {
    @TargetHandler(mixin = "dev.ryanhcode.sable.mixin.explosion.ExplosionMixin", name = "sable$redirectBlockExplosionResistance")
    @WrapOperation(
            method = "@MixinSquared:Handler",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/sublevel/SubLevel;logicalPose()Ldev/ryanhcode/sable/companion/math/Pose3d;"),
            remap = false
    )
    private Pose3d pym$blastTouched(SubLevel subLevel, Operation<Pose3d> original,
                                    @Share("touched") LocalRef<SubLevel> touched) {
        touched.set(subLevel);
        return original.call(subLevel);
    }

    @TargetHandler(mixin = "dev.ryanhcode.sable.mixin.explosion.ExplosionMixin", name = "sable$redirectBlockExplosionResistance")
    @WrapOperation(
            method = "@MixinSquared:Handler",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/Pose3d;transformPositionInverse(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", ordinal = 0),
            remap = false
    )
    private Vec3 pym$blastNearTouched(Pose3d pose, Vec3 ray, Operation<Vec3> original,
                                      @Share("touched") LocalRef<SubLevel> touched) {
        return PlotScanBounds.nearestCell(touched.get(), original.call(pose, ray));
    }
}
