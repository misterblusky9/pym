package com.misterblusky9.pym.internal.compat.aeronautics.mixin;

import com.misterblusky9.pym.api.Hosted;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.equipment.armor.DivingBootsItem;
import com.simibubi.create.content.kinetics.fan.AirCurrent;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.eriksonn.aeronautics.content.blocks.propeller.behaviour.PropellerActorBehaviour;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.propeller.BlockEntityPropeller;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;

@Mixin(value = PropellerActorBehaviour.class, remap = false)
public abstract class PropellerWindScaleMixin extends BlockEntityBehaviour {
    @Shadow @Final protected BlockEntityPropeller propeller;
    @Shadow protected List<PropellerActorBehaviour.PropellerLayer> propellerLayers;
    @Shadow private Vector3dc thrustDirection;

    protected PropellerWindScaleMixin(SmartBlockEntity be) {
        super(be);
    }

    @Shadow
    public abstract double getParticleRange();

    @Shadow
    public abstract float getAirflowTickSpeed();

    @Shadow
    private double getAirPressure() {
        throw new AssertionError();
    }

    @Overwrite
    public void pushEntities() {
        if (this.propellerLayers.isEmpty()) return;
        double flow = Math.signum(this.propeller.getThrust());
        Direction direction = this.propeller.getBlockDirection();
        Quaternionf rotation = direction.getRotation();
        double range = this.getParticleRange();
        double radius = 0.0D;
        double offsetMax = Double.MIN_VALUE;
        double offsetMin = Double.MAX_VALUE;
        for (PropellerActorBehaviour.PropellerLayer layer : this.propellerLayers) {
            radius = Math.max(radius, layer.outerRadius());
            offsetMax = Math.max(offsetMax, layer.offset() + Math.max(range, 0.0D));
            offsetMin = Math.min(offsetMin, layer.offset() + Math.min(range, 0.0D));
        }
        Vector3d max = rotation.transform(new Vector3d(radius, offsetMax, radius));
        Vector3d min = rotation.transform(new Vector3d(-radius, offsetMin, -radius));
        Vector3d centre = JOMLConversion.toJOML(this.getPos().getCenter());
        min.add(centre);
        max.add(centre);
        BoundingBox3d box = new BoundingBox3d(min.x, min.y, min.z, max.x, max.y, max.z);
        Vector3d stream = new Vector3d(this.thrustDirection);
        Vector3d origin = new Vector3d(centre);
        double scale = 1.0D;
        SubLevel subLevel = Sable.HELPER.getContaining(this.getWorld(), this.getPos());
        if (subLevel != null) {
            box.transform(subLevel.logicalPose(), box);
            subLevel.logicalPose().orientation().transform(stream);
            subLevel.logicalPose().transformPosition(origin);
            double poseScale = subLevel.logicalPose().scale().x();
            if (Double.isFinite(poseScale) && poseScale > 0.0D) scale = poseScale;
        }
        for (Entity entity : this.getWorld().getEntities((Entity) null, box.toMojang())) {
            if (entity instanceof AbstractContraptionEntity || AirCurrent.isPlayerCreativeFlying(entity) || DivingBootsItem.isWornBy(entity)) continue;
            if (subLevel != null && Hosted.wornBy(subLevel, entity)) continue;
            Vec3 middle = entity.getBoundingBox().getCenter();
            Vector3d offset = new Vector3d(middle.x, middle.y, middle.z).sub(origin).div(scale);
            double along = stream.dot(offset);
            offset.fma(-along, stream);
            double radialSquared = offset.lengthSquared();
            double strength = 0.0D;
            double reach = 100.0D;
            for (PropellerActorBehaviour.PropellerLayer layer : this.propellerLayers) {
                double depth = (along - layer.offset()) * flow;
                if (depth <= 0.0D || radialSquared >= layer.outerRadiusSquared()) continue;
                double inner = 0.0D;
                if (layer.innerRadius() > 0.0D && radialSquared < layer.innerRadiusSquared()) {
                    inner = (layer.innerRadiusSquared() - radialSquared) / (layer.innerRadius() * layer.outerRadius());
                    inner *= inner * 12.0D;
                }
                reach = depth;
                strength = Math.max(strength, Math.exp(-depth * 0.2D - inner));
            }
            if (strength <= 0.0D) continue;
            Vector3d start = new Vector3d(middle.x, middle.y, middle.z).fma(flow * -reach * scale, stream);
            ClipContext clip = new ClipContext(JOMLConversion.toMojang(start), middle,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty());
            if (this.getWorld().clip(clip).getType() != HitResult.Type.MISS) continue;
            double acceleration = 2.2D * this.getAirflowTickSpeed() * (entity.isShiftKeyDown() ? 0.125D : 1.0D)
                    * strength * Math.min(this.getAirPressure(), 1.0D);
            Vec3 motion = entity.getDeltaMovement();
            entity.setDeltaMovement(motion.add(
                    Math.min(Math.max(stream.x * acceleration - motion.x, -5.0D), 5.0D) * 0.125D,
                    Math.min(Math.max(stream.y * acceleration - motion.y, -5.0D), 5.0D) * 0.125D,
                    Math.min(Math.max(stream.z * acceleration - motion.z, -5.0D), 5.0D) * 0.125D));
            entity.fallDistance = 0.0F;
        }
    }
}
