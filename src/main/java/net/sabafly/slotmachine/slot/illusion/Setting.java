// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

public record Setting(
        int big,
        int reg,
        int bigCherry,
        int regCherry,
        int bell,
        int cherry,
        int grape,
        int replay,
        int clown
) {
    public static final Setting DEBUG = new Setting(0, 0, 32768, 32768, 0, 0, 0, 0, 0);
    // 6号機ボーナス中: 1枚掛けで毎ゲームブドウ（ボーナス中14枚役）が成立
    public static final Setting BONUS = new Setting(0, 0, 0, 0, 0, 0, 65536, 0, 0);
}
