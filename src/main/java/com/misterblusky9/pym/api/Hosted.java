package com.misterblusky9.pym.api;

import com.misterblusky9.pym.internal.config.PymConfig;
import com.misterblusky9.pym.internal.physics.AnchoredMassData;
import com.misterblusky9.pym.internal.physics.ConstraintConfigurations;
import com.misterblusky9.pym.internal.physics.ConstraintRefresh;
import com.misterblusky9.pym.internal.physics.InternalForceScaleContext;
import com.misterblusky9.pym.internal.physics.RapierBridge;
import com.misterblusky9.pym.internal.physics.ScaleFrame;
import com.misterblusky9.pym.internal.physics.ScaledImpulseLimits;
import com.misterblusky9.pym.internal.scale.ScaleState;
import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.RotaryConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Matrix3dc;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

public final class Hosted {
    private static final double VOID_DEPTH = 64.0D;
    private static final double VOID_MARGIN = 16.0D;
    private static final double DEEP = VOID_DEPTH - 2.0D * VOID_MARGIN;
    private static final double CELL = 64.0D;
    private static final Map<ServerSubLevel, Long> ROOTS = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, ServerSubLevel> MEMBERS = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Pose3d> PRESENTED = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Pose3d> PHYSICAL = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Motion> MOTION = new IdentityHashMap<>();
    private static final Set<ServerSubLevel> MOVED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<ServerSubLevel, Vector3d> LOAD = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Vector3d> PUSH = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Vector3d> TWIST_LOAD = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Vector3d> TWIST = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Moments> AIR_MOMENTS = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Moments> AERO_MOMENTS = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, List<Staged>> STAGED = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Map<Object, Thrust>> FLOW = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Map<Object, Thrust>> THRUST = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Aero> AIR = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Aero> AERO = new IdentityHashMap<>();
    private static boolean atSite;
    private static Predicate<ServerSubLevel> tangible = root -> false;
    private static Predicate<ServerSubLevel> editable = root -> false;
    private static BiPredicate<SubLevel, Entity> wornBy = (subLevel, entity) -> false;
    private static Function<ServerPlayer, List<ServerSubLevel>> worn = player -> List.of();
    private static BiConsumer<ServerSubLevel, ServerSubLevel> replaced = (before, after) -> {};
    private static Predicate<ServerSubLevel> prepare = hat -> true;
    private static final Map<ServerSubLevel, Set<ServerSubLevel>> RIDERS = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Long> PINS = new IdentityHashMap<>();
    private static final Map<ServerSubLevel, Anchor> ANCHORS = new IdentityHashMap<>();
    private static final Set<ServerSubLevel> GHOSTS = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<UUID> BROKEN = new HashSet<>();
    private static final Map<ServerSubLevel, AnchorError> SLIPS = new IdentityHashMap<>();
    private static final double SLIP = 1.0E-4D;
    private static final double TURN = 1.0E-4D;
    private static final double REST = 1.0E-6D;

    public static void wearables(Function<ServerPlayer, List<ServerSubLevel>> resolver,
                                 BiConsumer<ServerSubLevel, ServerSubLevel> onReplaced,
                                 Predicate<ServerSubLevel> beforeHost) {
        Function<ServerPlayer, List<ServerSubLevel>> before = worn;
        worn = player -> {
            List<ServerSubLevel> found = before.apply(player);
            List<ServerSubLevel> more = resolved(((Function<ServerPlayer, ?>) resolver).apply(player));
            if (found.isEmpty()) return more;
            if (more.isEmpty()) return found;
            List<ServerSubLevel> all = new ArrayList<>(found);
            all.addAll(more);
            return all;
        };
        replaced = replaced.andThen(onReplaced);
        prepare = prepare.and(beforeHost);
    }

    @SuppressWarnings("unchecked")
    private static List<ServerSubLevel> resolved(@Nullable Object result) {
        if (result instanceof ServerSubLevel single) return List.of(single);
        if (result instanceof List<?> list) return (List<ServerSubLevel>) list;
        return List.of();
    }

    public static void tangible(Predicate<ServerSubLevel> rule) {
        tangible = tangible.or(rule);
    }

    public static boolean tangible(@Nullable SubLevel subLevel) {
        ServerSubLevel root = rootOf(subLevel);
        return root == null || tangible.test(root);
    }

    public static void editable(Predicate<ServerSubLevel> rule) {
        editable = editable.or(rule);
    }

    public static boolean editable(@Nullable SubLevel subLevel) {
        ServerSubLevel root = rootOf(subLevel);
        return root == null || editable.test(root);
    }

    public static void wornBy(BiPredicate<SubLevel, Entity> rule) {
        wornBy = wornBy.or(rule);
    }

    public static boolean wornBy(SubLevel subLevel, Entity entity) {
        return wornBy.test(subLevel, entity);
    }

    public static List<ServerSubLevel> worn(ServerPlayer player) {
        return worn.apply(player);
    }

    public static boolean isRoot(@Nullable SubLevel subLevel) {
        return ROOTS.containsKey(subLevel);
    }

    public static boolean isHosted(@Nullable SubLevel subLevel) {
        if (subLevel == null) return false;
        return rootOf(subLevel) != null || deep(subLevel);
    }

    public static @Nullable ServerSubLevel rootOf(@Nullable SubLevel subLevel) {
        if (!(subLevel instanceof ServerSubLevel server)) return null;
        if (ROOTS.containsKey(server)) return server;
        ServerSubLevel indexed = MEMBERS.get(server);
        if (indexed != null) return indexed;
        for (Map.Entry<ServerSubLevel, Set<ServerSubLevel>> entry : RIDERS.entrySet()) {
            if (entry.getValue().contains(server)) return entry.getKey();
        }
        return null;
    }

    public static void broke(@Nullable SubLevel subLevel) {
        if (rootOf(subLevel) != null) BROKEN.add(subLevel.getUniqueId());
    }

    public static List<ServerSubLevel> takeBroken(ServerSubLevel root) {
        if (BROKEN.isEmpty()) return List.of();
        List<ServerSubLevel> broken = new ArrayList<>();
        if (BROKEN.remove(root.getUniqueId())) broken.add(root);
        for (ServerSubLevel member : members(root)) {
            if (BROKEN.remove(member.getUniqueId())) broken.add(member);
        }
        return broken;
    }

