// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.Nullable;

public interface SlotMachineType {
    Key id();

    String displayName();

    int maxSetting();

    int defaultSetting();

    SlotMachineEngine createEngine(
            int settingId,
            long coin,
            long tray,
            long payOut,
            long gameCount,
            @Nullable String stateJson,
            SlotStats stats
    );

    default SlotMachineEngine createNewEngine() {
        return createEngine(defaultSetting(), 0L, 0L, 0L, 0L, null, new SlotStats());
    }

    /**
     * Whether this machine type should be displayed using a glowing item frame
     * so its cabinet/LCD screen renders at full brightness regardless of ambient light.
     */
    default boolean glowingFrame() {
        return false;
    }

    default boolean supportsTallMode() {
        return false;
    }

    SlotMachineRenderer renderer();
}
