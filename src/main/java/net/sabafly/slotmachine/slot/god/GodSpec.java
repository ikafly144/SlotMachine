package net.sabafly.slotmachine.slot.god;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Real Million God Triumph (神々の凱旋) faithful probability tables and AT rules.
 */
public final class GodSpec {
    public static final int BET_COINS = 3;
    public static final long MAX_CREDIT = 50L;
    public static final long WAIT_MILLIS = 4100L;
    public static final double REEL_RPM = 80.0;

    public static final int CEILING_GAMES = 1480;
    public static final int PENALTY_GAMES = 5;
    public static final int GG_GAMES = 100;
    public static final int G_ZONE_GAMES = 5;
    public static final int SGG_GAMES = 16;
    public static final int G_STOP_GAMES = 5;
    public static final int HISTORY_SIZE = 5;

    public static final int FREEZE_DURATION_TICKS = 60; // ~3.0s blackout freeze

    /**
     * All 6 possible 3-reel push-order navigations (indices: 0=LEFT, 1=CENTER, 2=RIGHT).
     */
    public static final int[][] PUSH_ORDERS = {
            {0, 1, 2},
            {0, 2, 1},
            {1, 0, 2},
            {1, 2, 0},
            {2, 0, 1},
            {2, 1, 0}
    };

    public record Setting(
            int id,
            int godWeight,
            int red7Weight,
            int yellow7MidWeight,
            int yellow7DiagWeight,
            int yellow7NaviWeight,
            int blue7MidWeight,
            int blue7CommonWeight,
            int iceWeight,
            int featherWeight,
            int baseGgBonusNumerator // out of 1000 scaling factor for direct GG hit
    ) {
    }

    private static final List<Setting> SETTINGS = List.of(
            // Setting 1 (~1/495)
            new Setting(1, 8, 12, 240, 200, 25600, 500, 8400, 1100, 1800, 1000),
            // Setting 2 (~1/465)
            new Setting(2, 8, 12, 248, 205, 25600, 506, 8400, 1100, 1800, 1080),
            // Setting 3 (~1/430)
            new Setting(3, 8, 12, 256, 210, 25600, 512, 8400, 1100, 1800, 1180),
            // Setting 4 (~1/395)
            new Setting(4, 8, 12, 270, 220, 25600, 540, 8400, 1100, 1800, 1300),
            // Setting 5 (~1/360)
            new Setting(5, 8, 12, 285, 230, 25600, 570, 8400, 1100, 1800, 1450),
            // Setting 6 (~1/325)
            new Setting(6, 8, 12, 300, 240, 25600, 600, 8400, 1100, 1800, 1650)
    );

    private GodSpec() {
    }

    public static int maxSetting() {
        return SETTINGS.size();
    }

    public static Setting getSetting(int settingId) {
        int clamped = Math.max(1, Math.min(SETTINGS.size(), settingId));
        return SETTINGS.get(clamped - 1);
    }

    public static GodFlag drawFlag(RandomGenerator rng, int settingId) {
        Setting s = getSetting(settingId);
        int roll = Math.floorMod(rng.nextInt(65536), 65536);
        roll -= s.godWeight();
        if (roll < 0) return GodFlag.GOD;
        roll -= s.red7Weight();
        if (roll < 0) return GodFlag.RED7;
        roll -= s.yellow7MidWeight();
        if (roll < 0) return GodFlag.YELLOW7_MID;
        roll -= s.yellow7DiagWeight();
        if (roll < 0) return GodFlag.YELLOW7_DIAG;
        roll -= s.yellow7NaviWeight();
        if (roll < 0) return GodFlag.YELLOW7_NAVI;
        roll -= s.blue7MidWeight();
        if (roll < 0) return GodFlag.BLUE7_MID;
        roll -= s.blue7CommonWeight();
        if (roll < 0) return GodFlag.BLUE7_COMMON;
        roll -= s.iceWeight();
        if (roll < 0) return GodFlag.ICE;
        roll -= s.featherWeight();
        if (roll < 0) return GodFlag.FEATHER;
        return GodFlag.MISS;
    }

