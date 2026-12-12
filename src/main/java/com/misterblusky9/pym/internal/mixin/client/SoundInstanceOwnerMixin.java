package com.misterblusky9.pym.internal.mixin.client;

import com.misterblusky9.pym.internal.client.OwnedSound;
import com.misterblusky9.pym.internal.client.SoundOwner;
import com.misterblusky9.pym.internal.client.SoundPitch;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSoundInstance.class)
public abstract class SoundInstanceOwnerMixin implements OwnedSound {
    @Unique
    private SoundOwner pym$owner;

    @Inject(
            method = "<init>(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/sounds/SoundSource;Lnet/minecraft/util/RandomSource;)V",
            at = @At("TAIL"))
    private void pym$rememberSentScale(ResourceLocation location, SoundSource source, RandomSource random, CallbackInfo ci) {
        this.pym$owner = new SoundOwner(SoundPitch.sentScale());
    }

    @Override
    public SoundOwner pym$owner() {
        return this.pym$owner;
    }
}