    public static void present(ServerSubLevel root, Pose3dc pose) {
        if (!ROOTS.containsKey(root)) return;
        Pose3d before = presented(root);
        PRESENTED.put(root, new Pose3d(pose));
        if (before != null) MOTION.put(root, Motion.between(before, presented(root)));
        MOVED.add(root);
        show(root);
        for (Map.Entry<ServerSubLevel, ServerSubLevel> member : MEMBERS.entrySet()) {
            if (member.getValue() == root) show(member.getKey());
        }
    }

    public static @Nullable Pose3d presented(@Nullable SubLevel subLevel) {
        ServerSubLevel root = rootOf(subLevel);
        Pose3d shown = root == null ? null : PRESENTED.get(root);
        if (shown == null) return null;
        Pose3d frame = rebased(shown, root.logicalPose().rotationPoint());
        return subLevel == root ? frame : Detached.compose(frame, relative(root, (ServerSubLevel) subLevel));
    }

    public static Pose3d physical(ServerSubLevel subLevel) {
        Pose3d pose = new Pose3d(subLevel.logicalPose());
        Pose3d physical = PHYSICAL.get(subLevel);
        if (physical != null) {
            pose.position().set(physical.position());
            pose.orientation().set(physical.orientation());
        }
        return pose;
    }

    public static void readPhysical(ServerSubLevel subLevel, Pose3dc physical) {
        if (rootOf(subLevel) == null) return;
        PHYSICAL.computeIfAbsent(subLevel, ignored -> new Pose3d()).set(physical);
    }

    public static @Nullable Pose3d toPhysical(ServerSubLevel subLevel, Vector3dc position, Quaterniondc orientation) {
        ServerSubLevel root = rootOf(subLevel);
        Pose3d shown = root == null ? null : PRESENTED.get(root);
        if (shown == null) return null;
        Pose3d target = new Pose3d(subLevel.logicalPose());
        target.position().set(position);
        target.orientation().set(orientation);
        Pose3d relative = Detached.relative(rebased(shown, root.logicalPose().rotationPoint()), target);
        relative.scale().set(ScaleState.getServerScale(subLevel) / ScaleState.getServerScale(root));
        Pose3d physical = Detached.compose(scaled(root), relative);
        PHYSICAL.computeIfAbsent(subLevel, ignored -> new Pose3d()).set(physical);
        return physical;
    }

    public static boolean isPresented(@Nullable SubLevel subLevel) {
        ServerSubLevel root = rootOf(subLevel);
        return root != null && PRESENTED.containsKey(root);
    }

    public static Vector3d shownLinearVelocity(ServerSubLevel subLevel, Vector3d physical) {
        Quaterniond frame = frameRotation(subLevel);
        if (frame == null) return physical;
        frame.transform(physical).mul(frameScale(subLevel));
        ServerSubLevel root = rootOf(subLevel);
        Motion motion = MOTION.get(root);
        if (motion == null) return physical;
        Vector3d arm = new Vector3d(subLevel.logicalPose().position()).sub(root.logicalPose().position());
        return physical.add(motion.linear()).add(motion.angular().cross(arm, arm));
    }

    public static Vector3d shownAngularVelocity(ServerSubLevel subLevel, Vector3d physical) {
        Quaterniond frame = frameRotation(subLevel);
        if (frame == null) return physical;
        frame.transform(physical);
        Motion motion = MOTION.get(rootOf(subLevel));
        return motion == null ? physical : physical.add(motion.angular());
    }

    public static void pushed(PhysicsPipelineBody body, double px, double py, double pz, double x, double y, double z,
                              double tx, double ty, double tz) {
        if (!(body instanceof ServerSubLevel subLevel)) return;
        ServerSubLevel root = rootOf(subLevel);
        if (root == null) return;
        Pose3d pose = physical(subLevel);
        Vector3d impulse = pose.orientation().transform(new Vector3d(x, y, z));
        LOAD.computeIfAbsent(root, ignored -> new Vector3d()).add(impulse);
        Vector3dc centre = subLevel.getMassTracker() == null ? null : subLevel.getMassTracker().getCenterOfMass();
        if (centre == null) return;
        Vector3d point = physicalPoint(subLevel, pose, new Vector3d(centre).add(px, py, pz));
        Vector3d twist = point.cross(impulse).add(pose.orientation().transform(new Vector3d(tx, ty, tz)));
        if (twist.isFinite()) TWIST_LOAD.computeIfAbsent(root, ignored -> new Vector3d()).add(twist);
    }

    private static Vector3d physicalPoint(ServerSubLevel subLevel, Pose3dc pose, Vector3d plot) {
        double scale = ScaleState.getServerScale(subLevel);
        if (!Double.isFinite(scale) || scale <= 0.0D) scale = 1.0D;
        return pose.orientation().transform(plot.sub(pose.rotationPoint()).mul(scale)).add(pose.position());
    }

    public static void propelled(ServerSubLevel subLevel, Object propeller, Vector3dc position, Vector3dc applied,
                                 Vector3dc full, Vector3dc airflowDirection, double airflow) {
        if (rootOf(subLevel) == null) return;
        STAGED.computeIfAbsent(subLevel, ignored -> new ArrayList<>())
                .add(new Staged(propeller, new Vector3d(position), new Vector3d(applied), new Vector3d(full),
                        new Vector3d(airflowDirection), airflow));
    }

    public static void queued(ServerSubLevel subLevel) {
        List<Staged> staged = STAGED.remove(subLevel);
        ServerSubLevel root = rootOf(subLevel);
        if (staged == null || root == null) return;
        double[] factors = InternalForceScaleContext.queuedFactors(subLevel);
        double factor = factors[0];
        Pose3d pose = physical(subLevel);
        Quaterniondc orientation = pose.orientation();
        Vector3dc centre = subLevel.getMassTracker() == null ? null : subLevel.getMassTracker().getCenterOfMass();
        Pose3d shown = presented(subLevel);
        Pose3d rootShown = presented(root);
        Vector3d load = LOAD.computeIfAbsent(root, ignored -> new Vector3d());
        Vector3d twist = TWIST_LOAD.computeIfAbsent(root, ignored -> new Vector3d());
        Map<Object, Thrust> flows = FLOW.computeIfAbsent(root, ignored -> new IdentityHashMap<>());
        for (Staged entry : staged) {
            Vector3d raw = new Vector3d(entry.applied());
            Vector3d applied = orientation.transform(new Vector3d(raw).mul(factor));
            load.sub(applied);
            if (centre != null) {
                Vector3d lever = new Vector3d(entry.position()).sub(centre).cross(raw).mul(factors[1]);
                Vector3d moment = physicalPoint(subLevel, pose, new Vector3d(centre)).cross(applied)
                        .add(orientation.transform(lever));
                if (moment.isFinite()) twist.sub(moment);
            }
            Vector3d position = shown == null || rootShown == null ? new Vector3d()
                    : shown.transformPosition(new Vector3d(entry.position())).sub(rootShown.position());
            Thrust flow = flows.computeIfAbsent(entry.propeller(),
                    ignored -> new Thrust(new Vector3d(), new Vector3d(), 0.0D, new Vector3d()));
            flow.impulse().add(orientation.transform(entry.full().mul(factor)));
            flows.put(entry.propeller(), new Thrust(flow.impulse(),
                    orientation.transform(entry.airflowDirection()).normalize(), entry.airflow(), position));
        }
    }

