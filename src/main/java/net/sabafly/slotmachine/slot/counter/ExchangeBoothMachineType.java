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

public class ExchangeBoothMachineType implements SlotMachineType {
    public static final Key ID = Key.key("slotmachine", "exchange_booth");

    private final CounterScreenRenderer renderer = new CounterScreenRenderer(CounterMachineEngine.CounterKind.EXCHANGE_BOOTH);
    private final @Nullable MessageService messages;

    public ExchangeBoothMachineType() {
        this(null);
    }

    public ExchangeBoothMachineType(@Nullable MessageService messages) {
        this.messages = messages;
    }

    @Override
    public Key id() {
        return ID;
    }

    @Override
    public String displayName() {
        return messages != null ? messages.getRaw("display.exchange-booth-name") : "Exchange Booth";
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
        return new CounterMachineEngine(ID, CounterMachineEngine.CounterKind.EXCHANGE_BOOTH, new SlotStats(), messages);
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
        return new CounterMachineEngine(ID, CounterMachineEngine.CounterKind.EXCHANGE_BOOTH, stats, messages);
    }

    @Override
    public SlotMachineRenderer renderer() {
        return renderer;
    }
}
