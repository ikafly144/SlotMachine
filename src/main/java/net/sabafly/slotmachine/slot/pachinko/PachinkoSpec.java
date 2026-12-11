package net.sabafly.slotmachine.slot.pachinko;

import java.util.random.RandomGenerator;

public final class PachinkoSpec {
    public static final int MAX_SETTING = 6;
    public static final int DEFAULT_SETTING = 2;

    public static final long MAX_UPPER_TRAY = 250L;
    public static final int MAX_RESERVES = 4;
    public static final int ST_SPINS = 30;
    public static final int ST_DENOMINATOR = 25;

    public static final int HESO_PAYOUT = 3;
    public static final int DENCHU_PAYOUT = 2;
    public static final int ATTACKER_PAYOUT = 13;
    public static final int ATTACKER_BALLS_PER_ROUND = 8;

    public static final int SMALL_ROUNDS = 4;
    public static final int BIG_ROUNDS = 10;

    // Normal jackpot denominators for settings 1..6 (sweet-digi / light ST)
    private static final int[] NORMAL_DENOMINATORS = {129, 119, 109, 99, 89, 79};

    private PachinkoSpec() {
    }

    public static int clampSetting(int settingId) {
        return Math.max(1, Math.min(MAX_SETTING, settingId));
    }

    public static int normalDenominator(int settingId) {
        return NORMAL_DENOMINATORS[clampSetting(settingId) - 1];
    }

    public static SpinResult drawSpin(RandomGenerator rng, int settingId, boolean stMode) {
        int denom = stMode ? ST_DENOMINATOR : normalDenominator(settingId);
        boolean jackpot = rng.nextInt(denom) == 0;
        if (!jackpot) {
            boolean reach = rng.nextInt(stMode ? 6 : 12) == 0;
            return new SpinResult(false, reach, 0, false);
        }
        boolean enterSt = stMode || rng.nextInt(100) < 60;
        int bigChance = stMode ? 60 : 20;
        int rounds = rng.nextInt(100) < bigChance ? BIG_ROUNDS : SMALL_ROUNDS;
        return new SpinResult(true, true, rounds, enterSt);
    }

    public record SpinResult(boolean jackpot, boolean reach, int rounds, boolean enterSt) {
    }
}
