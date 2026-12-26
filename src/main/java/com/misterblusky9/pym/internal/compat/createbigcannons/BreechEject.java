package com.misterblusky9.pym.internal.compat.createbigcannons;


import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.entity.EntityScaleTracker;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.function.BooleanSupplier;

public final class BreechEject {
    private static final double BLOCK_PER_ITEM = 4.0D;

    private record Leaving(Entity item, double size) {}

    private static final ThreadLocal<Leaving> LEAVING = new ThreadLocal<>();

    public static double size(double scale) {
        return FireScale.shrunk(scale) ? Math.min(1.0D, scale * BLOCK_PER_ITEM) : 1.0D;
    }

    public static boolean eject(Entity item, double scale, BooleanSupplier add) {
        if (!FireScale.shrunk(scale) || !EntityScaleTracker.supports(item)) return add.getAsBoolean();
        double size = size(scale);
        EntityScaleTracker.set(item, size, 0);
        item.setDeltaMovement(item.getDeltaMovement().scale(1.0D / size));
        LEAVING.set(new Leaving(item, size));
        try {
            return add.getAsBoolean();
        } finally {
            LEAVING.remove();
        }
    }

    static void onJoin(EntityJoinLevelEvent event) {
        Leaving leaving = LEAVING.get();
        if (leaving == null || leaving.item() != event.getEntity()
                || ScaleBounds.same(leaving.size(), EntityScaleTracker.target(leaving.item()))) return;
        EntityScaleTracker.set(leaving.item(), leaving.size(), 0);
    }

    private BreechEject() {}
}
