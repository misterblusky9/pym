package com.misterblusky9.pym.internal.compat.simulated.mixin;

import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = SwivelBearingBlockEntity.class, remap = false)
public interface SwivelBearingAccess {
    @Invoker(value = "removeHandle", remap = false)
    void pym$removeHandle();
}
