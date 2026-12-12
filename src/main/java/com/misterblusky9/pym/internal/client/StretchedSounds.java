package com.misterblusky9.pym.internal.client;

import com.misterblusky9.pym.internal.mixin.client.ChannelSourceAccessor;
import com.misterblusky9.pym.internal.sound.SoundStretch;
import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.SoundBuffer;
import net.minecraft.Util;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class StretchedSounds {
    private static final double STEPS_PER_OCTAVE = 12.0D;
    private static final int KEPT = 256;
    private static final long IDLE_MILLIS = 60_000L;

    private final ResourceProvider resources;
    private final Map<Variant, Entry> variants = new LinkedHashMap<>(64, 0.75F, true);

    public StretchedSounds(ResourceProvider resources) {
        this.resources = resources;
    }

    public static int steps(double factor) {
        return (int) Math.round(Math.log(factor) / Math.log(2.0D) * STEPS_PER_OCTAVE);
    }

    public boolean has(ResourceLocation path) {
        return this.resources.getResource(path).isPresent();
    }

    public CompletableFuture<SoundBuffer> get(ResourceLocation path, int steps, boolean loop) {
        Entry entry = this.variants.computeIfAbsent(new Variant(path, steps, loop), variant ->
                new Entry(CompletableFuture.supplyAsync(() -> load(variant), Util.nonCriticalIoPool())));
        entry.used = Util.getMillis();
        if (this.variants.size() > KEPT) discardIdle();
        return entry.buffer;
    }

    public void clear() {
        this.variants.values().forEach(entry -> entry.buffer.thenAccept(SoundBuffer::discardAlBuffer));
        this.variants.clear();
    }

    public static void swapLoop(Channel channel, SoundBuffer buffer) {
        int source = ((ChannelSourceAccessor) channel).pym$source();
        if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) return;
        int before = AL10.alGetSourcei(source, AL10.AL_BUFFER);
        int size = before == 0 ? 0 : AL10.alGetBufferi(before, AL10.AL_SIZE);
        double progress = size <= 0 ? 0.0D : AL10.alGetSourcei(source, AL11.AL_BYTE_OFFSET) / (double) size;

        AL10.alSourceStop(source);
        channel.attachStaticBuffer(buffer);
        int after = AL10.alGetSourcei(source, AL10.AL_BUFFER);
        if (after != 0) {
            int frame = Math.max(1, AL10.alGetBufferi(after, AL10.AL_CHANNELS) * AL10.alGetBufferi(after, AL10.AL_BITS) / 8);
            int frames = AL10.alGetBufferi(after, AL10.AL_SIZE) / frame;
            AL10.alSourcei(source, AL11.AL_SAMPLE_OFFSET, Math.min(Math.max(0, frames - 1), (int) (progress * frames)));
        }
        AL10.alSourcePlay(source);
    }

    private void discardIdle() {
        long now = Util.getMillis();
        Iterator<Map.Entry<Variant, Entry>> eldest = this.variants.entrySet().iterator();
        while (eldest.hasNext() && this.variants.size() > KEPT) {
            Map.Entry<Variant, Entry> next = eldest.next();
            if (now - next.getValue().used < IDLE_MILLIS) return;
            if (next.getKey().loop() || !next.getValue().buffer.isDone()) continue;
            next.getValue().buffer.thenAccept(SoundBuffer::discardAlBuffer);
            eldest.remove();
        }
    }

    private SoundBuffer load(Variant variant) {
        try (InputStream input = this.resources.open(variant.path());
             JOrbisAudioStream stream = new JOrbisAudioStream(input)) {
            ByteBuffer data = stream.readAll();
            AudioFormat format = stream.getFormat();
            if (format.getSampleSizeInBits() != 16) return new SoundBuffer(data, format);

            ByteOrder order = format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
            short[] samples = new short[data.remaining() / 2];
            data.duplicate().order(order).asShortBuffer().get(samples);
            short[] stretched = SoundStretch.stretch(samples, format.getChannels(), format.getSampleRate(),
                    Math.pow(2.0D, variant.steps() / STEPS_PER_OCTAVE), variant.loop());
            ByteBuffer out = BufferUtils.createByteBuffer(stretched.length * 2).order(order);
            out.asShortBuffer().put(stretched);
            return new SoundBuffer(out, format);
        } catch (IOException exception) {
            throw new CompletionException(exception);
        }
    }

    private record Variant(ResourceLocation path, int steps, boolean loop) {}

    private static final class Entry {
        private final CompletableFuture<SoundBuffer> buffer;
        private long used;

        private Entry(CompletableFuture<SoundBuffer> buffer) {
            this.buffer = buffer;
        }
    }

    public interface Holder {
        StretchedSounds pym$stretched();
    }
}
