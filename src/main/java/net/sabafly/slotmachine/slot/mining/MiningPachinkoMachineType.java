// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.mining;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

/**
 * Machine type registration for P MINING RUSH (slotmachine:pachinko_mining).
 */
public class MiningPachinkoMachineType implements SlotMachineType {
    public static final Key ID = Key.key("slotmachine", "pachinko_mining");

    private final IntSupplier ballsPerMedalSupplier;
    private final @Nullable MessageService messages;
    private final MiningPachinkoRenderer renderer = new MiningPachinkoRenderer();

    public MiningPachinkoMachineType(IntSupplier ballsPerMedalSupplier) {
        this(ballsPerMedalSupplier, null);
    }

    public MiningPachinkoMachineType(IntSupplier ballsPerMedalSupplier, @Nullable MessageService messages) {
        this.ballsPerMedalSupplier = ballsPerMedalSupplier;
        this.messages = messages;
    }

    @Override
    public Key id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "P MINING RUSH";
    }

    @Override
    public int maxSetting() {
        return MiningPachinkoSpec.MAX_SETTING;
    }

    @Override
    public int defaultSetting() {
        return MiningPachinkoSpec.DEFAULT_SETTING;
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
        MiningPachinkoState state = MiningPachinkoState.fromState(coin, tray, payOut, gameCount, stateJson);
        state.seated = false;
        state.shooting = false;
        return new MiningPachinkoEngine(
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
