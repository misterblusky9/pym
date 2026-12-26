package com.misterblusky9.pym.internal.physics;

import com.misterblusky9.pym.api.Hosted;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import org.jetbrains.annotations.Nullable;

public final class HostedBoundary {
    public static boolean crosses(@Nullable ServerSubLevel first, @Nullable ServerSubLevel second) {
        boolean hostedFirst = Hosted.isHosted(first);
        boolean hostedSecond = Hosted.isHosted(second);
        if (!hostedFirst && !hostedSecond) return false;
        if (!hostedFirst || !hostedSecond) return true;
        ServerSubLevel root = Hosted.rootOf(first);
        return root == null || root != Hosted.rootOf(second);
    }

    private HostedBoundary() {}
}
