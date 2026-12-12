package com.misterblusky9.pym.internal.client;

public final class HeardReach {
    private static final double SMALLEST_CHANGE = 0.005D;

    private final float full;
    private double reach;

    public HeardReach(float full, double reach) {
        this.full = full;
        this.reach = reach;
    }

    public boolean changed(double wanted) {
        if (wanted == this.reach || Math.abs(wanted / this.reach - 1.0D) < SMALLEST_CHANGE && wanted != 1.0D) return false;
        this.reach = wanted;
        return true;
    }

    public float blocks() {
        return (float) (this.full * this.reach);
    }
}
