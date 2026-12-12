package com.misterblusky9.pym.internal.physics;

import com.misterblusky9.pym.api.Hosted;
import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.config.PymConfig;
import com.misterblusky9.pym.internal.scale.ScaleState;
import dev.ryanhcode.sable.sublevel.SubLevel;

public final class ScaledFlight {
    public static double scaleOf(SubLevel subLevel) {
        double scale = ScaleState.getScale(subLevel);
        return ScaleBounds.isValid(scale) && Math.abs(scale - 1.0D) > ScaleBounds.EPSILON ? scale : 1.0D;
    }

    public static boolean toyAerodynamics(SubLevel subLevel) {
        return PymConfig.toyAerodynamics() && scaleOf(subLevel) != 1.0D && Hosted.rootOf(subLevel) == null;
    }

    private ScaledFlight() {}
}
