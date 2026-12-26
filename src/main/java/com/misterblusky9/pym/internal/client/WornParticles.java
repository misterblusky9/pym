package com.misterblusky9.pym.internal.client;

import com.misterblusky9.pym.api.Hosted;
import dev.ryanhcode.sable.api.particle.ParticleSubLevelKickable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.particle.FlameParticle;
import net.minecraft.client.particle.Particle;

public final class WornParticles {
    public static final double MAX_CARRY_PER_TICK = 16.0D;

    public interface Releasable {
        void pym$releaseFromWorn();
    }

    public static void release(Particle particle) {
        ((Releasable) particle).pym$releaseFromWorn();
    }

    public static boolean staysAttached(Particle particle) {
        return particle instanceof FlameParticle
                || particle instanceof ParticleSubLevelKickable kickable && !kickable.sable$shouldKickFromTracking();
    }

    public static boolean worn(ClientLevel level, SubLevel subLevel) {
        for (AbstractClientPlayer player : level.players()) {
            if (Hosted.wornBy(subLevel, player)) return true;
        }
        return false;
    }

    private WornParticles() {}
}
