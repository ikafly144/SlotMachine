// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import org.jetbrains.annotations.Nullable;

public class GodMachineType implements SlotMachineType {
    public static final Key ID = Key.key("slotmachine", "god");

    private final GodScreenRenderer renderer = new GodScreenRenderer();

    @Override
    public Key id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "MILLION GOD";
    }

    @Override
    public int maxSetting() {
        return GodSpec.maxSetting();
    }

    @Override
    public int defaultSetting() {
        return 1;
    }

    @Override
    public boolean glowingFrame() {
        return true;
    }

    @Override
    public SlotMachineEngine createEngine(
            int settingId,
            long coin,
            long tray,
            long payOut,
            long gameCount,
            @Nullable String stateJson,
            SlotStats stats
    ) {
        GodState state = GodState.fromState(coin, tray, payOut, gameCount, stateJson);
        return new GodEngine(ID, settingId, state, stats);
    }

    @Override
    public SlotMachineRenderer renderer() {
        return renderer;
    }
}
