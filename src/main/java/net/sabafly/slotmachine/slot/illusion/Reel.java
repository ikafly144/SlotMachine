// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class Reel {
    public static final long BOUND_DURATION_MS = 250L;

    private final List<WheelPattern> wheelPatterns;
    private final ReelPosition pos;
    private boolean running = false;
    private int count;
    private double fraction = 0.0;
    private long boundStartMs = -1L;

    public Reel(List<WheelPattern> wheelPatterns, ReelPosition pos) {
        this(wheelPatterns, pos, ThreadLocalRandom.current().nextInt(wheelPatterns.size()));
    }

    public Reel(List<WheelPattern> wheelPatterns, ReelPosition pos, int initialCount) {
        this.wheelPatterns = wheelPatterns;
        this.pos = pos;
        this.count = Math.floorMod(initialCount, wheelPatterns.size());
    }

    public WheelPattern[] getWindowPatterns() {
        WheelPattern[] arr = new WheelPattern[7];
        for (int i = 0; i < 7; i++) {
            arr[i] = getPattern(i);
        }
        return arr;
    }

    public WheelPattern getPattern(int offset) {
        return wheelPatterns.get(Math.floorMod(count + offset, getLength()));
    }

    public int getLength() {
        return wheelPatterns.size();
    }

    public ReelPosition getPos() {
        return pos;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isStopped() {
        return !running;
    }

    public void step() {
        if (running) {
            count = (count + 1) % getLength();
        }
    }

    private static final double WRAP_EPSILON = 1.0e-9;

    public void advance(double deltaSymbols) {
        if (!running || deltaSymbols <= 0.0) {
            return;
        }
        double total = fraction + deltaSymbols;
        int wholeSteps = (int) Math.floor(total + WRAP_EPSILON);
        if (wholeSteps > 0) {
            count = Math.floorMod(count + wholeSteps, getLength());
        }
        double remainder = total - wholeSteps;
        fraction = remainder < WRAP_EPSILON ? 0.0 : remainder;
    }

    public void stop(int shift) {
        running = false;
        count = Math.floorMod(count + shift, getLength());
        fraction = 0.0;
        boundStartMs = -1L;
    }

    public void start() {
        running = true;
        fraction = 0.0;
        boundStartMs = -1L;
    }

    public void triggerBound(long nowMs) {
        if (!running) {
            boundStartMs = nowMs;
        }
    }

    public void clearBound() {
        boundStartMs = -1L;
    }

    public boolean isBounding(long nowMs) {
        if (running || boundStartMs < 0L || nowMs < boundStartMs) {
            return false;
        }
        return (nowMs - boundStartMs) < BOUND_DURATION_MS;
    }

    /**
     * Returns vertical pixel offset for bound-stop damped oscillation (~250ms).
     */
    public int getBoundPixelOffset(long nowMs) {
        if (!isBounding(nowMs)) {
            return 0;
        }
        long elapsed = nowMs - boundStartMs;
        if (elapsed < 60L) {
            return 3;
        }
        if (elapsed < 120L) {
            return -2;
        }
        if (elapsed < 180L) {
            return 1;
        }
        return -1;
    }

    public int getCount() {
        return count;
    }

    public double getFraction() {
        return running ? fraction : 0.0;
    }
}
