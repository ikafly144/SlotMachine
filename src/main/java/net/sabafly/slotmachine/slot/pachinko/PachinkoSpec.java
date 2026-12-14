// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import java.util.random.RandomGenerator;

public final class PachinkoSpec {
    public static final int MAX_SETTING = 6;
    public static final int DEFAULT_SETTING = 3;

    public static final long MAX_UPPER_TRAY = 250L;
    public static final int MAX_RESERVES = 4;

    // Fixed sweet-digi short-ST specs shared across all settings (1-6 adjust nails only, like real pachinko)
    public static final int NORMAL_DENOMINATOR = 99;
    public static final int ST_SPINS = 10;
    public static final int ST_HIT_NUMERATOR = 2;     // Exact 2/17 = 1/8.5 (~71.4% 10-spin continuation)
    public static final int ST_HIT_DENOMINATOR = 17;
    public static final int ST_LAST_TENSION_SPINS = 3;

    public static final int HESO_PAYOUT = 1;
    public static final int DENCHU_PAYOUT = 2;
    public static final int ATTACKER_PAYOUT = 13;
    public static final int ATTACKER_BALLS_PER_ROUND = 8;

    public static final int SMALL_ROUNDS = 4;
    public static final int BIG_ROUNDS = 10;

    public record NailSetting(
            int settingId,
            int leftHesoPercent,
            double inochiHalfGap,
            double hakamaSpread,
            double yoriBiasX
    ) {
    }

    // Settings 1..6 dramatically change both Heso entry probability and visible nail opening
    // 2x2 ball scale: Inochi-kugi full gap spans 3.0px (Setting 1) to 6.5px (Setting 6)
    private static final NailSetting[] NAIL_SETTINGS = {
            new NailSetting(1, 3, 1.50, -1.5, -1.2),  // ガチガチ渋釘 (~7.5回転/250玉)
            new NailSetting(2, 4, 1.85, -0.8, -0.6),  // やや渋釘 (~10回転/250玉)
            new NailSetting(3, 6, 2.25, 0.0, 0.0),    // 標準釘 (~15回転/250玉)
            new NailSetting(4, 8, 2.60, 0.6, 0.6),    // やや甘釘 (~20回転/250玉)
            new NailSetting(5, 10, 2.95, 1.2, 1.0),   // 甘釘 (~25回転/250玉)
            new NailSetting(6, 13, 3.25, 1.8, 1.5)    // 激甘お祭り釘 (~32.5回転/250玉)
    };

    private PachinkoSpec() {
    }

    public static int clampSetting(int settingId) {
        return Math.max(1, Math.min(MAX_SETTING, settingId));
    }

    public static NailSetting nailSetting(int settingId) {
        return NAIL_SETTINGS[clampSetting(settingId) - 1];
    }

    public static SpinResult drawSpin(RandomGenerator rng, boolean stMode) {
        boolean jackpot = stMode
                ? (rng.nextInt(ST_HIT_DENOMINATOR) < ST_HIT_NUMERATOR)
                : (rng.nextInt(NORMAL_DENOMINATOR) == 0);
        if (!jackpot) {
            boolean reach = rng.nextInt(stMode ? 6 : 11) == 0;
            return new SpinResult(false, reach, 0, false);
        }
        boolean enterSt = stMode || rng.nextInt(100) < 60;
        int bigChance = stMode ? 60 : 25;
        int rounds = rng.nextInt(100) < bigChance ? BIG_ROUNDS : SMALL_ROUNDS;
        return new SpinResult(true, true, rounds, enterSt);
    }

    public record SpinResult(boolean jackpot, boolean reach, int rounds, boolean enterSt) {
    }
}
