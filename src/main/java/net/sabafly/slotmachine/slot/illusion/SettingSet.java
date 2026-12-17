// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import java.util.List;

public enum SettingSet {
    ILLUSION(List.of(
            new Setting(128, 96, 58, 48, 1839, 64, 8192, 8977, 64),
            new Setting(169, 152, 58, 53, 1839, 64, 8192, 8977, 64),
            new Setting(196, 164, 58, 60, 1839, 64, 8192, 8977, 64),
            new Setting(221, 198, 60, 62, 1839, 64, 10886, 8977, 64),
            new Setting(255, 245, 60, 76, 1839, 64, 10886, 8977, 64),
            new Setting(255, 255, 60, 76, 1839, 64, 11338, 8977, 64)
    )),
    /**
     * My Illusion V (6th-gen):
     * Setting 1..6:
     * BIG 1/273.1 .. 1/229.1, REG 1/409.6 .. 1/229.1 (Setting 6 is 1:1, combined 1/114.6),
     * Grape 1/5.90 .. 1/5.66, Cherry ~1/38, Replay 1/7.30.
     * Parameter order: (big, reg, bigCherry, regCherry, cherry, bell, grape, replay, clown)
     * Note: Setting record field order is (big, reg, bigCherry, regCherry, bell, cherry, grape, replay, clown)
     * Wait: in Flag.generate(), setting.cherry() is non-dup cherry and setting.bell() is bell!
     */
    MY_ILLUSION_V(List.of(
            new Setting(151, 101, 89, 59, 64, 1720, 11108, 8980, 64),
            new Setting(158, 103, 84, 67, 64, 1720, 11203, 8980, 64),
            new Setting(161, 133, 85, 62, 64, 1720, 11299, 8980, 64),
            new Setting(175, 152, 83, 74, 64, 1720, 11338, 8980, 64),
            new Setting(185, 163, 88, 81, 64, 1720, 11378, 8980, 64),
            new Setting(193, 197, 93, 89, 64, 1720, 11579, 8980, 64)
    )),
    /**
     * Funky Illusion 2 (6th-gen):
     * Setting 1..6:
     * BIG 1/266.4 .. 1/219.9 (BIG-heavy), REG 1/439.8 .. 1/262.1 (combined 1/165.9 .. 1/119.6),
     * Grape 1/5.93 .. 1/5.68, Cherry ~1/35.6, Replay 1/7.30.
     */
    FUNKY_ILLUSION_2(List.of(
            new Setting(162, 104, 84, 45, 63, 1840, 11052, 8980, 64),
            new Setting(163, 112, 90, 49, 63, 1840, 11127, 8980, 64),
            new Setting(166, 128, 90, 51, 63, 1840, 11260, 8980, 64),
            new Setting(171, 146, 92, 57, 63, 1840, 11280, 8980, 64),
            new Setting(174, 162, 99, 57, 63, 1840, 11378, 8980, 64),
            new Setting(195, 186, 103, 64, 63, 1840, 11538, 8980, 64)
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
