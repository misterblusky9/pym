package com.misterblusky9.pym.internal.mixin.sable;

import com.misterblusky9.pym.internal.physics.PlotTickOrder;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ServerLevelPlot.class, remap = false)
public abstract class PlotTickOrderMixin {
    @Inject(method = "save", at = @At("RETURN"), remap = false)
    private void pym$keepTickOrder(CallbackInfoReturnable<CompoundTag> cir) {
        PlotTickOrder.store((ServerLevelPlot) (Object) this, cir.getReturnValue());
    }

    @Inject(method = "load", at = @At("RETURN"), remap = false)
    private void pym$restoreTickOrder(CompoundTag tag, CallbackInfo ci) {
        PlotTickOrder.restore((ServerLevelPlot) (Object) this, tag);
    }
}