    public static void aired(ServerSubLevel subLevel, Vector3dc applied, Vector3dc appliedTorque, Vector3dc position,
                             Matrix3dc drag, Vector3dc lift) {
        ServerSubLevel root = rootOf(subLevel);
        if (root == null) return;
        double[] factors = InternalForceScaleContext.queuedFactors(subLevel);
        Pose3d pose = physical(subLevel);
        Vector3d force = pose.orientation().transform(new Vector3d(applied).mul(factors[0]));
        LOAD.computeIfAbsent(root, ignored -> new Vector3d()).sub(force);
        Vector3dc centre = subLevel.getMassTracker() == null ? null : subLevel.getMassTracker().getCenterOfMass();
        if (centre != null) {
            Vector3d moment = physicalPoint(subLevel, pose, new Vector3d(centre)).cross(force)
                    .add(pose.orientation().transform(new Vector3d(appliedTorque).mul(factors[1])));
            if (moment.isFinite()) TWIST_LOAD.computeIfAbsent(root, ignored -> new Vector3d()).sub(moment);
        }
        Aero air = AIR.computeIfAbsent(root, ignored -> new Aero(new Matrix3d().zero(), new Vector3d()));
        air.drag().add(drag);
        air.lift().add(lift);
        Moments moments = AIR_MOMENTS.computeIfAbsent(root, ignored -> new Moments(
                new Vector3d(root.logicalPose().position()), new Matrix3d().zero(), new Vector3d(), new Matrix3d().zero()));
        Vector3d arm = new Vector3d(position).sub(moments.reference());
        Matrix3d cross = cross(arm);
        Matrix3d armDrag = new Matrix3d(cross).mul(drag);
        if (!finite(armDrag)) return;
        moments.drag().add(armDrag);
        moments.lift().add(new Vector3d(arm).cross(lift));
        moments.spin().add(new Matrix3d(armDrag).mul(cross));
    }

    private static Matrix3d cross(Vector3dc v) {
        return new Matrix3d(0.0D, v.z(), -v.y(), -v.z(), 0.0D, v.x(), v.y(), -v.x(), 0.0D);
    }

    private static boolean finite(Matrix3dc m) {
        return Double.isFinite(m.m00()) && Double.isFinite(m.m01()) && Double.isFinite(m.m02())
                && Double.isFinite(m.m10()) && Double.isFinite(m.m11()) && Double.isFinite(m.m12())
                && Double.isFinite(m.m20()) && Double.isFinite(m.m21()) && Double.isFinite(m.m22());
    }

    public static AeroMoment aeroMoment(ServerSubLevel root, Vector3dc about) {
        Moments moments = AERO_MOMENTS.get(root);
        Aero air = AERO.get(root);
        if (moments == null || air == null) return new AeroMoment(new Matrix3d().zero(), new Vector3d(), new Matrix3d().zero());
        Vector3d offset = new Vector3d(about).sub(root.logicalPose().position());
        Matrix3d d = cross(offset);
        Matrix3d drag = new Matrix3d(moments.drag()).sub(new Matrix3d(d).mul(air.drag()));
        Vector3d lift = new Vector3d(moments.lift()).sub(new Vector3d(offset).cross(air.lift()));
        Matrix3d spin = new Matrix3d(moments.spin())
                .sub(new Matrix3d(moments.drag()).mul(d))
                .add(new Matrix3d(d).mul(new Matrix3d(moments.drag()).transpose()))
                .add(new Matrix3d(d).mul(air.drag()).mul(d));
        double scale = frameScale(root);
        double cube = scale * scale * scale / froudeSpeed(root);
        return new AeroMoment(drag.scale(cube), lift.mul(cube), spin.scale(cube));
    }

    public static Vector3d torque(ServerSubLevel root, Vector3dc about) {
        Vector3d twist = TWIST.get(root);
        if (twist == null) return new Vector3d();
        Pose3d pose = physical(root);
        Vector3d force = PUSH.containsKey(root) ? new Vector3d(PUSH.get(root)) : new Vector3d();
        Vector3d moment = new Vector3d(twist).sub(new Vector3d(pose.position()).cross(force));
        Quaterniond frame = frameRotation(root);
        if (frame != null) {
            frame.transform(moment);
            frame.transform(force);
        }
        double scale = frameScale(root);
        double cube = scale * scale * scale;
        moment.mul(cube * scale);
        force.mul(cube);
        Pose3d shown = presented(root);
        Vector3d origin = new Vector3d(shown == null ? pose.position() : shown.position());
        return moment.sub(new Vector3d(about).sub(origin).cross(force));
    }

    public static Matrix3d inertia(ServerSubLevel root, Vector3dc about) {
        Matrix3d total = new Matrix3d().zero();
        double scale = frameScale(root);
        double cube = scale * scale * scale;
        List<ServerSubLevel> bodies = new ArrayList<>();
        bodies.add(root);
        bodies.addAll(RIDERS.getOrDefault(root, Set.of()));
        for (ServerSubLevel body : bodies) {
            if (body.isRemoved() || body.getMassTracker() == null) continue;
            Vector3dc centre = body.getMassTracker().getCenterOfMass();
            double raw = body.getMassTracker().getMass();
            if (centre == null || !Double.isFinite(raw) || raw <= 0.0D) continue;
            Pose3d shown = presented(body);
            if (shown == null) continue;
            double solver = ScaledImpulseLimits.solverMass(body);
            double mass = solver * cube;
            double length = shown.scale().x();
            Matrix3d rotation = new Matrix3d().set(shown.orientation());
            Matrix3d local = new Matrix3d(body.getMassTracker().getInertiaTensor()).scale(solver / raw * cube * length * length);
            Matrix3d world = new Matrix3d(rotation).mul(local).mul(new Matrix3d(rotation).transpose());
            Vector3d offset = shown.transformPosition(new Vector3d(centre)).sub(about);
            double square = offset.lengthSquared();
            world.add(new Matrix3d(
                    square - offset.x * offset.x, -offset.y * offset.x, -offset.z * offset.x,
                    -offset.x * offset.y, square - offset.y * offset.y, -offset.z * offset.y,
                    -offset.x * offset.z, -offset.y * offset.z, square - offset.z * offset.z).scale(mass));
            if (finite(world)) total.add(world);
        }
        return total;
    }

