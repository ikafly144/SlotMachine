// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.counter;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import org.jetbrains.annotations.Nullable;

public class PrizeCounterMachineType implements SlotMachineType {
    public static final Key ID = Key.key("slotmachine", "prize_counter");

    private final CounterScreenRenderer renderer = new CounterScreenRenderer(CounterMachineEngine.CounterKind.PRIZE_COUNTER);
    private final @Nullable MessageService messages;

    public PrizeCounterMachineType() {
        this(null);
    }

    public PrizeCounterMachineType(@Nullable MessageService messages) {
        this.messages = messages;
    }

    @Override
    public Key id() {
        return ID;
    }

    @Override
    public String displayName() {
        return messages != null ? messages.getRaw("display.prize-counter-name") : "Prize Counter";
    }

    @Override
    public int defaultSetting() {
        return 1;
    }

    @Override
    public int maxSetting() {
        return 1;
    }

    @Override
    public SlotMachineEngine createNewEngine() {
        return new CounterMachineEngine(ID, CounterMachineEngine.CounterKind.PRIZE_COUNTER, new SlotStats(), messages);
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
        return new CounterMachineEngine(ID, CounterMachineEngine.CounterKind.PRIZE_COUNTER, stats, messages);
    }

    @Override
    public SlotMachineRenderer renderer() {
        return renderer;
    }
}
