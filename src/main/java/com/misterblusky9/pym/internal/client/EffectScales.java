package com.misterblusky9.pym.internal.client;

import com.misterblusky9.pym.internal.network.EffectScalePayload;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

public final class EffectScales {
    private static final int LIMIT = 256;

    private static final Map<Vec3, Double> PENDING = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Vec3, Double> eldest) {
            return size() > LIMIT;
        }
    };

    public static void accept(EffectScalePayload payload) {
        PENDING.put(new Vec3(payload.x(), payload.y(), payload.z()), payload.scale());
    }

    public static double take(double x, double y, double z) {
        Double scale = PENDING.remove(new Vec3(x, y, z));
        return scale == null ? 1.0D : scale;
    }

    public static void play(double scale, Runnable effect) {
        try (ParticleEmitterSource.Scope ignored = ParticleEmitterSource.push(scale)) {
            SoundPitch.withSentScale(scale, effect);
        }
    }

    private EffectScales() {}
}
