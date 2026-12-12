package com.misterblusky9.pym.api;

import com.misterblusky9.pym.internal.scale.PlotBlockEntities;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

public final class Relinks {
    private static final List<Relinker> RELINKERS = new CopyOnWriteArrayList<>();

    public record Target(UUID id, Vec3i offset) {
        public BlockPos apply(BlockPos pos) {
            return pos.offset(offset);
        }

        boolean identity(UUID from) {
            return id.equals(from) && offset.equals(Vec3i.ZERO);
        }
    }

    public interface Relinker {
        boolean relink(BlockEntity blockEntity, Map<UUID, Target> moved);
    }

    public static void register(Relinker relinker) {
        RELINKERS.add(relinker);
    }

    public static int relink(Collection<ServerSubLevel> parts, Map<UUID, Target> moved) {
        if (RELINKERS.isEmpty() || moved.entrySet().stream().allMatch(entry -> entry.getValue().identity(entry.getKey())))
            return 0;
        int relinked = 0;
        for (ServerSubLevel part : parts) {
            for (BlockEntity blockEntity : PlotBlockEntities.of(part, BlockEntity.class)) {
                boolean changed = false;
                for (Relinker relinker : RELINKERS) changed |= relinker.relink(blockEntity, moved);
                if (!changed) continue;
                blockEntity.setChanged();
                relinked++;
            }
        }
        return relinked;
    }

    private Relinks() {}
}
