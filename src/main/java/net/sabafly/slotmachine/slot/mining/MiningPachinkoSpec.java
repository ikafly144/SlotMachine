// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.mining;

import net.sabafly.slotmachine.slot.pachinko.PachinkoSpec;

import java.util.random.RandomGenerator;

/**
 * Spec constants and lottery tables for P MINING RUSH (Light-Middle LT 2-stage RUSH).
 *
 * <ul>
 *   <li>OVERWORLD_NORMAL (Stone, Y >= 0): 1/199, 55% entry to DEEPSLATE_RUSH (3R), 45% back to normal (3R)</li>
 *   <li>DEEPSLATE_RUSH (Deepslate, Y < 0): 30-spin ST at 1/27 (~68.4% continuation incl. 2% result revival).
 *       73% GOLD RUSH (6R + continue Deepslate RUSH), 27% DIAMOND RUSH (10R + promote to NETHER LT)</li>
 *   <li>NETHER_LT (Nether): 50-spin ST at 1/25 (~87.3% continuation incl. 2% result revival), ALL 10R (Ancient Debris) + continue LT</li>
 *   <li>1R = 15 balls x 10 counts (~137.2 net balls/R -> 3R ~412 / 6R ~823 / 10R ~1,372; Setting 3 RTP ~99.5%)</li>
 * </ul>
 */
public final class MiningPachinkoSpec {
    public static final int MAX_SETTING = PachinkoSpec.MAX_SETTING;
    public static final int DEFAULT_SETTING = PachinkoSpec.DEFAULT_SETTING;

    public static final long MAX_UPPER_TRAY = PachinkoSpec.MAX_UPPER_TRAY;
    public static final int MAX_RESERVES = PachinkoSpec.MAX_RESERVES;

    // Light-middle LT probabilities
    public static final int NORMAL_DENOMINATOR = 199;
    public static final int NORMAL_RUSH_ENTRY_PERCENT = 55;

    public static final int DEEPSLATE_ST_SPINS = 30;
    public static final int DEEPSLATE_HIT_DENOMINATOR = 27;     // 1 - (26/27)^30 = 67.77% (~68.4% incl. revival)
    public static final int DEEPSLATE_DIAMOND_PERCENT = 27;     // 27% Diamond Rush (10R + Nether LT), 73% Gold Rush (6R)

    public static final int NETHER_LT_ST_SPINS = 50;
    public static final int NETHER_LT_HIT_DENOMINATOR = 25;     // 1 - (24/25)^50 = 87.01% (~87.3% incl. revival)

    public static final int ST_LAST_TENSION_SPINS = 5;
    public static final int RESULT_TNT_REVIVAL_PERCENT = 2;

    // Yutime (遊タイム / ceiling rescue): 500 normal spins -> 100-spin Deepslate RUSH long ST (~97.7% hit rate)
    public static final int YUTIME_TRIGGER_SPINS = 500;
    public static final int YUTIME_ST_SPINS = 100;
    public static final int YUTIME_COUNTDOWN_START = 100;
    public static final int YUTIME_EMPHASIS_THRESHOLD = 30;

    // Payouts (consistent with existing pachinko)
    public static final int HESO_PAYOUT = PachinkoSpec.HESO_PAYOUT;
    public static final int DENCHU_PAYOUT = PachinkoSpec.DENCHU_PAYOUT;
    public static final int ATTACKER_PAYOUT = 15;
    public static final int ATTACKER_BALLS_PER_ROUND = 10;

    public static final int NORMAL_ROUNDS = 3;
    public static final int GOLD_RUSH_ROUNDS = 6;
    public static final int DIAMOND_RUSH_ROUNDS = 10;
    public static final int NETHER_LT_ROUNDS = 10;

    public enum Mode {
        OVERWORLD_NORMAL,
        DEEPSLATE_RUSH,
        NETHER_LT;

        public boolean isRush() {
            return this != OVERWORLD_NORMAL;
        }
    }

    public enum BonusType {
        NONE(0, Mode.OVERWORLD_NORMAL, "NONE"),
        NORMAL_3R(NORMAL_ROUNDS, Mode.OVERWORLD_NORMAL, "3R BONUS"),
        RUSH_ENTRY_3R(NORMAL_ROUNDS, Mode.DEEPSLATE_RUSH, "3R RUSH ENTRY"),
        GOLD_RUSH_6R(GOLD_RUSH_ROUNDS, Mode.DEEPSLATE_RUSH, "GOLD RUSH 6R"),
        DIAMOND_RUSH_10R(DIAMOND_RUSH_ROUNDS, Mode.NETHER_LT, "DIAMOND RUSH 10R"),
        NETHER_LT_10R(NETHER_LT_ROUNDS, Mode.NETHER_LT, "NETHER LT 10R");

        private final int rounds;
        private final Mode nextMode;
        private final String displayName;

        BonusType(int rounds, Mode nextMode, String displayName) {
            this.rounds = rounds;
            this.nextMode = nextMode;
            this.displayName = displayName;
        }

        public int rounds() {
            return rounds;
        }

        public Mode nextMode() {
            return nextMode;
        }

        public String displayName() {
            return displayName;
        }

        public boolean promotesToLt() {
            return this == DIAMOND_RUSH_10R;
        }
    }

