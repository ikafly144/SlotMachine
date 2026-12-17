// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

/**
 * Flags for Smaslot Million God - Kamigami no Kiseki (スマスロ ミリオンゴッド-神々の軌跡-).
 */
public enum GodFlag {
    GOD(15, false, 'G'),
    SP_ROLE(3, false, 'N'),
    RED7(3, false, 'R'),
    RED7_FAKE(0, true, 'N'),
    YELLOW7_COMMON(15, false, 'Y'),
    YELLOW7_MID(15, false, 'Y'),
    YELLOW7_DIAG(15, false, 'Y'),
    YELLOW7_LOWER(3, false, 'Y'),
    YELLOW7_NAVI(15, false, 'Y'),
    GAIA_BELL(3, false, 'W'),
    BLUE7_MID(0, true, 'B'),
    BLUE7_UPPER(0, true, 'B'),
    MISS(0, false, 'N');

    private final int payoutCoins;
    private final boolean replay;
    private final char historyCode;

    GodFlag(int payoutCoins, boolean replay, char historyCode) {
        this.payoutCoins = payoutCoins;
        this.replay = replay;
        this.historyCode = historyCode;
    }

    public int payoutCoins() {
        return payoutCoins;
    }

    public boolean isReplay() {
        return replay;
    }

    public boolean isYellow7() {
        return this == YELLOW7_COMMON
                || this == YELLOW7_MID
                || this == YELLOW7_DIAG
                || this == YELLOW7_LOWER
                || this == YELLOW7_NAVI;
    }

    public boolean isBlue7() {
        return this == BLUE7_MID || this == BLUE7_UPPER;
    }

    public boolean isRare() {
        return this == YELLOW7_MID
                || this == YELLOW7_DIAG
                || this == YELLOW7_COMMON
                || this == BLUE7_MID
                || this == SP_ROLE
                || this == RED7_FAKE;
    }

    public char historyCode() {
        return historyCode;
    }
}
