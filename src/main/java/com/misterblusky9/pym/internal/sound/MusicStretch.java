package com.misterblusky9.pym.internal.sound;

import java.io.IOException;
import java.util.Arrays;

public final class MusicStretch {
    private static final double WINDOW_SECONDS = 0.085D;
    private static final double MIN_FACTOR = 0.25D;
    private static final double MAX_FACTOR = 4.0D;
    private static final double CATCH_UP = 0.25D;
    private static final double MAX_CATCH_UP = 0.35D;
    private static final int ONSET_HISTORY = 8;
    private static final double ONSET_RISE = 5.0D;
    private static final double ONSET_FLOOR = 0.02D;
    private static final double PEAK_DECAY = 0.9995D;

    private final int channels;
    private final Source source;
    private final int size;
    private final int hop;
    private final int block;
    private final int mask;
    private final float[] window;
    private final float[] cos;
    private final float[] sin;
    private final int[] reversed;

    private final float[][] input;
    private long available;
    private boolean ended;

    private final double[] flux = new double[ONSET_HISTORY];
    private long fluxBlocks;
    private double fluxPeak;
    private long onset = Long.MIN_VALUE;
    private long nextOnset = Long.MIN_VALUE;

    private final float[][] overlap;
    private final float[][] ready;
    private int readyAt;
    private int readyEnd;

    private boolean engaged;
    private boolean started;
    private boolean locked;
    private boolean resetDone;
    private long raw;
    private double at;
    private double ideal;
    private int warmup;
    private long finalFrame = Long.MAX_VALUE;

    private final float[] nowRe;
    private final float[] nowIm;
    private final float[] pastRe;
    private final float[] pastIm;
    private final float[][] specRe;
    private final float[][] specIm;
    private final float[] lastRe;
    private final float[] lastIm;
    private final float[] power;

    public MusicStretch(int channels, float rate, Source source) {
        if (channels < 1 || channels > 2) throw new IllegalArgumentException("channels " + channels);
        this.channels = channels;
        this.source = source;
        this.size = Math.max(256, Integer.highestOneBit((int) (rate * WINDOW_SECONDS * Math.sqrt(2.0D))));
        this.hop = this.size / 4;
        this.block = this.size / 16;
        this.mask = this.size * 8 - 1;
        this.window = new float[this.size];
        this.cos = new float[this.size / 2];
        this.sin = new float[this.size / 2];
        this.reversed = new int[this.size];
        int bits = Integer.numberOfTrailingZeros(this.size);
        for (int i = 0; i < this.size; i++) {
            this.window[i] = (float) (0.5D - 0.5D * Math.cos(2.0D * Math.PI * i / this.size));
            this.reversed[i] = Integer.reverse(i) >>> (32 - bits);
        }
        for (int i = 0; i < this.size / 2; i++) {
            this.cos[i] = (float) Math.cos(2.0D * Math.PI * i / this.size);
            this.sin[i] = (float) Math.sin(2.0D * Math.PI * i / this.size);
        }
        this.input = new float[channels][this.mask + 1];
        this.overlap = new float[channels][this.size];
        this.ready = new float[channels][this.hop];
        this.nowRe = new float[this.size];
        this.nowIm = new float[this.size];
        this.pastRe = new float[this.size];
        this.pastIm = new float[this.size];
        int bins = this.size / 2 + 1;
        this.specRe = new float[channels][bins];
        this.specIm = new float[channels][bins];
        this.lastRe = new float[bins];
        this.lastIm = new float[bins];
        this.power = new float[bins];
    }

