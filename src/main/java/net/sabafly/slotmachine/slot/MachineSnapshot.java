package net.sabafly.slotmachine.slot;

public record MachineSnapshot(
        int settingId,
        long coin,
        long tray,
        long payOut,
        long gameCount,
        String stateJson,
        SlotStats stats
) {
}
