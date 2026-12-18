// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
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
