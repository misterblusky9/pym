package com.misterblusky9.pym.internal.sound;

import java.util.Arrays;

public final class SoundStretch {
    private static final double FRAME_SECONDS = 0.046D;
    private static final double SEARCH_SECONDS = 0.012D;
    private static final double ONSET_BLOCK_SECONDS = 0.005D;
    private static final double ONSET_TAIL_SECONDS = 0.010D;
    private static final int ONSET_HISTORY = 6;
    private static final double ONSET_RISE = 6.0D;
    private static final double ONSET_FLOOR = 0.02D;
    private static final double MIN_LOCAL_STRETCH = 0.35D;
    private static final double MAX_LOCAL_STRETCH = 4.0D;
    private static final int COARSE = 4;

    public static short[] stretch(short[] samples, int channels, float rate, double factor, boolean loop) {
        int length = samples.length / channels;
        int hop = Math.max(16, (int) Math.round(rate * FRAME_SECONDS * 0.5D));
        if (!(factor > 0.0D) || Math.abs(factor - 1.0D) < 1.0E-3D || length < hop * 3) return samples;

        float[] mono = mono(samples, channels, length);
        int search = (int) Math.round(rate * SEARCH_SECONDS);
        double[] advance = advances(mono, rate, hop, factor, loop);
        int frames = loop ? Math.max(2, (int) Math.round(length * factor / hop)) : advance.length;
        if (loop) advance = null;

        int outLength = loop ? frames * hop : (frames + 1) * hop;
        float[] out = new float[outLength * channels];
        double[] window = new double[hop];
        for (int i = 0; i < hop; i++) window[i] = 0.5D - 0.5D * Math.cos(Math.PI * (i + 0.5D) / hop);

        int previous = 0;
        for (int frame = 0; frame < frames; frame++) {
            int start = 0;
            if (frame > 0) {
                double ideal = loop ? (double) length * frame / frames : Math.abs(advance[frame]);
                int natural = previous + hop;
                boolean locked = !loop && advance[frame] < 0.0D && Math.abs(natural - ideal) <= search * 2;
                start = locked ? natural : align(mono, (int) Math.round(ideal), natural, hop, search, loop);
            }
            for (int i = 0; i < hop * 2; i++) {
                double gain = i < hop ? (frame == 0 && !loop ? 1.0D : window[i]) : window[hop * 2 - 1 - i];
                int from = index(start + i, length, loop);
                if (from < 0) continue;
                int to = frame * hop + i;
                if (loop) to %= outLength;
                for (int c = 0; c < channels; c++) out[to * channels + c] += (float) (samples[from * channels + c] * gain);
            }
            previous = start;
        }

        int kept = loop ? outLength : Math.min(outLength, (int) Math.round(stretchedLength(advance, length, hop)));
        short[] result = new short[kept * channels];
        for (int i = 0; i < result.length; i++) {
            result[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(out[i])));
        }
        return result;
    }

    private static double stretchedLength(double[] advance, int length, int hop) {
        return (advance.length - 1) * (double) hop + Math.max(0.0D, length - Math.abs(advance[advance.length - 1]));
    }

    private static double[] advances(float[] mono, float rate, int hop, double factor, boolean loop) {
        if (loop) return new double[0];
        int length = mono.length;
        boolean[] locked = lockedStarts(mono, rate, hop);
        int fixed = 0;
        for (boolean at : locked) if (at) fixed++;
        double local = length == fixed ? 1.0D : (length * factor - fixed) / (length - fixed);
        local = Math.max(MIN_LOCAL_STRETCH, Math.min(MAX_LOCAL_STRETCH, local));

        double[] starts = new double[(int) Math.ceil(length * Math.max(1.0D, local) / hop) + 2];
        int count = 0;
        double at = 0.0D;
        while (at < length && count < starts.length) {
            boolean hold = locked[(int) at];
            starts[count++] = hold ? -at : at;
            double left = hop;
            while (left > 0.0D && at < length) {
                double step = Math.min(left, 32.0D);
                at += locked[(int) at] ? step : step / local;
                left -= step;
            }
        }
        return Arrays.copyOf(starts, count);
    }

    private static boolean[] lockedStarts(float[] mono, float rate, int hop) {
        boolean[] locked = new boolean[mono.length];
        int block = Math.max(8, (int) Math.round(rate * ONSET_BLOCK_SECONDS));
        int blocks = mono.length / block;
        double[] energy = new double[blocks];
        double peak = 0.0D;
        for (int b = 0; b < blocks; b++) {
            double sum = 0.0D;
            for (int i = Math.max(1, b * block); i < (b + 1) * block; i++) {
                double edge = mono[i] - mono[i - 1];
                sum += edge * edge;
            }
            energy[b] = sum;
            peak = Math.max(peak, sum);
        }
        for (int b = 1; b < blocks; b++) {
            double before = 0.0D;
            int history = Math.min(b, ONSET_HISTORY);
            for (int i = 1; i <= history; i++) before += energy[b - i];
            before /= history;
            if (energy[b] < peak * ONSET_FLOOR || energy[b] < before * ONSET_RISE) continue;
            int onset = b * block;
            int from = Math.max(0, onset - hop * 2);
            int to = Math.min(mono.length, onset + (int) (rate * ONSET_TAIL_SECONDS));
            Arrays.fill(locked, from, to, true);
        }
        return locked;
    }

    private static int align(float[] mono, int ideal, int natural, int hop, int search, boolean loop) {
        int best = ideal;
        double score = Double.NEGATIVE_INFINITY;
        for (int at = ideal - search; at <= ideal + search; at += COARSE) {
            double match = likeness(mono, at, natural, hop, COARSE, loop);
            if (match > score) {
                score = match;
                best = at;
            }
        }
        int centre = best;
        score = Double.NEGATIVE_INFINITY;
        for (int at = centre - COARSE; at <= centre + COARSE; at++) {
            double match = likeness(mono, at, natural, hop, 1, loop);
            if (match > score) {
                score = match;
                best = at;
            }
        }
        return loop ? best : Math.max(0, best);
    }

    private static double likeness(float[] mono, int at, int reference, int hop, int step, boolean loop) {
        double dot = 0.0D;
        double energy = 1.0E-6D;
        for (int i = 0; i < hop; i += step) {
            int a = index(at + i, mono.length, loop);
            int b = index(reference + i, mono.length, loop);
            if (a < 0 || b < 0) continue;
            dot += mono[a] * mono[b];
            energy += mono[a] * mono[a];
        }
        return dot / Math.sqrt(energy);
    }

    private static int index(int at, int length, boolean loop) {
        if (loop) return Math.floorMod(at, length);
        return at < 0 || at >= length ? -1 : at;
    }

    private static float[] mono(short[] samples, int channels, int length) {
        float[] mono = new float[length];
        for (int i = 0; i < length; i++) {
            float sum = 0.0F;
            for (int c = 0; c < channels; c++) sum += samples[i * channels + c];
            mono[i] = sum / channels / 32768.0F;
        }
        return mono;
    }

    private SoundStretch() {}
}
