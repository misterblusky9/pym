package com.misterblusky9.pym.internal.mixin.collision;

import com.misterblusky9.pym.internal.collision.SubLevelCollisionCache;
import com.misterblusky9.pym.internal.collision.SubLevelIndexedCollision;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import dev.ryanhcode.sable.util.LevelAccelerator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = SubLevelEntityCollision.class, remap = false)
public abstract class SubLevelEntityCollisionStepMixin {
    @Unique
    private static final ThreadLocal<SubLevelIndexedCollision.Probe> pym$stepProbe = new ThreadLocal<>();

    @Redirect(
            method = "sweep",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/util/LevelAccelerator;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
            ),
            remap = false
    )
    private static BlockState pym$sweepCandidateState(LevelAccelerator accel, BlockPos pos) {
        return SubLevelIndexedCollision.active() ? SubLevelIndexedCollision.state(accel, pos) : SubLevelCollisionCache.state(accel, pos);
    }

    @WrapOperation(
            method = "sweep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"),
            remap = false
    )
    private static VoxelShape pym$sweepShape(BlockState state, BlockGetter level, BlockPos pos,
                                             Operation<VoxelShape> original) {
        VoxelShape shape = SubLevelIndexedCollision.shape(pos);
        return shape != null ? shape : original.call(state, level, pos);
    }

    @Redirect(
            method = {"sweep", "shouldStopStepUp"},
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/companion/math/BoundingBox3dc;size(Lorg/joml/Vector3d;)Lorg/joml/Vector3d;"
            ),
            remap = false
    )
    private static Vector3d pym$scaleSweepVoxelDimensions(
            BoundingBox3dc box,
            Vector3d dest,
            @Local(argsOnly = true) Pose3dc subLevelPose
    ) {
        box.size(dest);
        dest.mul(subLevelPose.scale());
        return dest;
    }

    @WrapOperation(
            method = "tryStepUp",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"),
            remap = false
    )
    private static Iterable<BlockPos> pym$stepCandidates(BlockPos min, BlockPos max,
                                                         Operation<Iterable<BlockPos>> original) {
        SubLevelIndexedCollision.Probe probe = SubLevelIndexedCollision.nearby(min, max);
        pym$stepProbe.set(probe);
        return probe != null ? probe : original.call(min, max);
    }

    @WrapOperation(
            method = "shouldStopStepUp",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/util/LevelAccelerator;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
            ),
            remap = false
    )
    private static BlockState pym$stepCandidateState(LevelAccelerator accel, BlockPos pos,
                                                     Operation<BlockState> original) {
        SubLevelIndexedCollision.Probe probe = pym$stepProbe.get();
        return original.call(accel, probe != null ? probe.material(pos) : pos);
    }

    @WrapOperation(
            method = "shouldStopStepUp",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"),
            remap = false
    )
    private static VoxelShape pym$stepShape(BlockState state, BlockGetter level, BlockPos pos,
                                            Operation<VoxelShape> original) {
        SubLevelIndexedCollision.Probe probe = pym$stepProbe.get();
        VoxelShape shape = probe != null ? probe.shape(pos) : null;
        return shape != null ? shape : original.call(state, level, pos);
    }

    @ModifyExpressionValue(
            method = "tryStepUp",
            at = @At(value = "CONSTANT", args = "doubleValue=-0.01"),
            remap = false
    )
    private static double pym$scaleStepNudge(double value, @Local(argsOnly = true) Pose3dc subLevelPose) {
        double scale = Math.abs(subLevelPose.scale().x());
        return Double.isFinite(scale) && scale > 1.0E-7 ? value * scale : value;
    }
}
