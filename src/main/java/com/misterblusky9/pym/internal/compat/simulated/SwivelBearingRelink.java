package com.misterblusky9.pym.internal.compat.simulated;

import com.misterblusky9.pym.api.Relinks;
import com.misterblusky9.pym.internal.compat.simulated.mixin.SwivelBearingAccess;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.UUID;

public final class SwivelBearingRelink {
    public static boolean relink(BlockEntity blockEntity, Map<UUID, Relinks.Target> moved) {
        if (!(blockEntity instanceof SwivelBearingBlockEntity swivel) || swivel.getSubLevelID() == null) return false;
        Relinks.Target target = moved.get(swivel.getSubLevelID());
        if (target == null) return false;
        ((SwivelBearingAccess) swivel).pym$removeHandle();
        swivel.setSubLevelID(target.id());
        if (swivel.getPlatePos() != null) swivel.setPlatePos(target.apply(swivel.getPlatePos()));
        return true;
    }

    private SwivelBearingRelink() {}
}
