package com.misterblusky9.pym.internal.client;

import com.misterblusky9.pym.internal.sound.MusicStretch;
import net.minecraft.client.sounds.AudioStream;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class StretchedStream implements AudioStream {
    private static final int READ_BYTES = 16384;
    private static final short[] NOTHING = new short[0];

    private final AudioStream source;
    private final Tempo tempo;
    private final AudioFormat format;
    private final ByteOrder order;
    private final MusicStretch stretch;
    private ByteBuffer pending;

    private StretchedStream(AudioStream source, Tempo tempo, AudioFormat format) {
        this.source = source;
        this.tempo = tempo;
        this.format = format;
        this.order = format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
        this.stretch = new MusicStretch(format.getChannels(), format.getSampleRate(), this::pull);
    }

    public static AudioStream wrap(AudioStream source, Tempo tempo) {
        if (source == null) return null;
        AudioFormat format = source.getFormat();
        boolean supported = format.getSampleSizeInBits() == 16 && format.getChannels() >= 1 && format.getChannels() <= 2
                && format.getEncoding() == AudioFormat.Encoding.PCM_SIGNED;
        return supported ? new StretchedStream(source, tempo, format) : source;
    }

    @Override
    public AudioFormat getFormat() {
        return this.format;
    }

    @Override
    public ByteBuffer read(int size) throws IOException {
        int channels = this.format.getChannels();
        short[] samples = new short[Math.max(1, size / (2 * channels)) * channels];
        int frames = this.stretch.read(samples, samples.length / channels, this.tempo.factor);
        ByteBuffer out = BufferUtils.createByteBuffer(frames * channels * 2);
        out.duplicate().order(this.order).asShortBuffer().put(samples, 0, frames * channels);
        return out;
    }

    @Override
    public void close() throws IOException {
        this.source.close();
    }

    private short[] pull(int frames) throws IOException {
        int frame = this.format.getChannels() * 2;
        if (this.pending == null || this.pending.remaining() < frame) {
            this.pending = this.source.read(READ_BYTES);
            if (this.pending == null || this.pending.remaining() < frame) return NOTHING;
        }
        int bytes = Math.min(frames, this.pending.remaining() / frame) * frame;
        short[] samples = new short[bytes / 2];
        this.pending.duplicate().order(this.order).asShortBuffer().get(samples);
        this.pending.position(this.pending.position() + bytes);
        return samples;
    }

    public static final class Tempo {
        private volatile double factor;

        public Tempo(double factor) {
            this.factor = factor;
        }

        public void follow(double factor) {
            this.factor = factor;
        }
    }
}