    public enum PickaxeTier {
        WOODEN("wooden_pickaxe", false, 0x9C6B3B),
        STONE("stone_pickaxe", false, 0x94A3B8),
        IRON("iron_pickaxe", false, 0xE2E8F0),
        GOLDEN("golden_pickaxe", true, 0xFACC15),
        DIAMOND("diamond_pickaxe", true, 0x38BDF8),
        NETHERITE("netherite_pickaxe", true, 0xC084FC);

        private final String itemKey;
        private final boolean glint;
        private final int rgb;

        PickaxeTier(String itemKey, boolean glint, int rgb) {
            this.itemKey = itemKey;
            this.glint = glint;
            this.rgb = rgb;
        }

        public String itemKey() {
            return itemKey;
        }

        public boolean glint() {
            return glint;
        }

        public int rgb() {
            return rgb;
        }

        public PickaxeTier upgrade() {
            int idx = ordinal();
            PickaxeTier[] vals = values();
            return idx + 1 < vals.length ? vals[idx + 1] : this;
        }
    }

    public enum CaveBiome {
        NONE("STONE LAYER", 0x64748B),
        DRIPSTONE_CAVE("DRIPSTONE", 0xB45309),
        LUSH_CAVE("LUSH CAVE", 0x22C55E),
        AMETHYST_GEODE("AMETHYST", 0xA855F7);

        private final String label;
        private final int accentRgb;

        CaveBiome(String label, int accentRgb) {
            this.label = label;
            this.accentRgb = accentRgb;
        }

        public String label() {
            return label;
        }

        public int accentRgb() {
            return accentRgb;
        }
    }

    public enum StructureReach {
        NONE("NORMAL", 0x94A3B8),
        MINESHAFT("MINESHAFT", 0xD97706),
        RUINED_PORTAL("RUINED PORTAL", 0xA855F7),
        ANCIENT_CITY("ANCIENT CITY", 0x06B6D4);

        private final String label;
        private final int accentRgb;

        StructureReach(String label, int accentRgb) {
            this.label = label;
            this.accentRgb = accentRgb;
        }

        public String label() {
            return label;
        }

        public int accentRgb() {
            return accentRgb;
        }
    }

    public enum SuddenEvent {
        NONE,
        BLACKOUT,
        SUDDEN_DROP,
        WARDEN_DARKNESS,
        TORCH_BLACKOUT
    }

    public enum OreResult {
        STONE("cobblestone", 0x78716C),
        COAL("coal", 0x334155),
        IRON("raw_iron", 0xCBD5E1),
        LAPIS("lapis_lazuli", 0x3B82F6),
        REDSTONE("redstone", 0xEF4444),
        GOLD("gold_ingot", 0xFACC15),
        DIAMOND("diamond", 0x38BDF8),
        ANCIENT_DEBRIS("netherite_scrap", 0xF97316);

        private final String itemKey;
        private final int rgb;

        OreResult(String itemKey, int rgb) {
            this.itemKey = itemKey;
            this.rgb = rgb;
        }

        public String itemKey() {
            return itemKey;
        }

        public int rgb() {
            return rgb;
        }
    }

    public record SpinResult(boolean jackpot, boolean reach, BonusType bonusType) {
        public int rounds() {
            return bonusType.rounds();
        }

        public Mode nextMode() {
            return bonusType.nextMode();
        }
    }

    private MiningPachinkoSpec() {
    }

    public static int clampSetting(int settingId) {
        return PachinkoSpec.clampSetting(settingId);
    }

    public static PachinkoSpec.NailSetting nailSetting(int settingId) {
        return PachinkoSpec.nailSetting(settingId);
    }

    public static int stSpinsFor(Mode mode) {
        return switch (mode) {
            case DEEPSLATE_RUSH -> DEEPSLATE_ST_SPINS;
            case NETHER_LT -> NETHER_LT_ST_SPINS;
            case OVERWORLD_NORMAL -> 0;
        };
    }

    public static SpinResult drawSpin(RandomGenerator rng, Mode mode) {
        boolean jackpot = switch (mode) {
            case OVERWORLD_NORMAL -> rng.nextInt(NORMAL_DENOMINATOR) == 0;
            case DEEPSLATE_RUSH -> rng.nextInt(DEEPSLATE_HIT_DENOMINATOR) == 0;
            case NETHER_LT -> rng.nextInt(NETHER_LT_HIT_DENOMINATOR) == 0;
        };
        if (!jackpot) {
            int reachDenom = switch (mode) {
                case OVERWORLD_NORMAL -> 10;
                case DEEPSLATE_RUSH -> 7;
                case NETHER_LT -> 8;
            };
            boolean reach = rng.nextInt(reachDenom) == 0;
            return new SpinResult(false, reach, BonusType.NONE);
        }

        BonusType bonus = switch (mode) {
            case OVERWORLD_NORMAL -> rng.nextInt(100) < NORMAL_RUSH_ENTRY_PERCENT
                    ? BonusType.RUSH_ENTRY_3R
                    : BonusType.NORMAL_3R;
            case DEEPSLATE_RUSH -> rng.nextInt(100) < DEEPSLATE_DIAMOND_PERCENT
                    ? BonusType.DIAMOND_RUSH_10R
                    : BonusType.GOLD_RUSH_6R;
            case NETHER_LT -> BonusType.NETHER_LT_10R;
        };
        return new SpinResult(true, true, bonus);
    }
}
