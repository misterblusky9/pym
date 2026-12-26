package com.misterblusky9.pym.internal.mixin.sable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Iterator;

@Mixin(value = SubLevelHeatMapManager.class, remap = false)
public abstract class SubLevelSplitRemovedSourceMixin {
    @Shadow
    @Final
    private ServerSubLevel subLevel;

    @WrapOperation(
            method = "split",
            at = @At(value = "INVOKE", target = "Ljava/util/Iterator;hasNext()Z", ordinal = 2),
            remap = false,
            require = 1
    )
    private boolean pym$stopOnceSourceRemoved(Iterator<?> fragments, Operation<Boolean> original) {
        return !this.subLevel.isRemoved() && original.call(fragments);
    }
}
