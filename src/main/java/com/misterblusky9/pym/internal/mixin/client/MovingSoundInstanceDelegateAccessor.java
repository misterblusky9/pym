package com.misterblusky9.pym.internal.mixin.client;

import dev.ryanhcode.sable.sound.MovingSoundInstanceDelegate;
import dev.ryanhcode.sable.sublevel.SubLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = MovingSoundInstanceDelegate.class, remap = false)
public interface MovingSoundInstanceDelegateAccessor {
    @Accessor("subLevel")
    SubLevel pym$subLevel();
}
