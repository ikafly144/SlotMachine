package net.sabafly.slotmachine.slot.juggler;

public enum ReelPosition {
    LEFT,
    CENTER,
    RIGHT;

    public int getIndex() {
        return ordinal();
    }
}
