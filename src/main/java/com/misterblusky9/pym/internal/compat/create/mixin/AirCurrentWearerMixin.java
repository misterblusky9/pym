package com.misterblusky9.pym.internal.compat.create.mixin;

import com.misterblusky9.pym.api.Hosted;
import com.simibubi.create.content.kinetics.fan.AirCurrent;
import com.simibubi.create.content.kinetics.fan.IAirCurrentSource;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = AirCurrent.class, remap = false)
public abstract class AirCurrentWearerMixin {
    @Shadow @Final public IAirCurrentSource source;
    @Shadow protected List<Entity> caughtEntities;

    @Inject(method = "findEntities", at = @At("RETURN"), remap = false)
    private void pym$spareWearer(CallbackInfo ci) {
        if (this.caughtEntities.isEmpty()) return;
        Level level = this.source.getAirCurrentWorld();
        if (level == null) return;
        SubLevel subLevel = Sable.HELPER.getContaining(level, this.source.getAirCurrentPos());
        if (subLevel == null) return;
        List<Entity> kept = new ArrayList<>(this.caughtEntities);
        if (kept.removeIf(entity -> Hosted.wornBy(subLevel, entity))) this.caughtEntities = kept;
    }
}
