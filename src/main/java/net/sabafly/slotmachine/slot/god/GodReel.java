// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static net.sabafly.slotmachine.slot.god.GodSymbol.*;

public class GodReel {
    private static final double WRAP_EPSILON = 1.0e-9;

    public static final List<List<GodSymbol>> STRIPS = List.of(
            // LEFT (21 symbols)
            List.of(
                    GOD, BLUE7, YELLOW7, BLANK, ICE, BLUE7, YELLOW7,
                    FEATHER, BLANK, RED7, BLUE7, YELLOW7, ICE, BLANK,
                    BLUE7, YELLOW7, FEATHER, BLANK, BLUE7, YELLOW7, BLANK
            ),
            // CENTER (21 symbols)
            List.of(
                    GOD, YELLOW7, BLUE7, BLANK, FEATHER, YELLOW7, BLUE7,
                    ICE, BLANK, RED7, YELLOW7, BLUE7, FEATHER, BLANK,
                    YELLOW7, BLUE7, ICE, BLANK, YELLOW7, BLUE7, BLANK
            ),
            // RIGHT (21 symbols)
            List.of(
                    GOD, BLUE7, YELLOW7, FEATHER, BLANK, BLUE7, YELLOW7,
                    ICE, BLANK, RED7, BLUE7, YELLOW7, FEATHER, BLANK,
                    BLUE7, YELLOW7, ICE, BLANK, BLUE7, YELLOW7, BLANK
            )
    );

    private final List<GodSymbol> strip;
    private final int reelIndex;
    private boolean running = false;
    private int count;
    private double fraction = 0.0;

    public GodReel(int reelIndex) {
        this(reelIndex, ThreadLocalRandom.current().nextInt(STRIPS.get(reelIndex).size()));
    }

    public GodReel(int reelIndex, int initialCount) {
        this.reelIndex = reelIndex;
        this.strip = STRIPS.get(reelIndex);
        this.count = Math.floorMod(initialCount, strip.size());
    }

    public int getReelIndex() {
        return reelIndex;
    }

    public int getLength() {
        return strip.size();
    }

    public GodSymbol getPattern(int offset) {
        return strip.get(Math.floorMod(count + offset, strip.size()));
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isStopped() {
        return !running;
    }

    public void start() {
        running = true;
        fraction = 0.0;
    }

    public void stop(int shift) {
        running = false;
        count = Math.floorMod(count + shift, strip.size());
        fraction = 0.0;
    }

    public void stopAtTargetRow(GodSymbol target, int targetRow) {
        int targetIdx = strip.indexOf(target);
        if (targetIdx >= 0) {
            running = false;
            count = Math.floorMod(targetIdx - targetRow, strip.size());
            fraction = 0.0;
            return;
        }
        stop(0);
    }

    public void advance(double deltaSymbols) {
        if (!running || deltaSymbols <= 0.0) {
            return;
        }
        double total = fraction + deltaSymbols;
        int wholeSteps = (int) Math.floor(total + WRAP_EPSILON);
        if (wholeSteps > 0) {
            count = Math.floorMod(count + wholeSteps, strip.size());
        }
        double remainder = total - wholeSteps;
        fraction = remainder < WRAP_EPSILON ? 0.0 : remainder;
    }

    public int getCount() {
        return count;
    }

    public double getFraction() {
        return running ? fraction : 0.0;
    }
}
