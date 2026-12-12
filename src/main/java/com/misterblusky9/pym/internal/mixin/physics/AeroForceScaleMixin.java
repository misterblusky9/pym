package com.misterblusky9.pym.internal.mixin.physics;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.api.Hosted;
import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.physics.InternalForceScaleContext;
import com.misterblusky9.pym.internal.physics.ScaledFlight;
import com.misterblusky9.pym.internal.scale.ScaleState;
import dev.ryanhcode.sable.api.block.BlockSubLevelLiftProvider;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ServerSubLevel.class, remap = false)
public abstract class AeroForceScaleMixin {
    @WrapOperation(
            method = "prePhysicsTick",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/api/block/BlockSubLevelLiftProvider;"
                            + "sable$contributeLiftAndDrag("
                            + "Ldev/ryanhcode/sable/api/block/BlockSubLevelLiftProvider$LiftProviderContext;"
                            + "Ldev/ryanhcode/sable/sublevel/ServerSubLevel;"
                            + "Ldev/ryanhcode/sable/companion/math/Pose3d;"
                            + "DLorg/joml/Vector3dc;Lorg/joml/Vector3dc;"
                            + "Lorg/joml/Vector3d;Lorg/joml/Vector3d;"
                            + "Ldev/ryanhcode/sable/api/block/BlockSubLevelLiftProvider$LiftProviderGroup;)V"
            ),
            remap = false
    )
    private void pym$scaleAerofoilContribution(
            BlockSubLevelLiftProvider provider,
            BlockSubLevelLiftProvider.LiftProviderContext context,
            ServerSubLevel subLevel,
            Pose3d localPose,
            double timeStep,
            Vector3dc linearVelocity,
            Vector3dc angularVelocity,
            Vector3d linearImpulse,
            Vector3d angularImpulse,
            BlockSubLevelLiftProvider.LiftProviderGroup group,
            Operation<Void> original
    ) {
        double scale = ScaleState.getServerScale(subLevel);
        if (!ScaleBounds.isValid(scale)) scale = 1.0D;
        double factor = scale * Hosted.frameScale(subLevel);
        boolean scaled = Double.isFinite(factor) && factor > 0.0D && Math.abs(factor - 1.0D) > ScaleBounds.EPSILON;
        boolean hosted = Hosted.rootOf(subLevel) != null;

        if (!scaled && !hosted) {
            original.call(provider, context, subLevel, localPose, timeStep,
                    linearVelocity, angularVelocity, linearImpulse, angularImpulse, group);
            return;
        }

        Vector3d linearBefore = new Vector3d(linearImpulse);
        Vector3d angularBefore = new Vector3d(angularImpulse);
        Vector3d liftBefore = group == null ? null : new Vector3d(group.totalLift());
        Vector3d dragBefore = group == null ? null : new Vector3d(group.totalDrag());
        double linearFactor = factor;
        double angularFactor = factor;
        Vector3dc spin = angularVelocity;
        if (!hosted && scaled) {
            if (ScaledFlight.toyAerodynamics(subLevel)) {
                linearFactor = factor / Math.sqrt(scale);
                angularFactor = linearFactor / scale;
            } else {
                spin = new Vector3d(angularVelocity).div(scale);
            }
        }

        original.call(provider, context, subLevel, localPose, timeStep,
                linearVelocity, spin, linearImpulse, angularImpulse, group);

        if (scaled) {
            linearImpulse.sub(linearBefore).mul(linearFactor).add(linearBefore);
            angularImpulse.sub(angularBefore).mul(angularFactor).add(angularBefore);
            if (group != null) {
                group.totalLift().sub(liftBefore).mul(linearFactor).add(liftBefore);
                group.totalDrag().sub(dragBefore).mul(linearFactor).add(dragBefore);
            }
        }
        if (hosted) pym$worn(provider, context, subLevel, localPose, timeStep, new Vector3d(linearImpulse).sub(linearBefore),
                new Vector3d(angularImpulse).sub(angularBefore));
    }

    @Unique
    private static void pym$worn(BlockSubLevelLiftProvider provider, BlockSubLevelLiftProvider.LiftProviderContext context,
                                 ServerSubLevel subLevel, Pose3d localPose, double timeStep, Vector3d applied, Vector3d appliedTorque) {
        Pose3d pose = subLevel.logicalPose();
        BlockPos pos = context.pos();
        Vector3d centre = new Vector3d(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        if (localPose != null) localPose.transformPosition(centre);
        pose.transformPosition(centre);
        double weight = DimensionPhysicsData.getAirPressure(subLevel.getLevel(), centre) * timeStep
                * InternalForceScaleContext.queuedFactors(subLevel)[0];
        Vec3 dir = context.dir();
        Vector3d n = new Vector3d(dir.x, dir.y, dir.z);
        if (localPose != null) localPose.transformNormal(n);
        pose.orientation().transform(n);
        if (n.lengthSquared() <= 1.0E-12D || !Double.isFinite(weight)) {
            Hosted.aired(subLevel, applied, appliedTorque, centre, new Matrix3d().zero(), new Vector3d());
            return;
        }
        n.normalize();
        double parallel = provider.sable$getParallelDragScalar() > 0.0F ? weight * provider.sable$getParallelDragScalar() : 0.0D;
        double plain = provider.sable$getDirectionlessDragScalar() > 0.0F ? weight * provider.sable$getDirectionlessDragScalar() : 0.0D;
        double lift = provider.sable$getLiftScalar() > 0.0F ? weight * provider.sable$getLiftScalar() : 0.0D;
        Matrix3d drag = new Matrix3d(
                parallel * n.x * n.x + plain, parallel * n.x * n.y, parallel * n.x * n.z,
                parallel * n.y * n.x, parallel * n.y * n.y + plain, parallel * n.y * n.z,
                parallel * n.z * n.x, parallel * n.z * n.y, parallel * n.z * n.z + plain);
        Hosted.aired(subLevel, applied, appliedTorque, centre, drag, n.mul(lift));
    }
}