    public static Aero aero(ServerSubLevel root) {
        Aero air = AERO.get(root);
        if (air == null) return new Aero(new Matrix3d().zero(), new Vector3d());
        double scale = frameScale(root);
        double cube = scale * scale * scale / froudeSpeed(root);
        return new Aero(new Matrix3d(air.drag()).scale(cube), new Vector3d(air.lift()).mul(cube));
    }

    public static List<Thrust> thrusts(ServerSubLevel root) {
        Map<Object, Thrust> flows = THRUST.get(root);
        if (flows == null || flows.isEmpty()) return List.of();
        Quaterniond frame = frameRotation(root);
        double scale = frameScale(root);
        double cube = scale * scale * scale;
        double speed = froudeSpeed(root);
        List<Thrust> shown = new ArrayList<>(flows.size());
        for (Thrust flow : flows.values()) {
            Vector3d impulse = new Vector3d(flow.impulse());
            Vector3d direction = new Vector3d(flow.airflowDirection());
            if (frame != null) {
                frame.transform(impulse);
                frame.transform(direction);
            }
            Vector3d position = new Vector3d(flow.position()).add(root.logicalPose().position());
            shown.add(new Thrust(impulse.mul(cube), direction, flow.airflow() * speed, position));
        }
        return shown;
    }

    public static Vector3d push(ServerSubLevel root) {
        Vector3d push = PUSH.get(root);
        if (push == null) return new Vector3d();
        Vector3d shown = new Vector3d(push);
        Quaterniond frame = frameRotation(root);
        if (frame != null) frame.transform(shown);
        double scale = frameScale(root);
        return shown.mul(scale * scale * scale);
    }

    public static double mass(ServerSubLevel root) {
        double mass = ScaledImpulseLimits.solverMass(root);
        for (ServerSubLevel rider : RIDERS.getOrDefault(root, Set.of())) {
            if (!rider.isRemoved()) mass += ScaledImpulseLimits.solverMass(rider);
        }
        double scale = frameScale(root);
        return mass * scale * scale * scale;
    }

    public static void atSite(Runnable action) {
        boolean outer = atSite;
        atSite = true;
        try {
            action.run();
        } finally {
            atSite = outer;
        }
    }

    public static @Nullable Quaterniond frameRotation(@Nullable SubLevel subLevel) {
        if (atSite) return null;
        ServerSubLevel root = rootOf(subLevel);
        Pose3d shown = root == null ? null : PRESENTED.get(root);
        if (shown == null) return null;
        return new Quaterniond(shown.orientation()).mul(new Quaterniond(physical(root).orientation()).conjugate());
    }

    public static double frameScale(@Nullable SubLevel subLevel) {
        ServerSubLevel root = rootOf(subLevel);
        Pose3d shown = root == null ? null : PRESENTED.get(root);
        return shown == null ? 1.0D : shown.scale().x() / ScaleState.getServerScale(root);
    }

    private static double froudeSpeed(ServerSubLevel root) {
        double scale = 1.0D;
        if (PymConfig.toyAerodynamics()) for (ServerPlayer player : root.getLevel().players())
            if (wornBy(root, player)) scale = Pym.entities().scaleOf(player);
        return ScaleBounds.isValid(scale) && Math.abs(scale - 1.0D) > ScaleBounds.EPSILON ? Math.sqrt(scale) : 1.0D;
    }

    private static void show(ServerSubLevel subLevel) {
        Pose3d shown = presented(subLevel);
        if (shown == null) return;
        subLevel.updateLastPose();
        Pose3d pose = subLevel.logicalPose();
        pose.position().set(shown.position());
        pose.orientation().set(shown.orientation());
        pose.scale().set(shown.scale());
    }

    private static Pose3d rebased(Pose3dc pose, Vector3dc rotationPoint) {
        Pose3d rebased = new Pose3d(pose);
        rebased.rotationPoint().set(rotationPoint);
        rebased.position().set(rotationPoint);
        pose.transformPosition(rebased.position());
        return rebased;
    }

