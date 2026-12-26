package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rbasamoyai.createbigcannons.effects.particles.smoke.QuickFiringBreechSmokeParticle;

@Mixin(value = QuickFiringBreechSmokeParticle.class, remap = false)
public abstract class BreechSmokeDirectionMixin {
    @Shadow @Final @Mutable private double particlesDx;
    @Shadow @Final @Mutable private double particlesDy;
    @Shadow @Final @Mutable private double particlesDz;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void pym$ventAlongCraft(
            ClientLevel level, double x, double y, double z, double dx, double dy, double dz, CallbackInfo ci
    ) {
        ClientSubLevel craft = Sable.HELPER.getContainingClient(new Vec3(x, y, z));
        if (craft == null || craft.isRemoved()) return;
        Vector3d vent = craft.logicalPose().orientation().transform(new Vector3d(dx, dy, dz));
        this.particlesDx = vent.x;
        this.particlesDy = vent.y;
        this.particlesDz = vent.z;
    }
}
