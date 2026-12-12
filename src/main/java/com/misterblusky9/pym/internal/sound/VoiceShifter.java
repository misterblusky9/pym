package com.misterblusky9.pym.internal.sound;

import java.util.Arrays;

public final class VoiceShifter {
    private static final int HOP = 480;
    private static final int SEARCH = 360;
    private static final int COARSE = 4;
    private static final int HISTORY = 1 << 13;
    private static final int MASK = HISTORY - 1;
    private static final int LOBES = 12;
    private static final int PHASES = 64;
    private static final double MIN_FACTOR = 0.5D;
    private static final double MAX_FACTOR = 2.0D;
    private static final float[] FADE = new float[HOP];

    static {
        for (int i = 0; i < HOP; i++) FADE[i] = (float) (0.5D - 0.5D * Math.cos(Math.PI * (i + 0.5D) / HOP));
    }

    private final float[] history = new float[HISTORY];
    private long written;
    private boolean fresh = true;
    private Grain last;

    public synchronized short[] shift(short[] samples, double factor) {
        if (samples.length == 0 || samples.length % HOP != 0 || samples.length > HISTORY / 4) return samples;
        double wanted = Math.max(MIN_FACTOR, Math.min(MAX_FACTOR, factor));
        if (!(Math.abs(wanted - 1.0D) >= 1.0E-3D)) wanted = 1.0D;

        long begin = written;
        for (short sample : samples) history[(int) (written++ & MASK)] = sample;
        if (wanted == 1.0D && (fresh || last.factor == 1.0D)) {
            last = new Grain(written - HOP, 1.0D, null);
            fresh = false;
            return samples;
        }

        short[] out = new short[samples.length];
        for (int at = 0; at < samples.length; at += HOP) hop(begin + at + HOP, wanted, out, at);
        fresh = false;
        return out;
    }

    public synchronized void reset() {
        Arrays.fill(history, 0.0F);
        fresh = true;
        last = null;
    }

    private void hop(long end, double factor, short[] out, int at) {
        Grain next;
        if (factor == 1.0D) {
            next = new Grain(end - HOP, 1.0D, null);
        } else {
            float[] kernel = last != null && last.factor == factor ? last.kernel : kernel(factor);
            int reach = reach(factor);
            long ideal = end - reach - SEARCH + (long) Math.floor(Math.min(-HOP * factor, HOP - 2.0D * HOP * factor));
            if (last == null) last = new Grain(ideal - HOP * factor, factor, kernel);
            next = new Grain(align(ideal, last.start + HOP * last.factor, factor, end), factor, kernel);
        }
        for (int i = 0; i < HOP; i++) {
            float rise = FADE[i];
            float value = read(last, HOP + i) * (1.0F - rise) + read(next, i) * rise;
            out[at + i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(value)));
        }
        last = next;
    }

    private double align(long ideal, double natural, double factor, long end) {
        long reference = Math.round(natural);
        int span = (int) Math.min(Math.round(HOP * factor), end - reference);
        if (span < HOP / 4) return ideal;
        long centre = search(ideal, ideal - SEARCH, ideal + SEARCH, COARSE, reference, span, COARSE);
        return search(centre, Math.max(centre - COARSE, ideal - SEARCH), Math.min(centre + COARSE, ideal + SEARCH), 1,
                reference, span, 1);
    }

    private long search(long fallback, long from, long to, int stride, long reference, int span, int step) {
        long best = fallback;
        double score = 0.0D;
        for (long at = from; at <= to; at += stride) {
            double dot = 0.0D;
            double energy = 1.0D;
            for (int i = 0; i < span; i += step) {
                float sample = history[(int) ((at + i) & MASK)];
                dot += sample * history[(int) ((reference + i) & MASK)];
                energy += sample * sample;
            }
            double match = dot / Math.sqrt(energy);
            if (match > score) {
                score = match;
                best = at;
            }
        }
        return best;
    }

    private float read(Grain grain, int at) {
        if (grain.kernel == null) return history[(int) ((Math.round(grain.start) + at) & MASK)];
        double position = grain.start + at * grain.factor;
        long floor = (long) Math.floor(position);
        double phase = (position - floor) * PHASES;
        int row = (int) phase;
        float blend = (float) (phase - row);
        int reach = reach(grain.factor);
        int taps = reach * 2;
        int low = row * taps;
        int high = low + taps;
        float sum = 0.0F;
        for (int i = 0; i < taps; i++) {
            float weight = grain.kernel[low + i] + (grain.kernel[high + i] - grain.kernel[low + i]) * blend;
            sum += history[(int) ((floor - reach + 1 + i) & MASK)] * weight;
        }
        return sum;
    }

    private static int reach(double factor) {
        return (int) Math.ceil(LOBES * Math.max(1.0D, factor));
    }

    private static float[] kernel(double factor) {
        int reach = reach(factor);
        int taps = reach * 2;
        double cutoff = Math.min(1.0D, 1.0D / factor) * 0.96D;
        float[] kernel = new float[(PHASES + 1) * taps];
        for (int row = 0; row <= PHASES; row++) {
            double phase = (double) row / PHASES;
            double total = 0.0D;
            for (int i = 0; i < taps; i++) {
                double x = i - reach + 1 - phase;
                double window = 0.5D + 0.5D * Math.cos(Math.PI * Math.max(-1.0D, Math.min(1.0D, x / reach)));
                double angle = Math.PI * x * cutoff;
                double weight = window * (Math.abs(angle) < 1.0E-9D ? 1.0D : Math.sin(angle) / angle);
                kernel[row * taps + i] = (float) weight;
                total += weight;
            }
            for (int i = 0; i < taps; i++) kernel[row * taps + i] /= (float) total;
        }
        return kernel;
    }

    private record Grain(double start, double factor, float[] kernel) {}
}
