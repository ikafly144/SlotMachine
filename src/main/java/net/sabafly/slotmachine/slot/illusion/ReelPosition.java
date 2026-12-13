package net.sabafly.slotmachine.slot.illusion;

public enum ReelPosition {
    LEFT,
    CENTER,
    RIGHT;

    public int getIndex() {
        return ordinal();
    }
}
