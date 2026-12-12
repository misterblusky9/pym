package com.misterblusky9.pym.internal.sound;

import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.api.ScaleBounds;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public final class SoundReach {
    private static final double CURVE = 0.5D;

    public static double of(double scale) {
        return !ScaleBounds.isValid(scale) || ScaleBounds.same(scale, ScaleBounds.FULL) ? 1.0D : Math.pow(scale, CURVE);
    }

    public static double sentFrom(Level level, double x, double y, double z, SoundSource source) {
        double scale = Pym.scale().at(level, BlockPos.containing(x, y, z));
        Entity emitter = source == null ? null : SoundEmitters.at(level, x, y, z, source);
        return extra(emitter == null ? scale : scale * Pym.entities().scaleOf(emitter));
    }

    public static double sentFrom(Entity entity) {
        return entity == null ? 1.0D
                : extra(Pym.scale().at(entity.level(), entity.blockPosition()) * Pym.entities().scaleOf(entity));
    }

    private static double extra(double scale) {
        return Math.max(1.0D, of(scale));
    }

    private SoundReach() {}
}
