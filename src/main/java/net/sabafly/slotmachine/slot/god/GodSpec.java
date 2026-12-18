// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

import java.util.random.RandomGenerator;

/**
 * Smaslot Million God - Kamigami no Kiseki (スマスロ ミリオンゴッド-神々の軌跡-)
 * probability tables, mode transitions, Gaia / Z-ZONE / Z-GAME / planetary SGG / GG rules.
 */
public final class GodSpec {
    public static final int BET_COINS = 3;
    public static final long MAX_CREDIT = 50L;
    public static final long WAIT_MILLIS = 4100L;
    public static final double REEL_RPM = 80.0;

    public static final int CEILING_GAMES = 1480;
    public static final int PENALTY_GAMES = 5;
    public static final int GG_GAMES = 50; // 1 set = 50G, ~7.0 net coins/G
    public static final int G_ZONE_GAMES = 5;
    public static final int GAIA_GUARANTEE_GAMES = 9;
    public static final int Z_ZONE_GAMES = 5;
    public static final int SGG_RETRY_GAMES = 3;
    public static final int HISTORY_SIZE = 5;

    public static final int FREEZE_DURATION_TICKS = 60; // ~3.0s blackout freeze

    public static final int[][] PUSH_ORDERS = {
            {0, 1, 2},
            {0, 2, 1},
            {1, 0, 2},
            {1, 2, 0},
            {2, 0, 1},
            {2, 1, 0}
    };

    // Flag weights out of 65536 (common across all settings per real machine)
    private static final int W_GOD = 4;             // 1/16384
    private static final int W_SP_ROLE = 1;         // 1/65536
    private static final int W_RED7 = 10;           // ~1/6554 (~1/6900)
    private static final int W_RED7_FAKE = 70;      // 1/936.2
    private static final int W_YELLOW7_COMMON = 43; // 1/1524.1
    private static final int W_YELLOW7_MID = 68;    // 1/963.8
    private static final int W_YELLOW7_DIAG = 352;  // 1/186.2
    private static final int W_YELLOW7_LOWER = 3562;// 1/18.4
    private static final int W_YELLOW7_NAVI = 38550;// 1/1.7
    private static final int W_GAIA_BELL = 1743;    // 1/37.6
    private static final int W_BLUE7_MID = 600;     // 1/109.2
    private static final int W_BLUE7_UPPER = 8296;  // 1/7.9
    // Remaining 12237 -> MISS (~1/5.35)

    private static final int MAX_SETTING = 6;

    public enum GaiaMode {
        GAIA_LOW,
        GAIA_NORMAL,
        GAIA_HEAVEN
    }

    public enum BackMode {
        BACK_NORMAL,
        BACK_HEAVEN
    }

    private GodSpec() {
    }

    public static int maxSetting() {
        return MAX_SETTING;
    }

    public static int clampSetting(int settingId) {
        return Math.max(1, Math.min(MAX_SETTING, settingId));
    }

    public static GodFlag drawFlag(RandomGenerator rng, int settingId) {
        int roll = Math.floorMod(rng.nextInt(65536), 65536);
        roll -= W_GOD;
        if (roll < 0) return GodFlag.GOD;
        roll -= W_SP_ROLE;
        if (roll < 0) return GodFlag.SP_ROLE;
        roll -= W_RED7;
        if (roll < 0) return GodFlag.RED7;
        roll -= W_RED7_FAKE;
        if (roll < 0) return GodFlag.RED7_FAKE;
        roll -= W_YELLOW7_COMMON;
        if (roll < 0) return GodFlag.YELLOW7_COMMON;
        roll -= W_YELLOW7_MID;
        if (roll < 0) return GodFlag.YELLOW7_MID;
        roll -= W_YELLOW7_DIAG;
        if (roll < 0) return GodFlag.YELLOW7_DIAG;
        roll -= W_YELLOW7_LOWER;
        if (roll < 0) return GodFlag.YELLOW7_LOWER;
        roll -= W_YELLOW7_NAVI;
        if (roll < 0) return GodFlag.YELLOW7_NAVI;
        roll -= W_GAIA_BELL;
        if (roll < 0) return GodFlag.GAIA_BELL;
        roll -= W_BLUE7_MID;
        if (roll < 0) return GodFlag.BLUE7_MID;
        roll -= W_BLUE7_UPPER;
        if (roll < 0) return GodFlag.BLUE7_UPPER;
        return GodFlag.MISS;
    }