    public int read(short[] out, int frames, double factor) throws IOException {
        if (this.ended) resume();
        double wanted = Double.isFinite(factor) ? Math.max(MIN_FACTOR, Math.min(MAX_FACTOR, factor)) : 1.0D;
        if (!this.engaged) {
            if (Math.abs(wanted - 1.0D) < 1.0E-3D) return passThrough(out, frames);
            engage();
        }
        int done = 0;
        while (done < frames) {
            if (this.readyAt == this.readyEnd && !render(wanted)) break;
            int count = Math.min(frames - done, this.readyEnd - this.readyAt);
            for (int c = 0; c < this.channels; c++) {
                for (int i = 0; i < count; i++) {
                    out[(done + i) * this.channels + c] = clip(this.ready[c][this.readyAt + i]);
                }
            }
            this.readyAt += count;
            done += count;
        }
        return done;
    }

    private int passThrough(short[] out, int frames) throws IOException {
        int done = 0;
        while (done < frames) {
            int count = Math.min(frames - done, this.hop);
            fill(this.raw + count);
            count = (int) Math.min(count, this.available - this.raw);
            if (count <= 0) break;
            for (int c = 0; c < this.channels; c++) {
                for (int i = 0; i < count; i++) {
                    out[(done + i) * this.channels + c] = clip(this.input[c][(int) ((this.raw + i) & this.mask)]);
                }
            }
            this.raw += count;
            done += count;
        }
        return done;
    }

    private void resume() {
        if (this.engaged && (this.at < this.finalFrame || this.readyAt < this.readyEnd)) return;
        if (this.engaged) this.raw = this.available;
        this.engaged = false;
        this.started = false;
        this.ended = false;
        this.finalFrame = Long.MAX_VALUE;
        for (float[] channel : this.overlap) Arrays.fill(channel, 0.0F);
    }

    private void engage() {
        this.engaged = true;
        this.at = this.raw - this.hop;
        this.ideal = this.at;
        this.warmup = 3;
    }

    private boolean render(double factor) throws IOException {
        while (true) {
            if (this.ended && this.at >= this.finalFrame) return false;
            frame();
            boolean usable = this.warmup == 0;
            if (usable) emit(); else this.warmup--;
            shift();
            advance(factor);
            if (usable) return true;
        }
    }

    private void advance(double factor) {
        double step = this.hop / factor;
        this.ideal += step;
        boolean hold = this.onset != Long.MIN_VALUE
                && this.onset < this.at + this.hop + this.size * 0.25D && this.onset > this.at - this.size * 0.125D;
        if (hold) {
            this.at += this.hop;
        } else {
            double error = this.ideal - (this.at + step);
            this.at += step + Math.max(-step * MAX_CATCH_UP, Math.min(step * MAX_CATCH_UP, error * CATCH_UP));
        }
        this.locked = hold;
        if (this.ended && this.finalFrame == Long.MAX_VALUE) this.finalFrame = this.available + this.hop;
    }

    private void frame() throws IOException {
        long centre = Math.round(this.at);
        fill(centre + this.size);
        seekOnset(centre);
        if (this.ended) this.finalFrame = this.available + this.hop;

        boolean stereo = this.channels == 2;
        load(centre - this.size / 2, this.nowRe, this.nowIm, stereo);
        transform(this.nowRe, this.nowIm);
        split(stereo);
        int bins = this.size / 2 + 1;

        if (this.started) {
            loadMid(centre - this.hop - this.size / 2);
            transform(this.pastRe, this.pastIm);
            boolean reset = this.locked && this.onset != Long.MIN_VALUE && !this.resetDone && this.onset < this.at + this.size * 0.25D;
            if (reset) this.resetDone = true;
            else rotate(bins);
        }
        this.started = true;

        for (int k = 0; k < bins; k++) {
            this.lastRe[k] = stereo ? this.specRe[0][k] + this.specRe[1][k] : this.specRe[0][k];
            this.lastIm[k] = stereo ? this.specIm[0][k] + this.specIm[1][k] : this.specIm[0][k];
        }
        join(stereo, bins);
        transform(this.nowIm, this.nowRe);
        float gain = 1.0F / (this.size * 1.5F);
        for (int i = 0; i < this.size; i++) {
            float shape = this.window[i] * gain;
            this.overlap[0][i] += this.nowRe[i] * shape;
            if (stereo) this.overlap[1][i] += this.nowIm[i] * shape;
        }
    }

