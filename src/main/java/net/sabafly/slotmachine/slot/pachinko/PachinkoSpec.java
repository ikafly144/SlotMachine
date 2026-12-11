package net.sabafly.slotmachine.slot.pachinko;

import java.util.random.RandomGenerator;

public final class PachinkoSpec {
    public static final int MAX_SETTING = 6;
    public static final int DEFAULT_SETTING = 3;

    public static final long MAX_UPPER_TRAY = 250L;
    public static final int MAX_RESERVES = 4;

    // Fixed sweet-digi ST specs shared across all settings (1-6 adjust nails only, like real pachinko)
    public static final int NORMAL_DENOMINATOR = 99;
    public static final int ST_SPINS = 30;
    public static final int ST_DENOMINATOR = 25;

    public static final int HESO_PAYOUT = 3;
    public static final int DENCHU_PAYOUT = 2;
    public static final int ATTACKER_PAYOUT = 13;
    public static final int ATTACKER_BALLS_PER_ROUND = 8;

    public static final int SMALL_ROUNDS = 4;
    public static final int BIG_ROUNDS = 10;

    public record NailSetting(
            int settingId,
            int leftHesoPercent,
            int centerHesoPercent,
            double inochiHalfGap,
            double hakamaSpread,
            double yoriBiasX
    ) {
    }

    // Settings 1..6 dramatically change both Heso entry probability and visible nail opening
    private static final NailSetting[] NAIL_SETTINGS = {
            new NailSetting(1, 3, 2, 3.0, -3.0, -2.5),   // ガチガチ渋釘 (~7.5回転/250玉)
            new NailSetting(2, 4, 3, 4.5, -1.5, -1.5),   // やや渋釘 (~10回転/250玉)
            new NailSetting(3, 6, 4, 6.0, 0.0, 0.0),     // 標準釘 (~15回転/250玉)
            new NailSetting(4, 8, 6, 7.5, 1.5, 1.5),     // やや甘釘 (~20回転/250玉)
            new NailSetting(5, 10, 7, 9.0, 3.0, 2.5),    // 甘釘 (~25回転/250玉)
            new NailSetting(6, 13, 9, 11.0, 4.5, 3.5)    // 激甘お祭り釘 (~32.5回転/250玉)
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
        int denom = stMode ? ST_DENOMINATOR : NORMAL_DENOMINATOR;
        boolean jackpot = rng.nextInt(denom) == 0;
        if (!jackpot) {
            boolean reach = rng.nextInt(stMode ? 5 : 11) == 0;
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
