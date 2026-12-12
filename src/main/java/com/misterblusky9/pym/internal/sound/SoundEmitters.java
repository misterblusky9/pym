package com.misterblusky9.pym.internal.sound;

import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public final class SoundEmitters {
    private static final double EXACT = 1.0E-5D;
    private static final double PROBE = 1.0E-3D;

    public static Entity at(Level level, double x, double y, double z, SoundSource source) {
        if (level == null || !madeByEntities(source)) return null;
        AABB probe = new AABB(x - PROBE, y - PROBE, z - PROBE, x + PROBE, y + PROBE, z + PROBE);
        Entity best = null;
        double closest = Double.POSITIVE_INFINITY;
        for (Entity entity : level.getEntities((Entity) null, probe, entity ->
                Math.abs(entity.getX() - x) < EXACT && Math.abs(entity.getZ() - z) < EXACT)) {
            double distance = Math.abs(entity.getY() - y);
            if (distance >= closest) continue;
            best = entity;
            closest = distance;
        }
        return best;
    }

    private static boolean madeByEntities(SoundSource source) {
        return source == SoundSource.PLAYERS || source == SoundSource.HOSTILE || source == SoundSource.NEUTRAL;
    }

    private SoundEmitters() {}
}
