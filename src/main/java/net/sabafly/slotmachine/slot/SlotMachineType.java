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

    SlotMachineRenderer renderer();
}
