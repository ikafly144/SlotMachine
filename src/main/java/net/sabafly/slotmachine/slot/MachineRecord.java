package net.sabafly.slotmachine.slot;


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
