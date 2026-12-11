package net.sabafly.slotmachine.slot.juggler;

import java.util.List;

public enum SettingSet {
    JUGGLER(List.of(
            new Setting(128, 96, 58, 48, 1839, 64, 8192, 8977, 64),
            new Setting(169, 152, 58, 53, 1839, 64, 8192, 8977, 64),
            new Setting(196, 164, 58, 60, 1839, 64, 8192, 8977, 64),
            new Setting(221, 198, 60, 62, 1839, 64, 10886, 8977, 64),
            new Setting(255, 245, 60, 76, 1839, 64, 10886, 8977, 64),
            new Setting(255, 255, 60, 76, 1839, 64, 11338, 8977, 64)
    ));

    public static final int MAX_SETTING = 6;

    private final List<Setting> settings;

    SettingSet(List<Setting> settings) {
        this.settings = settings;
    }

    public Setting get(int settingId) {
        int clamped = Math.max(1, Math.min(settings.size(), settingId));
        return settings.get(clamped - 1);
    }

    public int size() {
        return settings.size();
    }
}
