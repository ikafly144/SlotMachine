// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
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
        SlotStats stats,
        boolean tallMode
) {
    public MachineRecord(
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
        this(id, worldName, x, y, z, facing, frameVisible, frameGlowing, machineType,
                settingId, coin, tray, payOut, gameCount, stateJson, stats, false);
    }
}
