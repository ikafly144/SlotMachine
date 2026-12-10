package net.sabafly.slotmachine.domain.machine;

import net.sabafly.slotmachine.domain.slot.SettingSet;
import net.sabafly.slotmachine.domain.slot.SlotRamData;
import net.sabafly.slotmachine.domain.slot.SlotStats;
import net.sabafly.slotmachine.domain.slot.WheelSet;

import java.util.UUID;

public record MachineRecord(
        UUID id,
        String worldName,
        int x,
        int y,
        int z,
        String facing,
        boolean frameVisible,
        boolean frameGlowing,
        WheelSet wheelSet,
        SettingSet settingSet,
        int settingId,
        SlotRamData ramData,
        SlotStats stats
) {
}
