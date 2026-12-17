// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import java.util.List;

import static net.sabafly.slotmachine.slot.illusion.WheelPattern.*;

public enum WheelSet {
    ILLUSION(
            List.of(
                    GRAPE, REPLAY, GRAPE, BAR, CHERRY, GRAPE, REPLAY,
                    GRAPE, CLOWN, SEVEN, GRAPE, REPLAY, GRAPE, CHERRY,
                    BAR, GRAPE, REPLAY, GRAPE, REPLAY, SEVEN, BELL
            ),
            List.of(
                    CLOWN, CHERRY, GRAPE, BAR, REPLAY, CHERRY, GRAPE,
                    BELL, REPLAY, CHERRY, GRAPE, BAR, REPLAY, CHERRY,
                    GRAPE, BELL, REPLAY, CHERRY, GRAPE, SEVEN, REPLAY
            ),
            List.of(
                    REPLAY, BELL, CLOWN, GRAPE, REPLAY, BELL, CLOWN,
                    GRAPE, REPLAY, BELL, CLOWN, GRAPE, REPLAY, BELL,
                    CLOWN, GRAPE, REPLAY, BELL, BAR, SEVEN, GRAPE
            )
    );

    private final List<WheelPattern> left;
    private final List<WheelPattern> center;
    private final List<WheelPattern> right;

    WheelSet(List<WheelPattern> left, List<WheelPattern> center, List<WheelPattern> right) {
        this.left = left;
        this.center = center;
        this.right = right;
    }

    public List<WheelPattern> getPatterns(ReelPosition pos) {
        return switch (pos) {
            case LEFT -> left;
            case CENTER -> center;
            case RIGHT -> right;
        };
    }
}
