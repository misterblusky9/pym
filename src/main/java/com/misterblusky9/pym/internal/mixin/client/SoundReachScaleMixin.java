package com.misterblusky9.pym.internal.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.client.HeardReach;
import com.misterblusky9.pym.internal.client.SoundPitch;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.Map;

@Mixin(SoundEngine.class)
public abstract class SoundReachScaleMixin {
    @Shadow
    @Final
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    @Unique
    private final Map<SoundInstance, HeardReach> pym$reaches = new IdentityHashMap<>();

    @ModifyExpressionValue(
            method = "play",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F"))
    private float pym$reachBySize(float volume, @Local(argsOnly = true) SoundInstance sound) {
        double reach = SoundPitch.reach(sound);
        if (sound.getAttenuation() == SoundInstance.Attenuation.LINEAR && !sound.isRelative()) {
            this.pym$reaches.put(sound, new HeardReach(volume * sound.getSound().getAttenuationDistance(), reach));
        }
        return (float) (volume * reach);
    }

    @Inject(method = "tickNonPaused", at = @At("TAIL"))
    private void pym$followReach(CallbackInfo ci) {
        this.pym$reaches.entrySet().removeIf(entry -> {
            ChannelAccess.ChannelHandle channel = this.instanceToChannel.get(entry.getKey());
            if (channel == null || channel.isStopped()) return true;
            HeardReach heard = entry.getValue();
            if (heard.changed(SoundPitch.reach(entry.getKey()))) {
                float blocks = heard.blocks();
                channel.execute(source -> source.linearAttenuation(blocks));
            }
            return false;
        });
    }
}