    public static Vector3d site(ServerSubLevel subLevel) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(subLevel.getLevel());
        int half = 1 << (container.getLogSideLength() - 1);
        int x = subLevel.getPlot().plotPos.x - container.getOrigin().x - half;
        int z = subLevel.getPlot().plotPos.z - container.getOrigin().y - half;
        return new Vector3d(x * CELL + 0.5D, subLevel.getLevel().getMinBuildHeight() - VOID_DEPTH + VOID_MARGIN, z * CELL + 0.5D);
    }

    public static @Nullable ServerSubLevel host(ServerSubLevel detached) {
        if (!Detached.isOpen(detached) || Detached.parent(detached) != null || !prepare.test(detached)) return null;
        ServerLevel level = detached.getLevel();
        UUID id = detached.getUniqueId();
        Pose3d worn = new Pose3d(detached.logicalPose());
        Map<ServerSubLevel, Pose3d> riders = new LinkedHashMap<>();
        Map<ServerSubLevel, Audience> audiences = new IdentityHashMap<>();
        Audience watching = Audience.of(detached);
        for (ServerSubLevel child : Detached.children(detached)) {
            Pose3d link = Detached.relative(child);
            if (link == null) continue;
            Audience audience = Audience.of(child);
            child.logicalPose().set(Detached.compose(worn, link));
            ServerSubLevel rider = Detached.release(child);
            if (rider == null) {
                LogUtils.getLogger().warn("Hosted rider {} could not be released", child.getUniqueId());
                riders.forEach((released, relative) -> restore(released, detached, relative));
                return null;
            }
            riders.put(rider, link);
            audiences.put(rider, audience);
        }
        for (ServerSubLevel rider : riders.keySet()) {
            if (rider.getMassTracker().getCenterOfMass() != null) continue;
            LogUtils.getLogger().warn("Hosted rider {} has no centre of mass", rider.getUniqueId());
            riders.forEach((released, relative) -> restore(released, detached, relative));
            return null;
        }
        ServerSubLevel root = Detached.release(detached);
        if (root == null) {
            ServerSubLevel back = Detached.find(id);
            if (back == null) return null;
            riders.forEach((released, relative) -> restore(released, back, relative));
            if (back != detached) replaced.accept(detached, back);
            return null;
        }
        Vector3dc centre = root.getMassTracker().getCenterOfMass();
        if (centre == null) {
            LogUtils.getLogger().warn("Hosted root {} has no centre of mass", id);
            ServerSubLevel back = Detached.adopt(root);
            if (back == null) {
                replaced.accept(detached, root);
                return null;
            }
            riders.forEach((released, relative) -> restore(released, back, relative));
            replaced.accept(detached, back);
            return null;
        }
        PhysicsPipeline pipeline = SubLevelPhysicsSystem.require(level).getPipeline();
        Vector3d site = site(root);
        root.logicalPose().rotationPoint().set(centre);
        pipeline.teleport(root, site, new Quaterniond());
        pipeline.resetVelocity(root);
        root.updateLastPose();
        root.updateBoundingBox();
        ROOTS.put(root, anchor(root, site, centre, new Quaterniond()));
        hold(root);
        PRESENTED.put(root, worn);
        Pose3d rootPose = scaled(root);
        Set<ServerSubLevel> adopted = Collections.newSetFromMap(new IdentityHashMap<>());
        riders.forEach((rider, link) -> {
            Vector3dc mass = rider.getMassTracker().getCenterOfMass();
            Pose3d target = Detached.compose(rootPose, link);
            rider.logicalPose().rotationPoint().set(mass);
            pipeline.teleport(rider, target.transformPosition(new Vector3d(mass)), new Quaterniond(target.orientation()));
            pipeline.resetVelocity(rider);
            rider.updateLastPose();
            rider.updateBoundingBox();
            adopted.add(rider);
            pin(rider);
        });
        if (!adopted.isEmpty()) RIDERS.put(root, adopted);
        PHYSICAL.put(root, new Pose3d(root.logicalPose()));
        for (ServerSubLevel rider : adopted) {
            PHYSICAL.put(rider, new Pose3d(rider.logicalPose()));
            MEMBERS.put(rider, root);
        }
        show(root);
        adopted.forEach(Hosted::show);
        root.updateLastPose();
        root.updateBoundingBox();
        for (ServerSubLevel rider : adopted) {
            rider.updateLastPose();
            rider.updateBoundingBox();
        }
        watching.follow(root);
        audiences.forEach((rider, audience) -> audience.follow(rider));
        replaced.accept(detached, root);
        return root;
    }

    private record Audience(Set<UUID> players, BoundingBox3i bounds) {
        static Audience of(ServerSubLevel body) {
            return new Audience(Set.copyOf(body.getTrackingPlayers()), new BoundingBox3i(body.lastNetworkedBoundingBox()));
        }

        void follow(ServerSubLevel body) {
            body.getTrackingPlayers().addAll(players);
            body.lastNetworkedBoundingBox().set(bounds);
        }
    }

    private static void restore(ServerSubLevel released, ServerSubLevel parent, Pose3d relative) {
        ServerSubLevel child = Detached.adopt(released);
        if (child == null) return;
        Detached.attach(child, parent, relative);
        Detached.rules(child, Rules.EDITABLE);
    }

    public static @Nullable ServerSubLevel unhost(ServerSubLevel root) {
        Long joint = ROOTS.get(root);
        if (joint == null || root.isRemoved()) return null;
        long scene = RapierBridge.sceneHandle(root.getLevel());
        RapierBridge.removeConstraint(scene, joint);
        ANCHORS.remove(root);
        SLIPS.remove(root);
        RapierBridge.resyncMass(root);
        for (ServerSubLevel rider : RIDERS.getOrDefault(root, Set.of())) unpin(scene, rider);
        Pose3d shown = PRESENTED.get(root);
        Map<ServerSubLevel, Pose3d> relatives = new LinkedHashMap<>();
        for (ServerSubLevel member : members(root)) relatives.put(member, relative(root, member));
        List<Map.Entry<ServerSubLevel, Pose3d>> adopted = new ArrayList<>();
        BROKEN.remove(root.getUniqueId());
        for (Map.Entry<ServerSubLevel, Pose3d> entry : relatives.entrySet()) {
            BROKEN.remove(entry.getKey().getUniqueId());
            ServerSubLevel child = Detached.adopt(entry.getKey());
            if (child == null) LogUtils.getLogger().warn("Hosted member {} could not fold back", entry.getKey().getUniqueId());
            else adopted.add(Map.entry(child, entry.getValue()));
        }
        ServerSubLevel detached = Detached.adopt(root);
        ROOTS.remove(root);
        PRESENTED.remove(root);
        PHYSICAL.remove(root);
        MOTION.remove(root);
        MOVED.remove(root);
        LOAD.remove(root);
        PUSH.remove(root);
        TWIST_LOAD.remove(root);
        TWIST.remove(root);
        AIR_MOMENTS.remove(root);
        AERO_MOMENTS.remove(root);
        FLOW.remove(root);
        THRUST.remove(root);
        RIDERS.remove(root);
        relatives.keySet().forEach(MEMBERS::remove);
        relatives.keySet().forEach(PHYSICAL::remove);
        if (detached == null) {
            LogUtils.getLogger().warn("Hosted root {} could not fold back", root.getUniqueId());
            return null;
        }
        if (shown != null) {
            detached.logicalPose().set(shown);
            detached.updateLastPose();
        }
        for (Map.Entry<ServerSubLevel, Pose3d> entry : adopted) {
            Detached.attach(entry.getKey(), detached, entry.getValue());
            Detached.rules(entry.getKey(), Rules.EDITABLE);
        }
        replaced.accept(root, detached);
        return detached;
    }

    public static List<ServerSubLevel> members(ServerSubLevel root) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(root.getLevel());
        if (container == null || !ROOTS.containsKey(root)) return List.of();
        Set<UUID> seen = new HashSet<>();
        Deque<UUID> queue = new ArrayDeque<>();
        List<ServerSubLevel> members = new ArrayList<>();
        seen.add(root.getUniqueId());
        queue.add(root.getUniqueId());
        for (ServerSubLevel rider : RIDERS.getOrDefault(root, Set.of())) {
            if (rider.isRemoved() || !seen.add(rider.getUniqueId())) continue;
            members.add(rider);
            queue.add(rider.getUniqueId());
        }
        while (!queue.isEmpty()) {
            for (UUID next : ConstraintRefresh.neighbours(queue.poll())) {
                if (!seen.add(next) || !(container.getSubLevel(next) instanceof ServerSubLevel member)
                        || member.isRemoved()) continue;
                members.add(member);
                queue.add(next);
            }
        }
        return members;
    }

    public static Pose3d relative(ServerSubLevel root, ServerSubLevel member) {
        return Detached.relative(scaled(root), scaled(member));
    }

    private static Pose3d scaled(ServerSubLevel subLevel) {
        Pose3d pose = physical(subLevel);
        pose.scale().set(ScaleState.getServerScale(subLevel));
        return pose;
    }

    public static <T> List<T> visible(List<T> all) {
        List<T> shown = new ArrayList<>(all.size());
        for (T subLevel : all) {
            if (!(subLevel instanceof SubLevel candidate) || !isHosted(candidate)) shown.add(subLevel);
        }
        return shown;
    }

    public static void loaded(@Nullable ServerSubLevel subLevel) {
        if (subLevel != null && !Detached.adopting(subLevel) && deep(subLevel)) GHOSTS.add(subLevel);
    }

    private static boolean deep(SubLevel subLevel) {
        return subLevel.logicalPose().position().y() < subLevel.getLevel().getMinBuildHeight() - DEEP;
    }

    public static void tick(ServerTickEvent.Post event) {
        if (!GHOSTS.isEmpty()) {
            for (ServerSubLevel ghost : List.copyOf(GHOSTS)) {
                LogUtils.getLogger().warn("Discarding stale saved copy of hosted body {}", ghost.getUniqueId());
                Detached.exorcise(ghost);
            }
            GHOSTS.clear();
        }
        PUSH.clear();
        PUSH.putAll(LOAD);
        LOAD.clear();
        TWIST.clear();
        TWIST.putAll(TWIST_LOAD);
        TWIST_LOAD.clear();
        AERO_MOMENTS.clear();
        AERO_MOMENTS.putAll(AIR_MOMENTS);
        AIR_MOMENTS.clear();
        THRUST.clear();
        THRUST.putAll(FLOW);
        FLOW.clear();
        AERO.clear();
        AERO.putAll(AIR);
        AIR.clear();
        STAGED.clear();
        if (ROOTS.isEmpty()) {
            MOTION.clear();
            MOVED.clear();
            return;
        }
        ROOTS.keySet().removeIf(ServerSubLevel::isRemoved);
        PRESENTED.keySet().retainAll(ROOTS.keySet());
        MOTION.keySet().retainAll(MOVED);
        MOVED.retainAll(ROOTS.keySet());
        PHYSICAL.keySet().removeIf(ServerSubLevel::isRemoved);
        RIDERS.keySet().retainAll(ROOTS.keySet());
        RIDERS.values().forEach(riders -> riders.removeIf(ServerSubLevel::isRemoved));
        MEMBERS.clear();
        for (ServerSubLevel root : ROOTS.keySet()) {
            Detached.syncBounds(root);
            boolean still = !MOVED.contains(root);
            if (still) root.updateLastPose();
            for (ServerSubLevel member : members(root)) {
                MEMBERS.put(member, root);
                Detached.syncBounds(member);
                if (still) member.updateLastPose();
                RIDERS.computeIfAbsent(root, ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(member);
            }
            reconcilePins(root);
        }
        MOVED.clear();
        PINS.keySet().removeIf(ServerSubLevel::isRemoved);
        ANCHORS.keySet().removeIf(ServerSubLevel::isRemoved);
        SLIPS.keySet().retainAll(ANCHORS.keySet());
        for (ServerSubLevel body : List.copyOf(ANCHORS.keySet())) if (anchored(body)) settle(body);
    }

    public static boolean anchored(@Nullable SubLevel subLevel) {
        return subLevel instanceof ServerSubLevel body && ANCHORS.containsKey(body)
                && (ROOTS.containsKey(body) || PINS.containsKey(body));
    }

    public static MassData solverMass(ServerSubLevel subLevel, MassData data) {
        return anchored(subLevel) ? new AnchoredMassData(data) : data;
    }

    public static @Nullable AnchorError anchorError(ServerSubLevel body) {
        return SLIPS.get(body);
    }

    public static List<JointError> jointErrors(ServerSubLevel root) {
        if (!ROOTS.containsKey(root)) return List.of();
        Map<UUID, ServerSubLevel> bodies = new HashMap<>();
        bodies.put(root.getUniqueId(), root);
        for (ServerSubLevel member : members(root)) bodies.put(member.getUniqueId(), member);
        List<JointError> errors = new ArrayList<>();
        for (ConstraintRefresh.Link link : ConstraintRefresh.links(bodies.keySet())) {
            ServerSubLevel first = bodies.get(link.bodyA());
            ServerSubLevel second = bodies.get(link.bodyB());
            PhysicsConstraintConfiguration<?> configuration = link.configuration();
            if (!(configuration instanceof RotaryConstraintConfiguration)
                    && !(configuration instanceof FixedConstraintConfiguration)) continue;
            Pose3d a = physical(first);
            Pose3d b = physical(second);
            double gap = physicalPoint(first, a, new Vector3d(ConstraintConfigurations.pos1(configuration)))
                    .distance(physicalPoint(second, b, new Vector3d(ConstraintConfigurations.pos2(configuration))));
            double axis = Double.NaN;
            if (configuration instanceof RotaryConstraintConfiguration rotary) {
                Vector3d one = a.orientation().transform(new Vector3d(rotary.normal1())).normalize();
                Vector3d two = b.orientation().transform(new Vector3d(rotary.normal2())).normalize();
                axis = Math.acos(Math.max(-1.0D, Math.min(1.0D, one.dot(two))));
            }
            errors.add(new JointError(link.bodyA(), link.bodyB(), gap, axis));
        }
        return errors;
    }

    private static void hold(ServerSubLevel body) {
        if (body.isRemoved()) return;
        RapierBridge.resyncMass(body);
        settle(body);
        SLIPS.remove(body);
    }

    private static void settle(ServerSubLevel body) {
        Anchor anchor = ANCHORS.get(body);
        if (anchor == null || body.isRemoved() || !RapierBridge.isLive(body)) return;
        double[] state = RapierBridge.physicalState(body);
        if (state == null) return;
        double scale = ScaleState.getServerScale(body);
        if (!Double.isFinite(scale) || scale <= 0.0D) scale = 1.0D;
        Vector3d arm = new Vector3d(anchor.plot()).sub(body.logicalPose().rotationPoint()).mul(scale);
        Quaterniond orientation = new Quaterniond(state[3], state[4], state[5], state[6]).normalize();
        Vector3d point = orientation.transform(new Vector3d(arm)).add(state[0], state[1], state[2]);
        double distance = point.distance(anchor.world());
        Quaterniond turn = new Quaterniond(anchor.orientation()).conjugate().mul(orientation).normalize();
        double angle = 2.0D * Math.acos(Math.min(1.0D, Math.abs(turn.w())));
        double speed = Math.sqrt(state[7] * state[7] + state[8] * state[8] + state[9] * state[9]);
        double spin = Math.sqrt(state[10] * state[10] + state[11] * state[11] + state[12] * state[12]);
        AnchorError error = new AnchorError(distance, angle, speed, spin);
        if (!error.finite()) return;
        SLIPS.put(body, error);
        if (distance <= SLIP && angle <= TURN && speed <= REST && spin <= REST) return;
        Quaterniond held = new Quaterniond(anchor.orientation()).normalize();
        Vector3d position = held.transform(new Vector3d(arm)).negate().add(anchor.world());
        RapierBridge.settle(body, position, held, state);
        Pose3d physical = PHYSICAL.get(body);
        if (physical != null) {
            physical.position().set(position);
            physical.orientation().set(held);
        }
    }

    public static boolean adoptable(ServerSubLevel root, ServerSubLevel body) {
        return ROOTS.containsKey(root) && PRESENTED.containsKey(root) && body != root && !body.isRemoved()
                && rootOf(body) == null && !Detached.isDetached(body) && body.getLevel() == root.getLevel()
                && body.getMassTracker().getCenterOfMass() != null;
    }

    public static boolean adopt(ServerSubLevel root, ServerSubLevel body) {
        if (!adoptable(root, body)) return false;
        Vector3d position = new Vector3d(body.logicalPose().position());
        Quaterniond orientation = new Quaterniond(body.logicalPose().orientation());
        ServerSubLevelContainer container = SubLevelContainer.getContainer(body.getLevel());
        if (container != null) container.trackingSystem().onSubLevelRemoved(body, SubLevelRemovalReason.REMOVED);
        RIDERS.computeIfAbsent(root, ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(body);
        MEMBERS.put(body, root);
        PhysicsPipeline pipeline = SubLevelPhysicsSystem.require(root.getLevel()).getPipeline();
        pipeline.teleport(body, position, orientation);
        pipeline.resetVelocity(body);
        show(body);
        body.updateLastPose();
        body.updateBoundingBox();
        reconcilePins(root);
        return true;
    }

    public static boolean release(Collection<ServerSubLevel> parts) {
        if (parts.isEmpty()) return false;
        ServerSubLevel root = rootOf(parts.iterator().next());
        if (root == null || !PRESENTED.containsKey(root)) return false;
        Set<UUID> leaving = new HashSet<>();
        for (ServerSubLevel part : parts) {
            if (part == root || part.isRemoved() || rootOf(part) != root) return false;
            leaving.add(part.getUniqueId());
        }
        for (ServerSubLevel part : parts) {
            if (!leaving.containsAll(ConstraintRefresh.neighbours(part.getUniqueId()))) return false;
        }
        PhysicsPipeline pipeline = SubLevelPhysicsSystem.require(root.getLevel()).getPipeline();
        long scene = RapierBridge.sceneHandle(root.getLevel());
        Map<ServerSubLevel, Freed> freed = new LinkedHashMap<>();
        for (ServerSubLevel part : parts) {
            freed.put(part, new Freed(presented(part), ScaleState.getServerScale(part) * frameScale(root),
                    new Vector3d(pipeline.getLinearVelocity(part, new Vector3d())),
                    new Vector3d(pipeline.getAngularVelocity(part, new Vector3d()))));
        }
        Set<ServerSubLevel> riders = RIDERS.get(root);
        for (ServerSubLevel part : parts) {
            unpin(scene, part);
            if (riders != null) riders.remove(part);
            MEMBERS.remove(part);
            PHYSICAL.remove(part);
            BROKEN.remove(part.getUniqueId());
        }
        freed.forEach((part, state) -> {
            pipeline.teleport(part, state.shown().position(), state.shown().orientation());
            part.logicalPose().position().set(state.shown().position());
            part.logicalPose().orientation().set(state.shown().orientation());
            pipeline.resetVelocity(part);
            pipeline.addLinearAndAngularVelocity(part, state.linear(), state.angular());
            if (!ScaleBounds.same(state.scale(), ScaleState.getServerScale(part)))
                Pym.resize().request(part).scaleTo(state.scale()).immediate().submit();
            part.updateLastPose();
            part.updateBoundingBox();
            part.getTrackingPlayers().clear();
        });
        reconcilePins(root);
        return true;
    }

    public static void jointAttached(ServerSubLevel subLevel) {
        ServerSubLevel owner = rootOf(subLevel);
        if (owner != null) reconcilePins(owner);
    }

    private static void reconcilePins(ServerSubLevel root) {
        if (root.isRemoved()) return;
        List<ServerSubLevel> all = new ArrayList<>(RIDERS.getOrDefault(root, Set.of()));
        all.removeIf(member -> member.isRemoved() || rootOf(member) != root);
        all.sort(Comparator.comparing(ServerSubLevel::getUniqueId));
        Map<UUID, ServerSubLevel> byId = new HashMap<>();
        byId.put(root.getUniqueId(), root);
        for (ServerSubLevel member : all) byId.put(member.getUniqueId(), member);
        Set<UUID> visited = new HashSet<>();
        List<ServerSubLevel> starts = new ArrayList<>();
        starts.add(root);
        starts.addAll(all);
        long scene = RapierBridge.sceneHandle(root.getLevel());
        Map<UUID, Set<UUID>> rigid = rigidLinks(byId.keySet());
        for (ServerSubLevel start : starts) {
            if (!visited.add(start.getUniqueId())) continue;
            List<ServerSubLevel> component = new ArrayList<>();
            Deque<ServerSubLevel> todo = new ArrayDeque<>();
            todo.add(start);
            while (!todo.isEmpty()) {
                ServerSubLevel at = todo.removeFirst();
                component.add(at);
                for (UUID id : ConstraintRefresh.neighbours(at.getUniqueId())) {
                    ServerSubLevel next = byId.get(id);
                    if (next != null && visited.add(id)) todo.add(next);
                }
            }
            ServerSubLevel keep = null;
            if (start != root) {
                keep = component.stream().filter(PINS::containsKey).findFirst().orElse(start);
                if (!PINS.containsKey(keep)) pin(keep);
                if (!PINS.containsKey(keep)) continue;
            }
            Set<UUID> held = new HashSet<>();
            Deque<UUID> spread = new ArrayDeque<>();
            UUID base = keep == null ? root.getUniqueId() : keep.getUniqueId();
            held.add(base);
            spread.add(base);
            while (!spread.isEmpty()) {
                for (UUID id : rigid.getOrDefault(spread.removeFirst(), Set.of())) if (held.add(id)) spread.add(id);
            }
            for (ServerSubLevel member : component) {
                if (member == keep || member == root) continue;
                if (held.contains(member.getUniqueId())) pin(member);
                else unpin(scene, member);
            }
        }
    }

    private static Map<UUID, Set<UUID>> rigidLinks(Set<UUID> bodies) {
        Map<UUID, Set<UUID>> rigid = new HashMap<>();
        for (ConstraintRefresh.Link link : ConstraintRefresh.links(bodies)) {
            if (!(link.configuration() instanceof FixedConstraintConfiguration)) continue;
            rigid.computeIfAbsent(link.bodyA(), ignored -> new HashSet<>()).add(link.bodyB());
            rigid.computeIfAbsent(link.bodyB(), ignored -> new HashSet<>()).add(link.bodyA());
        }
        return rigid;
    }

    private static void pin(ServerSubLevel rider) {
        if (rider.isRemoved() || PINS.containsKey(rider)) return;
        Vector3dc mass = rider.getMassTracker().getCenterOfMass();
        if (mass == null) return;
        Pose3d pose = scaled(rider);
        Vector3d world = pose.transformPosition(new Vector3d(mass));
        PINS.put(rider, anchor(rider, world, mass, pose.orientation()));
        hold(rider);
    }

    private static long anchor(ServerSubLevel body, Vector3dc world, Vector3dc plot, Quaterniondc orientation) {
        ANCHORS.put(body, new Anchor(new Vector3d(plot), new Vector3d(world), new Quaterniond(orientation)));
        return RapierBridge.pinToWorld(body, world, ScaleFrame.toBodyMetric(body, plot), orientation);
    }

    public static void recentred(ServerSubLevel body) {
        Anchor anchor = ANCHORS.get(body);
        Map<ServerSubLevel, Long> pins = ROOTS.containsKey(body) ? ROOTS : PINS.containsKey(body) ? PINS : null;
        if (anchor == null || pins == null || body.isRemoved()) return;
        long stale = pins.get(body);
        pins.put(body, RapierBridge.pinToWorld(body, anchor.world(), ScaleFrame.toBodyMetric(body, anchor.plot()),
                anchor.orientation()));
        RapierBridge.removeConstraint(RapierBridge.sceneHandle(body.getLevel()), stale);
        hold(body);
    }

    private static void unpin(long scene, ServerSubLevel rider) {
        Long pin = PINS.remove(rider);
        ANCHORS.remove(rider);
        SLIPS.remove(rider);
        if (pin != null && !rider.isRemoved()) {
            RapierBridge.removeConstraint(scene, pin);
            RapierBridge.resyncMass(rider);
        }
    }

    public static void stopped(ServerStoppedEvent event) {
        ROOTS.clear();
        MEMBERS.clear();
        PRESENTED.clear();
        PHYSICAL.clear();
        MOTION.clear();
        MOVED.clear();
        LOAD.clear();
        PUSH.clear();
        TWIST_LOAD.clear();
        TWIST.clear();
        AIR_MOMENTS.clear();
        AERO_MOMENTS.clear();
        STAGED.clear();
        FLOW.clear();
        THRUST.clear();
        AIR.clear();
        AERO.clear();
        RIDERS.clear();
        PINS.clear();
        ANCHORS.clear();
        SLIPS.clear();
        GHOSTS.clear();
        BROKEN.clear();
    }

    private record Freed(Pose3d shown, double scale, Vector3d linear, Vector3d angular) {}

    private record Anchor(Vector3d plot, Vector3d world, Quaterniond orientation) {}

    public record AnchorError(double distance, double angle, double speed, double spin) {
        public boolean finite() {
            return Double.isFinite(distance) && Double.isFinite(angle) && Double.isFinite(speed) && Double.isFinite(spin);
        }
    }

    public record JointError(UUID first, UUID second, double gap, double axis) {}

    public record Thrust(Vector3d impulse, Vector3d airflowDirection, double airflow, Vector3d position) {}

    public record Aero(Matrix3d drag, Vector3d lift) {}

    public record AeroMoment(Matrix3d drag, Vector3d lift, Matrix3d spin) {}

    private record Moments(Vector3d reference, Matrix3d drag, Vector3d lift, Matrix3d spin) {}

    private record Staged(Object propeller, Vector3d position, Vector3d applied, Vector3d full, Vector3d airflowDirection,
                          double airflow) {}

    private record Motion(Vector3d linear, Vector3d angular) {
        static Motion between(Pose3dc before, Pose3dc after) {
            Vector3d linear = new Vector3d(after.position()).sub(before.position()).mul(20.0D);
            Quaterniond turn = new Quaterniond(after.orientation()).mul(new Quaterniond(before.orientation()).conjugate());
            if (turn.w < 0.0D) turn.set(-turn.x, -turn.y, -turn.z, -turn.w);
            Vector3d angular = new Vector3d(turn.x, turn.y, turn.z);
            if (angular.lengthSquared() <= 1.0E-15D) angular.mul(2.0D / turn.w);
            else angular.normalize(2.0D * org.joml.Math.safeAcos(turn.w));
            return new Motion(linear, angular.mul(20.0D));
        }
    }

    private Hosted() {}
}