    /**
     * Direct GG trigger probability in permille (out of 1000) during normal mode.
     */
    public static int directGgPermille(int settingId, GodMode mode, GodFlag flag) {
        int base = switch (flag) {
            case YELLOW7_MID -> switch (mode) {
                case LOW -> 60;
                case NORMAL -> 125;
                case HEAVEN_PREP -> 250;
                case HEAVEN_SHORT -> 500;
                case HEAVEN_LONG -> 650;
                case SUPER_HEAVEN -> 850;
            };
            case YELLOW7_DIAG -> switch (mode) {
                case LOW -> 15;
                case NORMAL -> 40;
                case HEAVEN_PREP -> 100;
                case HEAVEN_SHORT -> 250;
                case HEAVEN_LONG -> 400;
                case SUPER_HEAVEN -> 700;
            };
            case BLUE7_MID -> switch (mode) {
                case LOW -> 5;
                case NORMAL -> 20;
                case HEAVEN_PREP -> 60;
                case HEAVEN_SHORT -> 180;
                case HEAVEN_LONG -> 300;
                case SUPER_HEAVEN -> 550;
            };
            case ICE -> switch (mode) {
                case LOW -> 1;
                case NORMAL -> 3;
                case HEAVEN_PREP -> 12;
                case HEAVEN_SHORT -> 40;
                case HEAVEN_LONG -> 80;
                case SUPER_HEAVEN -> 180;
            };
            case MISS -> switch (mode) {
                case HEAVEN_SHORT -> 18;
                case HEAVEN_LONG -> 30;
                case SUPER_HEAVEN -> 75;
                default -> 0;
            };
            default -> 0;
        };
        if (base == 0) return 0;
        int scaled = (base * getSetting(settingId).baseGgBonusNumerator()) / 1000;
        return Math.min(1000, scaled);
    }

    public static GodMode transitionMode(RandomGenerator rng, GodMode current, GodFlag flag) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        return switch (flag) {
            case YELLOW7_MID -> roll < 45 ? current.nextUp() : current;
            case YELLOW7_DIAG -> roll < 28 ? current.nextUp() : current;
            case BLUE7_MID -> roll < 22 ? current.nextUp() : current;
            case ICE -> roll < 12 ? current.nextUp() : current;
            case MISS -> {
                if (current == GodMode.SUPER_HEAVEN && roll < 8) yield GodMode.HEAVEN_LONG;
                if (current == GodMode.HEAVEN_LONG && roll < 6) yield GodMode.HEAVEN_SHORT;
                if (current == GodMode.HEAVEN_SHORT && roll < 10) yield GodMode.NORMAL;
                if (current == GodMode.NORMAL && roll < 2) yield GodMode.LOW;
                yield current;
            }
            default -> current;
        };
    }

    public static GodStage stageForNormalMode(RandomGenerator rng, GodMode mode) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        return switch (mode) {
            case LOW -> roll < 70 ? GodStage.ARGOS : GodStage.OLYMPUS;
            case NORMAL -> roll < 40 ? GodStage.ARGOS : (roll < 85 ? GodStage.OLYMPUS : GodStage.TEMPLE);
            case HEAVEN_PREP -> roll < 30 ? GodStage.OLYMPUS : (roll < 75 ? GodStage.TEMPLE : GodStage.POSEIDON);
            case HEAVEN_SHORT -> roll < 45 ? GodStage.POSEIDON : GodStage.ACROPOLIS;
            case HEAVEN_LONG, SUPER_HEAVEN -> roll < 20 ? GodStage.POSEIDON : GodStage.ACROPOLIS;
        };
    }

    public static int drawLoopRateForNormalGg(RandomGenerator rng) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        if (roll < 2) return 80;
        if (roll < 8) return 50;
        if (roll < 25) return 25;
        return 1;
    }

    public static int drawLoopRateForGod(RandomGenerator rng) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        if (roll < 15) return 80;
        if (roll < 45) return 66;
        return 50;
    }

    public static int drawLoopRateForCeiling(RandomGenerator rng) {
        return Math.floorMod(rng.nextInt(2), 2) == 0 ? 80 : 1;
    }
}
