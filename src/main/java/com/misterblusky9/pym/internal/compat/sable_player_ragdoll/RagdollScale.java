package com.misterblusky9.pym.internal.compat.sable_player_ragdoll;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.api.spi.JointConductor;
import com.misterblusky9.pym.api.spi.ResizePolicy;
import com.misterblusky9.pym.internal.physics.GenericConstraintState;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

public final class RagdollScale {
    public static final String MOD_ID = "sable_player_ragdoll";
    public static final String REFUSAL = "pym.refusal.ragdoll";

    private static final ThreadLocal<Double> SPAWNING = new ThreadLocal<>();
    private static final Map<PhysicsConstraintHandle, Double> HANDLES = Collections.synchronizedMap(new WeakHashMap<>());

    public static void init() {
        Pym.extensions().register((ResizePolicy) (subLevel, from, to) -> isPart(subLevel) ? REFUSAL : null);
        Pym.extensions().register((JointConductor) joint ->
                !isPart(joint.container(), joint.first()) && !isPart(joint.container(), joint.second()));
    }

    public static boolean differs(double scale) {
        return ScaleBounds.isValid(scale) && Math.abs(scale - 1.0D) > ScaleBounds.EPSILON;
    }

    public static double of(SubLevel subLevel) {
        if (subLevel == null) return 1.0D;
        double scale = Pym.scale().of(subLevel);
        return differs(scale) ? scale : 1.0D;
    }

    public static double of(Entity entity) {
        if (entity == null) return 1.0D;
        double scale = Pym.entities().scaleOf(entity);
        return differs(scale) ? scale : 1.0D;
    }

    public static void beginSpawn(double scale) {
        SPAWNING.set(scale);
    }

    public static void endSpawn() {
        SPAWNING.remove();
    }

    public static double spawning() {
        Double scale = SPAWNING.get();
        return scale == null ? 1.0D : scale;
    }

    public static void track(PhysicsConstraintHandle handle, Object first, Object second) {
        if (handle == null) return;
        double scale = second instanceof SubLevel part ? of(part) : first instanceof SubLevel part ? of(part) : 1.0D;
        if (differs(scale)) HANDLES.put(handle, scale);
        else HANDLES.remove(handle);
    }

    public static void setMotor(
            PhysicsConstraintHandle handle, ConstraintJointAxis axis, double target,
            double stiffness, double damping, boolean limited, double maxForce, Operation<Void> original
    ) {
        Double scale = handle == null ? null : HANDLES.get(handle);
        if (scale == null) {
            original.call(handle, axis, target, stiffness, damping, limited, maxForce);
            return;
        }
        double s = scale;
        double force = s * s * s;
        if (!GenericConstraintState.isLinear(axis)) force *= s;
        original.call(handle, axis, target, stiffness / s, damping / Math.sqrt(s), limited, maxForce * force);
    }

    public static boolean isPart(ServerSubLevelContainer container, UUID id) {
        return container != null && id != null && container.getSubLevel(id) instanceof ServerSubLevel subLevel && isPart(subLevel);
    }

    public static boolean isPart(ServerSubLevel subLevel) {
        if (subLevel == null || subLevel.isRemoved() || subLevel.getPlot() == null) return false;
        for (PlotChunkHolder holder : subLevel.getPlot().getLoadedChunks()) {
            LevelChunk chunk = holder.getChunk();
            if (chunk == null) continue;
            for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                ResourceLocation type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity.getType());
                if (type != null && MOD_ID.equals(type.getNamespace())) return true;
            }
        }
        return false;
    }

    private RagdollScale() {}
}
