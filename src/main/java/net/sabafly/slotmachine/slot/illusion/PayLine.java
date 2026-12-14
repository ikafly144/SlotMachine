// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import java.util.List;

public enum PayLine {
    TOP(2, 2, 2),
    CENTER(1, 1, 1),
    BOTTOM(0, 0, 0),
    LEFT_DIAGONAL(0, 1, 2),
    RIGHT_DIAGONAL(2, 1, 0);

    private static final List<PayLine> ONE_BET_LINES = List.of(CENTER);
    private static final List<PayLine> TWO_BET_LINES = List.of(TOP, CENTER, BOTTOM);
    private static final List<PayLine> THREE_BET_LINES = List.of(TOP, CENTER, BOTTOM, LEFT_DIAGONAL, RIGHT_DIAGONAL);

    private final int left;
    private final int center;
    private final int right;

    PayLine(int left, int center, int right) {
        this.left = left;
        this.center = center;
        this.right = right;
    }

    public int get(ReelPosition pos) {
        return switch (pos) {
            case LEFT -> left;
            case CENTER -> center;
            case RIGHT -> right;
        };
    }

    /**
     * Returns active paylines according to real Illusion bet rules:
     * 1 bet = center horizontal line only;
     * 2 bet = 3 horizontal lines (top, center, bottom);
     * 3 bet = all 5 lines (3 horizontal + 2 diagonals).
     */
    public static List<PayLine> activeLinesForBet(int bet) {
        if (bet <= 1) {
            return ONE_BET_LINES;
        }
        if (bet == 2) {
            return TWO_BET_LINES;
        }
        return THREE_BET_LINES;
    }
}