    private void rotate(int bins) {
        for (int k = 0; k < bins; k++) {
            float re = this.channels == 2 ? this.specRe[0][k] + this.specRe[1][k] : this.specRe[0][k];
            float im = this.channels == 2 ? this.specIm[0][k] + this.specIm[1][k] : this.specIm[0][k];
            this.power[k] = re * re + im * im;
        }
        int from = 0;
        int peak = nextPeak(0, bins);
        while (peak >= 0) {
            int next = nextPeak(peak + 1, bins);
            int to = bins;
            if (next >= 0) {
                to = peak + 1;
                for (int k = peak + 2; k <= next; k++) if (this.power[k] < this.power[to]) to = k;
            }
            float re = this.lastRe[peak] * this.pastRe[peak] + this.lastIm[peak] * this.pastIm[peak];
            float im = this.lastIm[peak] * this.pastRe[peak] - this.lastRe[peak] * this.pastIm[peak];
            float length = (float) Math.sqrt(re * re + im * im);
            if (length > 1.0E-9F) {
                re /= length;
                im /= length;
                for (int c = 0; c < this.channels; c++) {
                    float[] a = this.specRe[c];
                    float[] b = this.specIm[c];
                    for (int k = from; k < to; k++) {
                        float x = a[k];
                        a[k] = x * re - b[k] * im;
                        b[k] = x * im + b[k] * re;
                    }
                }
            }
            from = to;
            peak = next;
        }
    }

    private int nextPeak(int from, int bins) {
        for (int k = from; k < bins; k++) {
            float here = this.power[k];
            boolean peak = here > 0.0F;
            if (k > 0 && this.power[k - 1] >= here) peak = false;
            if (k + 1 < bins && this.power[k + 1] > here) peak = false;
            if (peak) return k;
        }
        return -1;
    }

    private void split(boolean stereo) {
        int half = this.size / 2;
        for (int k = 0; k <= half; k++) {
            int mirror = (this.size - k) & (this.size - 1);
            if (stereo) {
                this.specRe[0][k] = (this.nowRe[k] + this.nowRe[mirror]) * 0.5F;
                this.specIm[0][k] = (this.nowIm[k] - this.nowIm[mirror]) * 0.5F;
                this.specRe[1][k] = (this.nowIm[k] + this.nowIm[mirror]) * 0.5F;
                this.specIm[1][k] = (this.nowRe[mirror] - this.nowRe[k]) * 0.5F;
            } else {
                this.specRe[0][k] = this.nowRe[k];
                this.specIm[0][k] = this.nowIm[k];
            }
        }
    }

    private void join(boolean stereo, int bins) {
        for (int k = 0; k < bins; k++) {
            int mirror = (this.size - k) & (this.size - 1);
            boolean real = mirror == k;
            float aRe = this.specRe[0][k];
            float aIm = real ? 0.0F : this.specIm[0][k];
            float bRe = stereo ? this.specRe[1][k] : 0.0F;
            float bIm = stereo && !real ? this.specIm[1][k] : 0.0F;
            this.nowRe[k] = aRe - bIm;
            this.nowIm[k] = aIm + bRe;
            this.nowRe[mirror] = aRe + bIm;
            this.nowIm[mirror] = bRe - aIm;
        }
    }

    private void load(long from, float[] re, float[] im, boolean stereo) {
        for (int i = 0; i < this.size; i++) {
            long index = from + i;
            boolean inside = index >= 0 && index < this.available;
            int slot = (int) (index & this.mask);
            re[i] = inside ? this.input[0][slot] * this.window[i] : 0.0F;
            im[i] = inside && stereo ? this.input[1][slot] * this.window[i] : 0.0F;
        }
    }

