package net.sabafly.slotmachine.slot.god;

public enum GodFlag {
    GOD(3, false, 'G'),
    RED7(3, false, 'R'),
    YELLOW7_MID(15, false, 'Y'),
    YELLOW7_DIAG(15, false, 'Y'),
    YELLOW7_NAVI(15, false, 'Y'),
    BLUE7_MID(0, true, 'B'),
    BLUE7_COMMON(0, true, 'B'),
    ICE(3, false, 'N'),
    FEATHER(3, false, 'N'),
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
        return this == YELLOW7_MID || this == YELLOW7_DIAG || this == YELLOW7_NAVI;
    }

    public boolean isBlue7() {
        return this == BLUE7_MID || this == BLUE7_COMMON;
    }

    public char historyCode() {
        return historyCode;
    }
}
