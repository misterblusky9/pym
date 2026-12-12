package com.misterblusky9.pym.internal.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Channel.class)
public interface ChannelSourceAccessor {
    @Accessor("source")
    int pym$source();
}