    /**
     * Direct GG trigger probability in per-10000 (0.01% units) during NORMAL phase,
     * matching p-town.dmm.com/machines/4961 tables.
     */
    public static int directGgPer10000(int settingId, GodMode mode, BackMode backMode, GodFlag flag) {
        int s = clampSetting(settingId);
        if (flag == GodFlag.SP_ROLE) {
            return 5000; // 50.0%
        }
        // Back Heaven (裏天国) makes lower yellow 7 a big chance
        if (backMode == BackMode.BACK_HEAVEN && flag == GodFlag.YELLOW7_LOWER) {
            return 1250; // 12.5%
        }
        return switch (mode) {
            case LOW_A, LOW_B, HEAVEN_PREP -> switch (flag) {
                case YELLOW7_MID -> 750;       // 7.5%
                case YELLOW7_DIAG -> 70;       // 0.7%
                case YELLOW7_COMMON -> 250;    // 2.5%
                case BLUE7_MID -> 20;          // 0.2%
                case YELLOW7_LOWER -> 0;
                default -> (s == 6) ? 4 : (s == 4 ? 2 : 1); // 0.01% ~ 0.04%
            };
            case NORMAL -> switch (flag) {
                case YELLOW7_MID -> 1500;      // 15.0%
                case YELLOW7_DIAG -> 350;      // 3.5%
                case YELLOW7_COMMON -> 500;    // 5.0%
                case BLUE7_MID -> 30;          // 0.3%
                case YELLOW7_LOWER -> 0;
                default -> switch (s) {
                    case 2 -> 2;
                    case 4 -> 3;
                    case 6 -> 4;
                    default -> 1;
                };
            };
            case HEAVEN -> switch (flag) {
                case YELLOW7_MID -> 8000;      // 80.0%
                case YELLOW7_DIAG -> 6000;     // 60.0%
                case YELLOW7_COMMON -> 7000;   // 70.0%
                case BLUE7_MID -> 4000;        // 40.0%
                case YELLOW7_LOWER -> 0;
                default -> 340;                // 3.4%
            };
            case SUPER_HEAVEN -> switch (flag) {
                case YELLOW7_MID -> 9000;      // 90.0%
                case YELLOW7_DIAG -> 8000;     // 80.0%
                case YELLOW7_COMMON -> 8500;   // 85.0%
                case BLUE7_MID -> 7500;        // 75.0%
                case YELLOW7_LOWER -> 0;
                default -> 540;                // 5.4%
            };
        };
    }

    /**
     * History streak GG probability in per-10000 (0.01% units) during NORMAL phase.
     */
    public static int historyGgPer10000(int settingId, int yStreak, int bStreak) {
        int s = clampSetting(settingId);
        boolean even = (s % 2 == 0);
        int yProb = 0;
        if (yStreak >= 5) yProb = 10000;
        else if (yStreak == 4) yProb = 2030; // 20.3%
        else if (yStreak == 3) yProb = 40;   // 0.4%

        int bProb = 0;
        if (bStreak >= 5) bProb = 10000;
        else if (bStreak == 4) bProb = even ? 5000 : 3320; // 50.0% / 33.2%
        else if (bStreak == 3) bProb = even ? 1020 : 120;  // 10.2% / 1.2%

        return Math.max(yProb, bProb);
    }

    /**
     * Gaia stage direct GG probability in per-10000 (0.01% units).
     */
    public static int gaiaDirectGgPer10000(GodFlag flag) {
        return switch (flag) {
            case YELLOW7_MID, SP_ROLE -> 10000; // 100%
            case YELLOW7_DIAG, YELLOW7_COMMON -> 6250; // 62.5%
            case BLUE7_MID -> 5000;             // 50.0%
            default -> 160;                     // 1.6%
        };
    }

    /**
     * Gaia stage history streak GG probability in per-10000 (0.01% units).
     */
    public static int gaiaHistoryGgPer10000(int yStreak, int bStreak) {
        int yProb = switch (Math.min(5, yStreak)) {
            case 5 -> 10000;
            case 4 -> 5000;
            case 3 -> 1020;
            case 2, 1 -> 120;
            default -> 0;
        };
        int bProb = switch (Math.min(5, bStreak)) {
            case 5 -> 10000;
            case 4 -> 7500;
            case 3 -> 2500;
            case 2, 1 -> 590;
            default -> 0;
        };
        return Math.max(yProb, bProb);
    }