    private void loadMid(long from) {
        boolean stereo = this.channels == 2;
        for (int i = 0; i < this.size; i++) {
            long index = from + i;
            boolean inside = index >= 0 && index < this.available;
            int slot = (int) (index & this.mask);
            this.pastRe[i] = !inside ? 0.0F
                    : (stereo ? this.input[0][slot] + this.input[1][slot] : this.input[0][slot]) * this.window[i];
            this.pastIm[i] = 0.0F;
        }
    }

    private void transform(float[] re, float[] im) {
        for (int i = 0; i < this.size; i++) {
            int j = this.reversed[i];
            if (j <= i) continue;
            float a = re[i];
            re[i] = re[j];
            re[j] = a;
            float b = im[i];
            im[i] = im[j];
            im[j] = b;
        }
        for (int half = 1; half < this.size; half <<= 1) {
            int stride = this.size / (half * 2);
            for (int start = 0; start < this.size; start += half * 2) {
                for (int i = 0, turn = 0; i < half; i++, turn += stride) {
                    int low = start + i;
                    int high = low + half;
                    float wr = this.cos[turn];
                    float wi = -this.sin[turn];
                    float xr = re[high] * wr - im[high] * wi;
                    float xi = re[high] * wi + im[high] * wr;
                    re[high] = re[low] - xr;
                    im[high] = im[low] - xi;
                    re[low] += xr;
                    im[low] += xi;
                }
            }
        }
    }

    private void emit() {
        for (int c = 0; c < this.channels; c++) System.arraycopy(this.overlap[c], 0, this.ready[c], 0, this.hop);
        this.readyAt = 0;
        this.readyEnd = this.hop;
    }

    private void shift() {
        for (int c = 0; c < this.channels; c++) {
            System.arraycopy(this.overlap[c], this.hop, this.overlap[c], 0, this.size - this.hop);
            Arrays.fill(this.overlap[c], this.size - this.hop, this.size, 0.0F);
        }
    }

    private void seekOnset(long centre) {
        if (this.onset != Long.MIN_VALUE && this.onset <= centre - this.size / 8) {
            this.onset = this.nextOnset;
            this.nextOnset = Long.MIN_VALUE;
            this.resetDone = false;
        }
        while ((this.fluxBlocks + 1) * this.block <= Math.min(this.available, centre + this.size)) {
            long start = this.fluxBlocks * this.block;
            double sum = 0.0D;
            for (int i = 0; i < this.block; i++) {
                int slot = (int) ((start + i) & this.mask);
                int before = (int) ((start + i - 1) & this.mask);
                for (int c = 0; c < this.channels; c++) {
                    double edge = this.input[c][slot] - this.input[c][before];
                    sum += edge * edge;
                }
            }
            double past = 0.0D;
            for (double value : this.flux) past += value;
            past /= ONSET_HISTORY;
            this.fluxPeak = Math.max(sum, this.fluxPeak * PEAK_DECAY);
            if (this.fluxBlocks >= ONSET_HISTORY && sum > past * ONSET_RISE && sum > this.fluxPeak * ONSET_FLOOR) {
                if (this.onset == Long.MIN_VALUE) this.onset = start;
                else if (start - this.onset > this.size / 4 && this.nextOnset == Long.MIN_VALUE) this.nextOnset = start;
            }
            this.flux[(int) (this.fluxBlocks % ONSET_HISTORY)] = sum;
            this.fluxBlocks++;
        }
    }

    private void fill(long until) throws IOException {
        while (!this.ended && this.available < until) {
            short[] chunk = this.source.read(this.hop);
            int frames = chunk.length / this.channels;
            if (frames == 0) {
                this.ended = true;
                return;
            }
            for (int i = 0; i < frames; i++) {
                int slot = (int) ((this.available + i) & this.mask);
                for (int c = 0; c < this.channels; c++) this.input[c][slot] = chunk[i * this.channels + c];
            }
            this.available += frames;
        }
    }

    private static short clip(float value) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(value)));
    }

    @FunctionalInterface
    public interface Source {
        short[] read(int frames) throws IOException;
    }
}
