package net.sabafly.slotmachine.slot;

public enum ReelPosition {
    LEFT,
    CENTER,
    RIGHT;

    public int getIndex() {
        return ordinal();
    }
}
