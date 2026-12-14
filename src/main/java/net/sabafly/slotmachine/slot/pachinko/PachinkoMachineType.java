// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

public class PachinkoMachineType implements SlotMachineType {
    public static final Key ID = Key.key("slotmachine", "wither_pachinko");
    public static final Key LEGACY_ID = Key.key("slotmachine", "pachinko");

    private final IntSupplier ballsPerMedalSupplier;
    private final @Nullable MessageService messages;
    private final PachinkoScreenRenderer renderer = new PachinkoScreenRenderer();

    public PachinkoMachineType(IntSupplier ballsPerMedalSupplier) {
        this(ballsPerMedalSupplier, null);
    }

    public PachinkoMachineType(IntSupplier ballsPerMedalSupplier, @Nullable MessageService messages) {
        this.ballsPerMedalSupplier = ballsPerMedalSupplier;
        this.messages = messages;
    }

    @Override
    public Key id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "P WITHER BATTLE";
    }

    @Override
    public int maxSetting() {
        return PachinkoSpec.MAX_SETTING;
    }

    @Override
    public int defaultSetting() {
        return PachinkoSpec.DEFAULT_SETTING;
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
        PachinkoState state = PachinkoState.fromState(coin, tray, payOut, gameCount, stateJson);
        state.seated = false;
        state.shooting = false;
        return new PachinkoEngine(
                ID,
                settingId,
                state,
                stats != null ? stats : new SlotStats(),
                ballsPerMedalSupplier,
                messages
        );
    }

    @Override
    public boolean glowingFrame() {
        return true;
    }

    @Override
    public boolean supportsTallMode() {
        return true;
    }

    @Override
    public SlotMachineRenderer renderer() {
        return renderer;
    }
}
