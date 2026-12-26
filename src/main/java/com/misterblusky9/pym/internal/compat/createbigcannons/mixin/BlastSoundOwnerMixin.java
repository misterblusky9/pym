package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.misterblusky9.pym.internal.client.OwnedSound;
import com.misterblusky9.pym.internal.client.SoundOwner;
import com.misterblusky9.pym.internal.client.SoundPitch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import rbasamoyai.createbigcannons.effects.sounds.SoundInstanceWrapper;

@Mixin(value = SoundInstanceWrapper.class, remap = false)
public abstract class BlastSoundOwnerMixin implements OwnedSound {
    @Unique
    private final SoundOwner pym$owner = new SoundOwner(SoundPitch.sentScale());

    @Override
    public SoundOwner pym$owner() {
        return this.pym$owner;
    }
}
