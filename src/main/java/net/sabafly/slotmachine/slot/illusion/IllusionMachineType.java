// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public class IllusionMachineType implements SlotMachineType {
    public static final Key ID = IllusionVariant.CLASSIC.typeId();
    public static final Key MY_ILLUSION_V_ID = IllusionVariant.MY_ILLUSION_V.typeId();
    public static final Key FUNKY_ILLUSION_2_ID = IllusionVariant.FUNKY_ILLUSION_2.typeId();
    public static final int DEFAULT_SETTING = 2;

    private final IllusionVariant variant;
    private final @Nullable MessageService messages;
    private final IllusionScreenRenderer renderer = new IllusionScreenRenderer();

    public IllusionMachineType() {
        this(IllusionVariant.CLASSIC, null);
    }

    public IllusionMachineType(@Nullable MessageService messages) {
        this(IllusionVariant.CLASSIC, messages);
    }

    public IllusionMachineType(IllusionVariant variant) {
        this(variant, null);
    }

    public IllusionMachineType(IllusionVariant variant, @Nullable MessageService messages) {
        this.variant = Objects.requireNonNull(variant, "variant");
        this.messages = messages;
    }

    public IllusionVariant variant() {
        return variant;
    }

    @Override
    public Key id() {
        return variant.typeId();
    }

    @Override
    public String displayName() {
        return variant.displayName();
    }

    @Override
    public int maxSetting() {
        return variant.settingSet().size();
    }

    @Override
    public int defaultSetting() {
        return variant.defaultSetting();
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
        IllusionRamData ram = IllusionRamData.fromState(coin, tray, payOut, gameCount, stateJson);
        return new IllusionEngine(
                variant,
                settingId,
                ram,
                stats != null ? stats : new SlotStats(),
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
