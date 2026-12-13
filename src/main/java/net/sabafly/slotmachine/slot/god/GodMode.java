package net.sabafly.slotmachine.slot.god;

public enum GodMode {
    LOW,
    NORMAL,
    HEAVEN_PREP,
    HEAVEN_SHORT,
    HEAVEN_LONG,
    SUPER_HEAVEN;

    public GodMode nextUp() {
        int next = Math.min(values().length - 1, ordinal() + 1);
        return values()[next];
    }

    public GodMode nextDown() {
        int prev = Math.max(0, ordinal() - 1);
        return values()[prev];
    }
}
