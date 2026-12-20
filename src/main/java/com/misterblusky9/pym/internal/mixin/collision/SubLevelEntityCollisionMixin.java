package com.misterblusky9.pym.internal.mixin.collision;

import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.internal.PlacedSubLevels;
import dev.ryanhcode.sable.ActiveSableCompanion;
import net.minecraft.world.level.Level;
import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.scale.ScaleState;
import com.misterblusky9.pym.internal.collision.CollisionLog;
import com.misterblusky9.pym.internal.collision.CollisionTrace;
import com.misterblusky9.pym.internal.collision.InteriorCollisionTolerance;
import com.misterblusky9.pym.internal.collision.PlotScanBounds;
import com.misterblusky9.pym.internal.collision.SubLevelCollisionCache;
import com.misterblusky9.pym.internal.collision.SubLevelIndexedCollision;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.api.math.OrientedBoundingBox3d;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import dev.ryanhcode.sable.util.LevelAccelerator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3dc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;


@Mixin(value = SubLevelEntityCollision.class, remap = false)
public abstract class SubLevelEntityCollisionMixin {
    @WrapOperation(
            method = "collide",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/companion/math/BoundingBox3d;volume()D",
                    ordinal = 0
            ),
            remap = false,
            require = 1
    )
    private static double pym$clipLocalBoundsBeforeSableGuard(
            BoundingBox3d bounds,
            Operation<Double> original,
            @Local(name = "subLevel") SubLevel subLevel
    ) {
        if (!Double.isFinite(bounds.minX) || !Double.isFinite(bounds.minY)
                || !Double.isFinite(bounds.minZ) || !Double.isFinite(bounds.maxX)
                || !Double.isFinite(bounds.maxY) || !Double.isFinite(bounds.maxZ)) {
            return Double.POSITIVE_INFINITY;
        }

        if (subLevel == null || subLevel.getPlot() == null) {
            return original.call(bounds);
        }

        if (!PlotScanBounds.clipCollisionSearchToPlot(subLevel, bounds)) {
            return 0.0D;
        }
        return original.call(bounds);
    }

    @Redirect(
            method = "collide",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"
            ),
            remap = false
    )
    private static Iterable<BlockPos> pym$buildCollisionCandidates(
            BlockPos min,
            BlockPos max,
            @Local(name = "subLevel") SubLevel subLevel,
            @Local LevelAccelerator accel,
            @Local(name = "subLevelPose") Pose3d pose,
            @Local(argsOnly = true) Entity entity
    ) {
        CollisionTrace.begin(entity, subLevel);
        SubLevelIndexedCollision.reset();
        SubLevelCollisionCache.clear();
        if (subLevel == null || subLevel.getPlot() == null) {
            CollisionLog.original();
            return SubLevelCollisionCache.candidates(
                    accel,
                    min.getX(), min.getY(), min.getZ(),
                    max.getX(), max.getY(), max.getZ()
            );
        }

        var plotBounds = subLevel.getPlot().getBoundingBox();
        if (plotBounds == null || plotBounds.volume() <= 0.0) {
            return java.util.List.of();
        }

        int minX = Math.max(min.getX(), plotBounds.minX());
        int minY = Math.max(min.getY(), plotBounds.minY());
        int minZ = Math.max(min.getZ(), plotBounds.minZ());
        int maxX = Math.min(max.getX(), plotBounds.maxX());
        int maxY = Math.min(max.getY(), plotBounds.maxY());
        int maxZ = Math.min(max.getZ(), plotBounds.maxZ());
        Iterable<BlockPos> indexed = SubLevelIndexedCollision.candidates(
                subLevel, pym$subLevelScale(pose), entity, minX, minY, minZ, maxX, maxY, maxZ);
        if (indexed == null) CollisionLog.original();
        return indexed != null ? indexed : SubLevelCollisionCache.candidates(
                accel, minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Redirect(
            method = "collide",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/util/LevelAccelerator;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
            ),
            remap = false
    )
    private static BlockState pym$reuseCollisionCandidateState(LevelAccelerator accel, BlockPos pos) {
        return SubLevelIndexedCollision.active() ? SubLevelIndexedCollision.state(accel, pos) : SubLevelCollisionCache.state(accel, pos);
    }

    @ModifyExpressionValue(
            method = "collide",
            at = @At(value = "CONSTANT", args = "doubleValue=0.01"),
            slice = @Slice(from = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/companion/math/BoundingBox3d;intersect(Ldev/ryanhcode/sable/companion/math/BoundingBox3dc;Ldev/ryanhcode/sable/companion/math/BoundingBox3d;)Ldev/ryanhcode/sable/companion/math/BoundingBox3d;"
            )),
            remap = false
    )
    private static double pym$relativeInteriorContactTolerance(
            double vanillaTolerance,
            @Local(name = "compressedMinAABB") BoundingBox3d compressedMinAABB,
            @Local(name = "subLevel") SubLevel subLevel,
            @Local(argsOnly = true) net.minecraft.world.entity.Entity entity
    ) {
        if (!ScaleState.isScaled(subLevel)
                && ScaleBounds.same(Pym.entities().scaleOf(entity), ScaleBounds.FULL)) {
            return vanillaTolerance;
        }
        return InteriorCollisionTolerance.forShape(vanillaTolerance, compressedMinAABB.volume());
    }

    @ModifyExpressionValue(
            method = "collide",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/joml/Vector3d;lengthSquared()D",
                    ordinal = 3
            ),
            remap = false
    )
    private static double pym$breakEmptyMaxIter(
            double value,
            @Local(name = "maxIter") LocalIntRef maxIter,
            @Local(name = "subLevel") SubLevel subLevel,
            @Local(argsOnly = true) net.minecraft.world.entity.Entity entity
    ) {
        if ((ScaleState.isScaled(subLevel)
                || !ScaleBounds.same(Pym.entities().scaleOf(entity), ScaleBounds.FULL))
                && value <= 0.0) maxIter.set(4);
        return value;
    }

    @WrapOperation(
            method = "collide",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/api/math/OrientedBoundingBox3d;sat(Ldev/ryanhcode/sable/api/math/OrientedBoundingBox3d;Ldev/ryanhcode/sable/api/math/OrientedBoundingBox3d;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;"
            ),
            remap = false,
            require = 1
    )
    private static Vector3d pym$pushPastThinColliders(
            OrientedBoundingBox3d entityOBB, OrientedBoundingBox3d cubeOBB, Vector3d mtv,
            Operation<Vector3d> original,
            @Local(name = "collisionMotion") Vector3d motion
    ) {
        Vector3d result = original.call(entityOBB, cubeOBB, mtv);
        double length = result.length();
        if (!(length > 0.0) || !Double.isFinite(length)) return result;
        double into = -motion.dot(result) / length;
        if (!(into > length)) return result;
        Vector3d normal = new Vector3d(result).div(length);
        double depth = cubeOBB.getPosition().dot(normal) + pym$reach(cubeOBB, normal)
                - entityOBB.getPosition().dot(normal) + pym$reach(entityOBB, normal);
        double push = Math.min(into, depth);
        if (push > length) result.set(normal.mul(push));
        return result;
    }

    @Unique
    private static double pym$reach(OrientedBoundingBox3d box, Vector3d direction) {
        Vector3d local = box.getOrientation().transformInverse(new Vector3d(direction));
        Vector3d size = box.getDimensions();
        return 0.5 * (Math.abs(local.x) * size.x + Math.abs(local.y) * size.y + Math.abs(local.z) * size.z);
    }

    @Inject(method = "collide", at = @At("HEAD"), remap = false)
    private static void pym$beginCollisionLog(CallbackInfoReturnable<SubLevelEntityCollision.CollisionInfo> info) {
        CollisionLog.begin();
    }

    @Inject(method = "collide", at = @At("RETURN"), remap = false)
    private static void pym$logCollisionCost(Entity entity, net.minecraft.world.phys.Vec3 motion, net.minecraft.world.phys.Vec3 velocity,
                                             LevelReusedVectors sink, CallbackInfoReturnable<SubLevelEntityCollision.CollisionInfo> info) {
        CollisionLog.end(entity);
    }

    @Redirect(
            method = "collide",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/companion/math/BoundingBox3dc;size(Lorg/joml/Vector3d;)Lorg/joml/Vector3d;"
            ),
            remap = false
    )
    private static Vector3d pym$scaleSubLevelVoxelDimensions(
            BoundingBox3dc box,
            Vector3d dest,
            @Local(ordinal = 2) Pose3d subLevelPose
    ) {
        box.size(dest);
        dest.mul(subLevelPose.scale());
        return dest;
    }

    @WrapOperation(
            method = "collide",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/sublevel/entity_collision/SubLevelEntityCollision;getSubLevelEntityCollisionShape(Lnet/minecraft/world/entity/Entity;Lorg/joml/Vector3dc;Ldev/ryanhcode/sable/companion/math/Pose3dc;Lnet/minecraft/world/level/block/state/BlockState;Ldev/ryanhcode/sable/util/LevelAccelerator;Lnet/minecraft/core/BlockPos;Ldev/ryanhcode/sable/api/math/LevelReusedVectors;)Lnet/minecraft/world/phys/shapes/VoxelShape;", ordinal = 0),
            remap = false,
            require = 1
    )
    private static VoxelShape pym$mainShape(
            Entity entity, Vector3dc center, Pose3dc pose, BlockState state,
            LevelAccelerator accel, BlockPos pos, LevelReusedVectors sink,
            Operation<VoxelShape> original
    ) {
        VoxelShape shape = SubLevelIndexedCollision.shape(pos);
        if (shape == null) shape = original.call(entity, center, pose, state, accel, pos, sink);
        if (CollisionTrace.enabled()) CollisionTrace.record(entity, state, pos, shape, SubLevelIndexedCollision.lod());
        return shape;
    }

    @WrapOperation(
            method = "collide",
            at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/sublevel/entity_collision/SubLevelEntityCollision;getSubLevelEntityCollisionShape(Lnet/minecraft/world/entity/Entity;Lorg/joml/Vector3dc;Ldev/ryanhcode/sable/companion/math/Pose3dc;Lnet/minecraft/world/level/block/state/BlockState;Ldev/ryanhcode/sable/util/LevelAccelerator;Lnet/minecraft/core/BlockPos;Ldev/ryanhcode/sable/api/math/LevelReusedVectors;)Lnet/minecraft/world/phys/shapes/VoxelShape;", ordinal = 1),
            remap = false,
            require = 1
    )
    private static VoxelShape pym$interiorShape(
            Entity entity, Vector3dc center, Pose3dc pose, BlockState state,
            LevelAccelerator accel, BlockPos pos, LevelReusedVectors sink,
            Operation<VoxelShape> original,
            @Local(name = "maxBlockPos") BlockPos.MutableBlockPos maxBlockPos
    ) {
        return SubLevelIndexedCollision.proxy(maxBlockPos) ? net.minecraft.world.phys.shapes.Shapes.empty()
                : original.call(entity, center, pose, state, accel, pos, sink);
    }

    @ModifyArg(
            method = "getSubLevelEntityCollisionShape",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/joml/Vector3dc;fma(DLorg/joml/Vector3dc;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;"
            ),
            index = 0,
            remap = false
    )
    private static double pym$scaleScaffoldingWorldSkew(
            double coefficient,
            @Local(argsOnly = true) Pose3dc subLevelPose
    ) {
        return coefficient - 0.05 * (1.0 - pym$subLevelScale(subLevelPose));
    }

    @WrapOperation(
            method = "collide",
            at = @At(value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/ActiveSableCompanion;getAllIntersecting(Lnet/minecraft/world/level/Level;Ldev/ryanhcode/sable/companion/math/BoundingBox3dc;)Ljava/lang/Iterable;"),
            remap = false,
            require = 1
    )
    private static Iterable<SubLevel> pym$standingMirrorsCollide(
            ActiveSableCompanion helper, Level level, BoundingBox3dc bounds, Operation<Iterable<SubLevel>> original,
            @Local(argsOnly = true) Entity entity) {
        return PlacedSubLevels.colliding(original.call(helper, level, bounds), level, bounds, entity);
    }

    @Unique
    private static double pym$subLevelScale(Pose3dc pose) {
        double scale = Math.abs(pose.scale().x());
        return Double.isFinite(scale) && scale > 1.0E-7 ? scale : 1.0;
    }
}
