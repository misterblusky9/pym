package com.misterblusky9.pym.api.client;

import com.misterblusky9.pym.internal.config.PymConfig;
import com.misterblusky9.pym.internal.sound.SoundReach;

public interface ScaledSound {
    double SEMITONES_PER_DOUBLING = 1.0D;

    double soundScale();

    static double pitch(double listenerScale, double sourceScale) {
        return Math.pow(listenerScale / sourceScale, SEMITONES_PER_DOUBLING / 12.0D);
    }

    static double reach(double sourceScale) {
        return PymConfig.scaleHearingDistance() ? SoundReach.of(sourceScale) : 1.0D;
    }
}
