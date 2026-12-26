package com.misterblusky9.pym.internal.compat.createbigcannons;


import com.misterblusky9.pym.internal.client.ParticleEmitterSource;
import com.misterblusky9.pym.internal.client.ParticleMotionScale;
import com.misterblusky9.pym.internal.client.SoundPitch;
import com.misterblusky9.pym.internal.mixin.client.ParticleMotionAccessor;
import net.minecraft.client.particle.Particle;
import net.minecraft.world.phys.Vec3;

public final class EffectSeed {
    public static double scale(Object seed) {
        double scale = ((ParticleMotionScale.Carrier) seed).pym$getEmissionScale();
        return FireScale.shrunk(scale) ? scale : 1.0D;
    }

    public static void tick(Object seed, Runnable tick) {
        double scale = scale(seed);
        if (!FireScale.shrunk(scale)) {
            tick.run();
            return;
        }
        try (ParticleEmitterSource.Scope ignored = ParticleEmitterSource.push(scale)) {
            SoundPitch.withSentScale(scale, tick);
        }
    }

    public static void restoreVelocity(Particle seed) {
        double scale = scale(seed);
        if (!FireScale.shrunk(scale)) return;
        ParticleMotionAccessor motion = (ParticleMotionAccessor) seed;
        motion.pym$setXd(motion.pym$getXd() / scale);
        motion.pym$setYd(motion.pym$getYd() / scale);
        motion.pym$setZd(motion.pym$getZd() / scale);
    }

    public static Vec3 offset(Object seed, double x, double y, double z) {
        double scale = scale(seed);
        ParticleMotionAccessor at = (ParticleMotionAccessor) seed;
        double cx = at.pym$getX();
        double cy = at.pym$getY();
        double cz = at.pym$getZ();
        return new Vec3(cx + (x - cx) * scale, cy + (y - cy) * scale, cz + (z - cz) * scale);
    }

    private EffectSeed() {}
}
