package com.misterblusky9.pym.internal.mixin.entity;

import com.bawnorton.mixinsquared.TargetHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.misterblusky9.pym.internal.collision.PlotScanBounds;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LivingEntity.class, priority = 1200)
public abstract class LivingEntityPlotCellMixin {
    @TargetHandler(mixin = "dev.ryanhcode.sable.mixin.climbing_sub_levels.LivingEntityMixin", name = "sable$redirectPos")
    @WrapOperation(
            method = "@MixinSquared:Handler",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/sublevel/SubLevel;logicalPose()Ldev/ryanhcode/sable/companion/math/Pose3d;"),
            remap = false
    )
    private Pose3d pym$climbTouched(SubLevel subLevel, Operation<Pose3d> original,
                                    @Share("touched") LocalRef<SubLevel> touched) {
        touched.set(subLevel);
        return original.call(subLevel);
    }

    @TargetHandler(mixin = "dev.ryanhcode.sable.mixin.climbing_sub_levels.LivingEntityMixin", name = "sable$redirectPos")
    @WrapOperation(
            method = "@MixinSquared:Handler",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/Pose3d;transformPositionInverse(Lorg/joml/Vector3d;)Lorg/joml/Vector3d;"),
            remap = false
    )
    private Vector3d pym$climbNearTouched(Pose3d pose, Vector3d at, Operation<Vector3d> original,
                                          @Share("touched") LocalRef<SubLevel> touched) {
        Vector3d local = original.call(pose, at);
        Vec3 near = PlotScanBounds.nearestCell(touched.get(), JOMLConversion.toMojang(local));
        return local.set(near.x, near.y, near.z);
    }
}
