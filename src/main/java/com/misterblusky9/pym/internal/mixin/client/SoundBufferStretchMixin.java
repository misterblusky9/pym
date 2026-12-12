package com.misterblusky9.pym.internal.mixin.client;

import com.misterblusky9.pym.internal.client.StretchedSounds;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferStretchMixin implements StretchedSounds.Holder {
    @Unique
    private StretchedSounds pym$stretched;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void pym$createStretched(ResourceProvider resources, CallbackInfo ci) {
        this.pym$stretched = new StretchedSounds(resources);
    }

    @Inject(method = "clear", at = @At("TAIL"))
    private void pym$clearStretched(CallbackInfo ci) {
        this.pym$stretched.clear();
    }

    @Override
    public StretchedSounds pym$stretched() {
        return this.pym$stretched;
    }
}