    /**
     * Z-ZONE promotion probability on GG win (per-1000, non-Gaia). Setting 5 strongly favored (11.6%).
     */
    public static int zZoneUpgradePermille(int settingId, boolean fromGaia) {
        if (fromGaia) {
            return 150; // 15.0%
        }
        return switch (clampSetting(settingId)) {
            case 1 -> 12;  // 1.2%
            case 3 -> 42;  // 4.2%
            case 5 -> 116; // 11.6%
            default -> 10; // 1.0% (Settings 2, 4, 6)
        };
    }

    /**
     * Pre-announcement (本前兆) game count distribution (4 ~ 24G, centered around 12~17G).
     */
    public static int drawPrequelGames(RandomGenerator rng, boolean fromHistory) {
        if (fromHistory) {
            // History triggers use 9 ~ 12G
            return 9 + Math.floorMod(rng.nextInt(4), 4);
        }
        int roll = Math.floorMod(rng.nextInt(100), 100);
        if (roll < 5) return 4 + Math.floorMod(rng.nextInt(5), 5);   // 4-8G
        if (roll < 20) return 9 + Math.floorMod(rng.nextInt(4), 4);  // 9-12G
        if (roll < 85) return 13 + Math.floorMod(rng.nextInt(5), 5); // 13-17G
        return 18 + Math.floorMod(rng.nextInt(7), 7);                // 18-24G
    }

    /**
     * Draw reset ceiling games (510G: 15.2%, 1000G: 20.3%, 1480G: 64.5%).
     */
    public static int drawResetCeiling(RandomGenerator rng) {
        int roll = Math.floorMod(rng.nextInt(1000), 1000);
        if (roll < 152) return 510;
        if (roll < 355) return 1000;
        return CEILING_GAMES;
    }

    /**
     * Ceiling reward: returns loop rate (1, 25, 50, 80 each 16.7%, or -1 meaning 1% loop + Z-ZONE at 33.2%).
     */
    public static int drawCeilingReward(RandomGenerator rng) {
        int roll = Math.floorMod(rng.nextInt(1000), 1000);
        if (roll < 332) return -1; // 1% loop + Z-ZONE
        if (roll < 499) return 80;
        if (roll < 666) return 50;
        if (roll < 833) return 25;
        return 1;
    }

