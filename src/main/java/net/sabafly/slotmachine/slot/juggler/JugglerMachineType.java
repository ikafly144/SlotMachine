package net.sabafly.slotmachine.slot.juggler;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotMachineRenderer;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import org.jetbrains.annotations.Nullable;

public class JugglerMachineType implements SlotMachineType {
    public static final Key ID = Key.key("slotmachine", "juggler");
    public static final int DEFAULT_SETTING = 2;

    private final JugglerScreenRenderer renderer = new JugglerScreenRenderer();

    @Override
    public Key id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "JUGGLER";
    }

    @Override
    public int maxSetting() {
        return SettingSet.JUGGLER.size();
    }

    @Override
    public int defaultSetting() {
        return DEFAULT_SETTING;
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
                ID,
                WheelSet.JUGGLER,
                SettingSet.JUGGLER,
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
