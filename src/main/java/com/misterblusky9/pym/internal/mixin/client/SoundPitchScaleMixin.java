package com.misterblusky9.pym.internal.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.client.SoundPitch;
import com.misterblusky9.pym.internal.client.StretchedLoop;
import com.misterblusky9.pym.internal.client.StretchedSounds;
import com.misterblusky9.pym.internal.client.StretchedStream;
import com.mojang.blaze3d.audio.SoundBuffer;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Mixin(SoundEngine.class)
public abstract class SoundPitchScaleMixin {
    @Shadow
    @Final
    private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;

    @Shadow
    @Final
    private SoundBufferLibrary soundBuffers;

    @Unique
    private final Map<SoundInstance, StretchedLoop> pym$loops = new IdentityHashMap<>();

    @Unique
    private final Map<SoundInstance, StretchedStream.Tempo> pym$streams = new IdentityHashMap<>();

    @Unique
    private double pym$heardAt = Double.NaN;

    @Shadow
    private float calculatePitch(SoundInstance sound) {
        throw new AssertionError();
    }

    @ModifyExpressionValue(
            method = "calculatePitch",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getPitch()F"))
    private float pym$pitchByRelativeSize(float pitch, @Local(argsOnly = true) SoundInstance sound) {
        return pitch * SoundPitch.of(sound);
    }

    @WrapOperation(
            method = "play",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sounds/SoundBufferLibrary;getCompleteBuffer(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<SoundBuffer> pym$keepLength(
            SoundBufferLibrary buffers, ResourceLocation path, Operation<CompletableFuture<SoundBuffer>> original,
            @Local(argsOnly = true) SoundInstance sound
    ) {
        boolean loop = sound.isLooping() && sound.getDelay() == 0;
        int steps = SoundPitch.stretchSteps(sound);
        StretchedSounds stretched = ((StretchedSounds.Holder) buffers).pym$stretched();
        boolean known = steps == 0 && !loop || stretched.has(path);
        if (loop && known && !sound.isRelative()) this.pym$loops.put(sound, new StretchedLoop(steps));
        return steps == 0 || !known ? original.call(buffers, path) : stretched.get(path, steps, loop);
    }

    @WrapOperation(
            method = "play",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/sounds/SoundInstance;getStream(Lnet/minecraft/client/sounds/SoundBufferLibrary;Lnet/minecraft/client/resources/sounds/Sound;Z)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<AudioStream> pym$keepTempo(
            SoundInstance sound, SoundBufferLibrary buffers, Sound resolved, boolean loop,
            Operation<CompletableFuture<AudioStream>> original
    ) {
        CompletableFuture<AudioStream> stream = original.call(sound, buffers, resolved, loop);
        if (!SoundPitch.followsSize(sound)) return stream;
        StretchedStream.Tempo tempo = new StretchedStream.Tempo(SoundPitch.stretch(sound));
        this.pym$streams.put(sound, tempo);
        return stream.thenApply(source -> StretchedStream.wrap(source, tempo));
    }

    @Inject(method = "tickNonPaused", at = @At("TAIL"))
    private void pym$followTempo(CallbackInfo ci) {
        this.pym$streams.entrySet().removeIf(entry -> {
            ChannelAccess.ChannelHandle channel = this.instanceToChannel.get(entry.getKey());
            if (channel == null || channel.isStopped()) return true;
            entry.getValue().follow(SoundPitch.stretch(entry.getKey()));
            return false;
        });
    }

    @Inject(method = "tickNonPaused", at = @At("TAIL"))
    private void pym$restretchLoops(CallbackInfo ci) {
        this.pym$loops.entrySet().removeIf(entry -> {
            SoundInstance sound = entry.getKey();
            ChannelAccess.ChannelHandle channel = this.instanceToChannel.get(sound);
            if (channel == null || channel.isStopped()) return true;
            int steps = SoundPitch.stretchSteps(sound);
            if (!entry.getValue().shouldSwap(steps)) return false;
            ResourceLocation path = sound.getSound().getPath();
            CompletableFuture<SoundBuffer> buffer = steps == 0
                    ? this.soundBuffers.getCompleteBuffer(path)
                    : ((StretchedSounds.Holder) this.soundBuffers).pym$stretched().get(path, steps, true);
            buffer.thenAccept(ready -> channel.execute(source -> StretchedSounds.swapLoop(source, ready)));
            return false;
        });
    }

    @Inject(method = "tickNonPaused", at = @At("TAIL"))
    private void pym$followListenerSize(CallbackInfo ci) {
        double listener = SoundPitch.listenerScale();
        if (Double.compare(listener, this.pym$heardAt) == 0) return;
        this.pym$heardAt = listener;
        this.instanceToChannel.forEach((sound, channel) -> {
            if (sound instanceof TickableSoundInstance) return;
            float pitch = calculatePitch(sound);
            channel.execute(source -> source.setPitch(pitch));
        });
    }
}
