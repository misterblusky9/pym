package com.misterblusky9.pym.internal.client;

import com.misterblusky9.pym.internal.extension.PymExtensions;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinhelpers.camera.new_camera_types.SableCameraTypes;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class ContraptionCamera {
    public static boolean active() {
        CameraType type = Minecraft.getInstance().options.getCameraType();
        return type == SableCameraTypes.SUB_LEVEL_VIEW || type == SableCameraTypes.SUB_LEVEL_VIEW_UNLOCKED;
    }

    public static @Nullable ClientSubLevel gluedFocus() {
        ClientSubLevel seat = seat();
        if (seat == null) return null;

        Collection<ClientSubLevel> glued = gluedTo(seat);
        if (glued.size() < 2) return null;

        ClientSubLevel focus = seat;
        for (ClientSubLevel part : glued) {
            if (larger(part, focus)) focus = part;
        }
        return focus;
    }

    public static Set<SubLevel> wholeCraft(SubLevel origin) {
        Set<SubLevel> craft = new HashSet<>();
        ArrayDeque<SubLevel> open = new ArrayDeque<>();
        craft.add(origin);
        open.add(origin);
        while (!open.isEmpty()) {
            SubLevel part = open.removeFirst();
            for (SubLevel jointed : SubLevelHelper.getConnectedChain(part)) {
                if (craft.add(jointed)) open.addLast(jointed);
            }
            for (SubLevel glued : gluedTo(part)) {
                if (craft.add(glued)) open.addLast(glued);
            }
        }
        return craft;
    }

    public static double halfDiagonal(SubLevel subLevel) {
        var bounds = subLevel.getPlot().getBoundingBox();
        double x = bounds.maxX() - bounds.minX();
        double y = bounds.maxY() - bounds.minY();
        double z = bounds.maxZ() - bounds.minZ();
        return Math.sqrt(x * x + y * y + z * z) * 0.5D;
    }

    private static @Nullable ClientSubLevel seat() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.cameraEntity == null || !active()) return null;
        Entity vehicle = minecraft.cameraEntity.getVehicle();
        if (vehicle == null) return null;
        return Sable.HELPER.getContaining(minecraft.level, vehicle.position()) instanceof ClientSubLevel seat
                && !seat.isRemoved() ? seat : null;
    }

    private static Collection<ClientSubLevel> gluedTo(SubLevel origin) {
        Set<ClientSubLevel> parts = new LinkedHashSet<>();
        SubLevelContainer container = SubLevelContainer.getContainer(origin.getLevel());
        if (container == null) return parts;
        for (UUID id : PymExtensions.massCouplingGraph(container).component(origin.getUniqueId())) {
            if (container.getSubLevel(id) instanceof ClientSubLevel part && !part.isRemoved()) parts.add(part);
        }
        return parts;
    }

    private static boolean larger(ClientSubLevel candidate, ClientSubLevel current) {
        int order = Double.compare(worldSize(candidate), worldSize(current));
        return order != 0 ? order > 0 : candidate.getUniqueId().compareTo(current.getUniqueId()) > 0;
    }

    private static double worldSize(ClientSubLevel subLevel) {
        return halfDiagonal(subLevel) * subLevel.logicalPose().scale().x();
    }

    private ContraptionCamera() {}
}
