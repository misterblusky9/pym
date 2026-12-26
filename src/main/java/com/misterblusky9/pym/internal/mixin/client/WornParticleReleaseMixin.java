package com.misterblusky9.pym.internal.mixin.client;

import com.misterblusky9.pym.internal.client.WornParticles;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.util.RandomSource;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = Particle.class, priority = 1100)
public abstract class WornParticleReleaseMixin implements WornParticles.Releasable {
    @Shadow @Final protected ClientLevel level;
    @Shadow @Final protected RandomSource random;
    @Shadow public double x;
    @Shadow public double y;
    @Shadow public double z;
    @Shadow protected double xo;
    @Shadow protected double yo;
    @Shadow protected double zo;
    @Shadow protected double xd;
    @Shadow protected double yd;
    @Shadow protected double zd;
    @Shadow(remap = false) @Final private Vector3d sable$inheritedVelocity;
    @Shadow(remap = false) private ClientSubLevel sable$trackingSubLevel;
    @Shadow(remap = false) private Vector3d sable$localTrackingAnchor;

    @Shadow public abstract void setPos(double x, double y, double z);

    @Override
    public void pym$releaseFromWorn() {
        ClientSubLevel mirror = this.sable$trackingSubLevel;
        Particle self = (Particle) (Object) this;
        if (mirror == null || mirror.isRemoved() || WornParticles.staysAttached(self)
                || !WornParticles.worn(this.level, mirror)) return;

        Vector3d local = mirror.logicalPose().transformPositionInverse(new Vector3d(this.x, this.y, this.z));
        Vector3d end = mirror.logicalPose().transformPosition(new Vector3d(local));
        Vector3d start = mirror.lastPose().transformPosition(new Vector3d(local));
        Vector3d carry = new Vector3d(end).sub(start);
        if (!carry.isFinite() || carry.lengthSquared() > WornParticles.MAX_CARRY_PER_TICK * WornParticles.MAX_CARRY_PER_TICK) {
            carry.zero();
            start.set(end);
        }

        double t = this.random.nextDouble();
        Vector3d born = new Vector3d(start).fma(t, carry);
        this.xd += carry.x;
        this.yd += carry.y;
        this.zd += carry.z;

        this.setPos(born.x + this.xd * (1.0D - t), born.y + this.yd * (1.0D - t), born.z + this.zd * (1.0D - t));
        this.xo = born.x - this.xd * t;
        this.yo = born.y - this.yd * t;
        this.zo = born.z - this.zd * t;

        this.sable$trackingSubLevel = null;
        this.sable$localTrackingAnchor = null;
        this.sable$inheritedVelocity.zero();
    }
}
