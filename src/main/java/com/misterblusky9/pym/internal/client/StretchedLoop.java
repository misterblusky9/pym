package com.misterblusky9.pym.internal.client;

public final class StretchedLoop {
    private static final int SETTLE_TICKS = 5;

    private int playing;
    private int wanted;
    private int settled;

    public StretchedLoop(int steps) {
        this.playing = steps;
        this.wanted = steps;
    }

    public boolean shouldSwap(int steps) {
        if (steps != this.wanted) {
            this.wanted = steps;
            this.settled = 0;
            return false;
        }
        if (steps == this.playing || ++this.settled < SETTLE_TICKS) return false;
        this.playing = steps;
        return true;
    }
}