    /**
     * Gaia Bell target quota based on GaiaMode.
     */
    public static int drawGaiaQuota(RandomGenerator rng, GaiaMode gaiaMode) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        return switch (gaiaMode) {
            case GAIA_HEAVEN -> 1 + Math.floorMod(rng.nextInt(3), 3); // 1~3
            case GAIA_NORMAL -> {
                if (roll < 10) yield 1;
                if (roll < 36) yield 3;
                if (roll < 64) yield 5;
                if (roll < 82) yield 7;
                if (roll < 92) yield 9;
                yield 11 + Math.floorMod(rng.nextInt(3), 3);
            }
            case GAIA_LOW -> {
                if (roll < 13) yield 3;
                if (roll < 24) yield 5;
                if (roll < 40) yield 7;
                if (roll < 56) yield 9;
                if (roll < 76) yield 11;
                if (roll < 94) yield 13;
                yield 15;
            }
        };
    }

    public static int gaiaTransitionPermille(GaiaMode gaiaMode) {
        return switch (gaiaMode) {
            case GAIA_LOW -> 102;    // 10.2%
            case GAIA_NORMAL -> 301; // 30.1%
            case GAIA_HEAVEN -> 668; // 66.8%
        };
    }

    public static GaiaMode nextGaiaMode(RandomGenerator rng, GaiaMode current) {
        int roll = Math.floorMod(rng.nextInt(1000), 1000);
        return switch (current) {
            case GAIA_LOW -> roll < 801 ? GaiaMode.GAIA_LOW : (roll < 996 ? GaiaMode.GAIA_NORMAL : GaiaMode.GAIA_HEAVEN);
            case GAIA_NORMAL -> roll < 500 ? GaiaMode.GAIA_LOW : (roll < 949 ? GaiaMode.GAIA_NORMAL : GaiaMode.GAIA_HEAVEN);
            case GAIA_HEAVEN -> roll < 125 ? GaiaMode.GAIA_LOW : (roll < 250 ? GaiaMode.GAIA_NORMAL : GaiaMode.GAIA_HEAVEN);
        };
    }

    public static GodMode transitionMode(RandomGenerator rng, GodMode current, GodFlag flag) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        return switch (flag) {
            case SP_ROLE -> GodMode.SUPER_HEAVEN;
            case YELLOW7_MID, YELLOW7_COMMON -> roll < 50 ? current.nextUp() : current;
            case YELLOW7_DIAG -> roll < 30 ? current.nextUp() : current;
            case BLUE7_MID -> roll < 22 ? current.nextUp() : current;
            case RED7_FAKE -> roll < 18 ? current.nextUp() : current;
            case MISS -> {
                if (current == GodMode.SUPER_HEAVEN && roll < 8) yield GodMode.HEAVEN;
                if (current == GodMode.HEAVEN && roll < 10) yield GodMode.NORMAL;
                if (current == GodMode.NORMAL && roll < 3) yield GodMode.LOW_B;
                if (current == GodMode.LOW_B && roll < 3) yield GodMode.LOW_A;
                yield current;
            }
            default -> current;
        };
    }

    public static BackMode transitionBackMode(RandomGenerator rng, BackMode current, GodFlag flag) {
        int roll = Math.floorMod(rng.nextInt(1000), 1000);
        if (current == BackMode.BACK_NORMAL) {
            if (flag == GodFlag.YELLOW7_LOWER && roll < 15) return BackMode.BACK_HEAVEN;
            if (flag == GodFlag.BLUE7_MID && roll < 40) return BackMode.BACK_HEAVEN;
            return BackMode.BACK_NORMAL;
        }
        // Back Heaven falls back occasionally on MISS
        if (flag == GodFlag.MISS && roll < 35) return BackMode.BACK_NORMAL;
        return BackMode.BACK_HEAVEN;
    }

    public static GodStage stageForNormalMode(RandomGenerator rng, GodMode mode, boolean inPrequel) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        if (inPrequel) {
            if (roll < 55) return GodStage.ATHENA;
            if (roll < 85) return GodStage.ACROPOLIS;
            return GodStage.ARTEMIS;
        }
        return switch (mode) {
            case LOW_A -> roll < 45 ? GodStage.APOLLO : (roll < 80 ? GodStage.APHRODITE : GodStage.ARTEMIS);
            case LOW_B -> roll < 30 ? GodStage.APOLLO : (roll < 65 ? GodStage.APHRODITE : GodStage.ARTEMIS);
            case NORMAL -> roll < 25 ? GodStage.APHRODITE : (roll < 65 ? GodStage.ARTEMIS : GodStage.ACROPOLIS);
            case HEAVEN_PREP -> roll < 35 ? GodStage.ARTEMIS : (roll < 85 ? GodStage.ACROPOLIS : GodStage.ATHENA);
            case HEAVEN -> roll < 45 ? GodStage.ACROPOLIS : GodStage.ATHENA;
            case SUPER_HEAVEN -> roll < 20 ? GodStage.ACROPOLIS : GodStage.ATHENA;
        };
    }

    public static int drawLoopRateForNormalGg(RandomGenerator rng, GodMode mode, GodFlag flag) {
        if (flag == GodFlag.SP_ROLE) {
            return 80;
        }
        int roll = Math.floorMod(rng.nextInt(1000), 1000);
        if (mode == GodMode.SUPER_HEAVEN) {
            return roll < 250 ? 80 : 50;
        }
        if (mode == GodMode.HEAVEN) {
            if (roll < 31) return 80;
            if (roll < 500) return 50;
            if (roll < 750) return 25;
            return 1;
        }
        if (roll < 15) return 80;
        if (roll < 80) return 50;
        if (roll < 250) return 25;
        return 1;
    }

    public static int drawLoopRateForGod(RandomGenerator rng) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        if (roll < 30) return 80;
        if (roll < 70) return 66;
        return 50;
    }

    /**
     * Draw planetary SGG set games (10, 20, 30, 50, 100G). Every 5th set is guaranteed >= 20G.
     */
    public static int drawSggSetGames(RandomGenerator rng, int sggSetCount) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        boolean min20 = (sggSetCount > 0 && sggSetCount % 5 == 0);
        if (!min20 && roll < 48) return 10;
        if (roll < 76) return 20;
        if (roll < 90) return 30;
        if (roll < 97) return 50;
        return 100;
    }

    public static GodStage stageForSggGames(int games) {
        if (games >= 100) return GodStage.SGG_JUPITER;
        if (games >= 50) return GodStage.SGG_PLUTO;
        if (games >= 30) return GodStage.SGG_SATURN;
        if (games >= 20) return GodStage.SGG_MARS;
        return GodStage.SGG_MOON;
    }
}
