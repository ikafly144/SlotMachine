package net.sabafly.slotmachine.slot.juggler;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public class JugglerMachineType implements SlotMachineType {
    public static final Key ID = JugglerVariant.CLASSIC.typeId();
    public static final Key MY_JUGGLER_V_ID = JugglerVariant.MY_JUGGLER_V.typeId();
    public static final Key FUNKY_JUGGLER_2_ID = JugglerVariant.FUNKY_JUGGLER_2.typeId();
    public static final int DEFAULT_SETTING = 2;

    private final JugglerVariant variant;
    private final JugglerScreenRenderer renderer = new JugglerScreenRenderer();

    public JugglerMachineType() {
        this(JugglerVariant.CLASSIC);
    }

    public JugglerMachineType(JugglerVariant variant) {
        this.variant = Objects.requireNonNull(variant, "variant");
    }

    public JugglerVariant variant() {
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
        JugglerRamData ram = JugglerRamData.fromState(coin, tray, payOut, gameCount, stateJson);
        return new JugglerEngine(
                variant,
                settingId,
                ram,
                stats != null ? stats : new SlotStats()
        );
    }

    @Override
    public boolean glowingFrame() {
        return true;
    }

    @Override
    public SlotMachineRenderer renderer() {
        return renderer;
    }
}
