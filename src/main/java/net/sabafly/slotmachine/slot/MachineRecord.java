package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;

import java.util.UUID;

public record MachineRecord(
        UUID id,
        String worldName,
        int x,
        int y,
        int z,
        String facing,
        boolean frameVisible,
        boolean frameGlowing,
        Key machineType,
        int settingId,
        long coin,
        long tray,
        long payOut,
        long gameCount,
        String stateJson,
        SlotStats stats
) {
}
