package com.misterblusky9.pym.internal.mixin.physics;

import com.misterblusky9.pym.api.Hosted;
import com.misterblusky9.pym.internal.physics.ScaledFlight;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.propeller.BlockEntityPropeller;
import dev.ryanhcode.sable.api.block.propeller.BlockEntitySubLevelPropellerActor;
import dev.ryanhcode.sable.api.physics.force.ForceGroups;
import dev.ryanhcode.sable.api.physics.force.QueuedForceGroup;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(value = BlockEntitySubLevelPropellerActor.class, remap = false)
public interface PropellerThrustMixin {
    @Overwrite
    default void applyForces(ServerSubLevel subLevel, Vec3 thrustDirection, double timeStep) {
        BlockEntityPropeller propeller = ((BlockEntitySubLevelPropellerActor) this).getPropeller();
        Vec3 thrust = thrustDirection.scale(propeller.getScaledThrust() * timeStep);
        BlockEntitySubLevelPropellerActor.THRUST_POSITION.set(JOMLConversion.atCenterOf(propeller.getBlockPos()));
        BlockEntitySubLevelPropellerActor.THRUST_VECTOR.set(thrust.x, thrust.y, thrust.z);
        QueuedForceGroup group = subLevel.getOrCreateQueuedForceGroup(ForceGroups.REGISTRY.get(Sable.sablePath("propulsion")));
        Vector3d position = new Vector3d(BlockEntitySubLevelPropellerActor.THRUST_POSITION);
        Vector3d vector = new Vector3d(BlockEntitySubLevelPropellerActor.THRUST_VECTOR);
        Vector3dc centre = subLevel.getMassTracker().getCenterOfMass();
        if (centre != null && ScaledFlight.toyAerodynamics(subLevel)) {
            Vector3d lever = new Vector3d(position).sub(centre).div(ScaledFlight.scaleOf(subLevel)).add(centre);
            group.getForceTotal().applyImpulseAtPoint(subLevel, lever, vector);
            group.recordPointForce(position, vector);
        } else {
            group.applyAndRecordPointForce(position, vector);
        }
        if (Hosted.rootOf(subLevel) == null) return;
        Vec3 full = thrustDirection.scale(-propeller.getThrust() * propeller.getCurrentAirPressure() * timeStep);
        Hosted.propelled(subLevel, propeller, JOMLConversion.atCenterOf(propeller.getBlockPos()),
                new Vector3d(thrust.x, thrust.y, thrust.z), new Vector3d(full.x, full.y, full.z),
                JOMLConversion.atLowerCornerOf(propeller.getBlockDirection().getNormal()), propeller.getAirflow());
    }
}
