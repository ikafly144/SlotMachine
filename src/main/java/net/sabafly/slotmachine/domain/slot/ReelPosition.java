package net.sabafly.slotmachine.domain.slot;

public enum ReelPosition {
    LEFT,
    CENTER,
    RIGHT;

    public int getIndex() {
        return ordinal();
    }
}
