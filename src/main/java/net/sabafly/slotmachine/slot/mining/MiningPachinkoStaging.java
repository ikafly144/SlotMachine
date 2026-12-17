// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.mining;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Presentation choreography generator for P MINING RUSH.
 * Generates Sakibare (入賞時先バレ), Pseudo-continuous (疑似連), Cave Biome zones,
 * Structure SP reaches, Pickaxe tiers, TNT Revival, Countdown, In-spin Reserve Strike,
 * 7-Digit Rewrite / Multi-Line Upgrade, PUSH Mash Aura Charge, and P-Flash Instant Win.
 */
public final class MiningPachinkoStaging {
    public static final int REEL_LEN = 9;

    private static final int[][] REEL_STRIPS = {
            {1, 2, 3, 4, 5, 6, 7, 8, 9},
            {1, 4, 7, 2, 5, 8, 3, 6, 9},
            {2, 1, 4, 3, 7, 6, 9, 8, 5}
    };

    public enum ReserveColor {
        WHITE(0xF1F5F9),
        BLUE(0x38BDF8),
        GREEN(0x4ADE80),
        RED(0xEF4444),
        GOLD(0xFACC15),
        RAINBOW(0xE879F9);

        private final int rgb;

        ReserveColor(int rgb) {
            this.rgb = rgb;
        }

        public int rgb() {
            return rgb;
        }

        public boolean isHot() {
            return this == RED || this == GOLD || this == RAINBOW;
        }

        public ReserveColor promote(int steps, ReserveColor maxColor) {
            ReserveColor[] vals = values();
            int target = Math.min(maxColor.ordinal(), Math.min(vals.length - 1, ordinal() + Math.max(0, steps)));
            return vals[Math.max(ordinal(), target)];
        }
    }

    public enum PayLine {
        CENTER,
        DIAG_DOWN,
        DIAG_UP
    }

    public record ReserveEntry(
            boolean jackpot,
            boolean reach,
            MiningPachinkoSpec.BonusType bonusType,
            ReserveColor color,
            boolean sakibare,
            int pseudoCount,
            MiningPachinkoSpec.PickaxeTier pickaxe,
            MiningPachinkoSpec.CaveBiome triggerBiome,
            MiningPachinkoSpec.StructureReach structure,
            MiningPachinkoSpec.OreResult ore,
            boolean hasPushChance,
            boolean tntRevival,
            int reachDigit,
            MiningPachinkoSpec.Mode drawnMode,
            boolean countedForRate,
            MiningPachinkoSpec.SuddenEvent suddenEvent,
            boolean countdown,
            boolean countdownZero,
            @Nullable ReserveColor inSpinPromoteTo,
            boolean digitRewriteToSeven,
            boolean multiLineUpgrade,
            boolean pushMashMode,
            boolean pFlash
    ) {
        public ReserveEntry(
                boolean jackpot,
                boolean reach,
                MiningPachinkoSpec.BonusType bonusType,
                ReserveColor color,
                boolean sakibare,
                int pseudoCount,
                MiningPachinkoSpec.PickaxeTier pickaxe,
                MiningPachinkoSpec.CaveBiome triggerBiome,
                MiningPachinkoSpec.StructureReach structure,
                MiningPachinkoSpec.OreResult ore,
                boolean hasPushChance,
                boolean tntRevival,
                int reachDigit,
                MiningPachinkoSpec.Mode drawnMode,
                boolean countedForRate,
                MiningPachinkoSpec.SuddenEvent suddenEvent
        ) {
            this(jackpot, reach, bonusType, color, sakibare, pseudoCount, pickaxe, triggerBiome,
                    structure, ore, hasPushChance, tntRevival, reachDigit, drawnMode, countedForRate,
                    suddenEvent, false, false, null, false, false, false, false);
        }

        public ReserveEntry(
                boolean jackpot,
                boolean reach,
                MiningPachinkoSpec.BonusType bonusType,
                ReserveColor color,
                boolean sakibare,
                int pseudoCount,
                MiningPachinkoSpec.PickaxeTier pickaxe,
                MiningPachinkoSpec.CaveBiome triggerBiome,
                MiningPachinkoSpec.StructureReach structure,
                MiningPachinkoSpec.OreResult ore,
                boolean hasPushChance,
                boolean tntRevival,
                int reachDigit,
                MiningPachinkoSpec.Mode drawnMode,
                boolean countedForRate
        ) {
            this(jackpot, reach, bonusType, color, sakibare, pseudoCount, pickaxe, triggerBiome,
                    structure, ore, hasPushChance, tntRevival, reachDigit, drawnMode, countedForRate,
                    MiningPachinkoSpec.SuddenEvent.NONE, false, false, null, false, false, false, false);
        }

        public ReserveEntry(
                boolean jackpot,
                boolean reach,
                MiningPachinkoSpec.BonusType bonusType,
                ReserveColor color,
                boolean sakibare,
                int pseudoCount,
                MiningPachinkoSpec.PickaxeTier pickaxe,
                MiningPachinkoSpec.CaveBiome triggerBiome,
                MiningPachinkoSpec.StructureReach structure,
                MiningPachinkoSpec.OreResult ore,
                boolean hasPushChance,
                boolean tntRevival,
                int reachDigit,
                MiningPachinkoSpec.Mode drawnMode
        ) {
            this(jackpot, reach, bonusType, color, sakibare, pseudoCount, pickaxe, triggerBiome,
                    structure, ore, hasPushChance, tntRevival, reachDigit, drawnMode, false,
                    MiningPachinkoSpec.SuddenEvent.NONE, false, false, null, false, false, false, false);
        }

        public ReserveEntry withCountedForRate(boolean counted) {
            return new ReserveEntry(
                    jackpot, reach, bonusType, color, sakibare, pseudoCount, pickaxe, triggerBiome,
                    structure, ore, hasPushChance, tntRevival, reachDigit, drawnMode, counted,
                    suddenEvent != null ? suddenEvent : MiningPachinkoSpec.SuddenEvent.NONE,
                    countdown, countdownZero, inSpinPromoteTo, digitRewriteToSeven, multiLineUpgrade,
                    pushMashMode, pFlash
            );
        }

        public ReserveEntry withColor(ReserveColor newColor) {
            ReserveColor effectivePromote = (inSpinPromoteTo != null && newColor != null
                    && inSpinPromoteTo.ordinal() > newColor.ordinal())
                    ? inSpinPromoteTo
                    : null;
            return new ReserveEntry(
                    jackpot, reach, bonusType, newColor, sakibare, pseudoCount, pickaxe, triggerBiome,
                    structure, ore, hasPushChance, tntRevival, reachDigit, drawnMode, countedForRate,
                    suddenEvent != null ? suddenEvent : MiningPachinkoSpec.SuddenEvent.NONE,
                    countdown, countdownZero, effectivePromote, digitRewriteToSeven, multiLineUpgrade,
                    pushMashMode, pFlash
            );
        }

        /**
         * Counts the number of distinct hot excitement cues stacked on this spin.
         */
        public int hotCueCount() {
            int count = 0;
            if (sakibare) count++;
            if (color != null && color.isHot()) {
                // Sakibare defaults to RED reserve, so only GOLD/RAINBOW adds a second distinct cue on top of Sakibare
                if (!sakibare || color == ReserveColor.GOLD || color == ReserveColor.RAINBOW) {
                    count++;
                }
            }
            if (pseudoCount >= 3) count++;
            if (countdown && countdownZero) count++;
            if (digitRewriteToSeven) count++;
            if (multiLineUpgrade) count++;
            if (inSpinPromoteTo != null && inSpinPromoteTo.isHot()) count++;
            if (pFlash) count++;
            return count;
        }
    }

    private MiningPachinkoStaging() {
    }

    public static int wrapIndex(int idx) {
        int m = idx % REEL_LEN;
        return m < 0 ? m + REEL_LEN : m;
    }

    public static int digitAt(int col, int index) {
        return REEL_STRIPS[col][wrapIndex(index)];
    }

    public static int findIndexOfDigit(int col, int digit) {
        int[] strip = REEL_STRIPS[col];
        for (int i = 0; i < strip.length; i++) {
            if (strip[i] == digit) {
                return i;
            }
        }
        return 0;
    }

    public static List<PayLine> evaluateReachLines(int leftCenterIdx, int rightCenterIdx) {
        List<PayLine> lines = new ArrayList<>(3);
        if (digitAt(0, leftCenterIdx) == digitAt(2, rightCenterIdx)) {
            lines.add(PayLine.CENTER);
        }
        if (digitAt(0, leftCenterIdx - 1) == digitAt(2, rightCenterIdx + 1)) {
            lines.add(PayLine.DIAG_DOWN);
        }
        if (digitAt(0, leftCenterIdx + 1) == digitAt(2, rightCenterIdx - 1)) {
            lines.add(PayLine.DIAG_UP);
        }
        return lines;
    }

    public static List<PayLine> evaluateWinningLines(int leftCenterIdx, int midCenterIdx, int rightCenterIdx) {
        List<PayLine> wins = new ArrayList<>(3);
        int mid = digitAt(1, midCenterIdx);
        if (digitAt(0, leftCenterIdx) == mid && mid == digitAt(2, rightCenterIdx)) {
            wins.add(PayLine.CENTER);
        }
        if (digitAt(0, leftCenterIdx - 1) == mid && mid == digitAt(2, rightCenterIdx + 1)) {
            wins.add(PayLine.DIAG_DOWN);
        }
        if (digitAt(0, leftCenterIdx + 1) == mid && mid == digitAt(2, rightCenterIdx - 1)) {
            wins.add(PayLine.DIAG_UP);
        }
        return wins;
    }

    public static int[] pickReachTargetIndices(RandomGenerator rng, int reachDigit, boolean win) {
        int roll = rng.nextInt(100);
        int i0;
        int i2;
        if (roll < 55) {
            // CENTER payline
            i0 = findIndexOfDigit(0, reachDigit);
            i2 = findIndexOfDigit(2, reachDigit);
        } else if (roll < 78) {
            // DIAG_DOWN payline (left top -> mid center -> right bottom)
            i0 = wrapIndex(findIndexOfDigit(0, reachDigit) + 1);
            i2 = wrapIndex(findIndexOfDigit(2, reachDigit) - 1);
        } else {
            // DIAG_UP payline (left bottom -> mid center -> right top)
            i0 = wrapIndex(findIndexOfDigit(0, reachDigit) - 1);
            i2 = wrapIndex(findIndexOfDigit(2, reachDigit) + 1);
        }
        return finishReachIndices(i0, i2, reachDigit, win);
    }

    /**
     * Returns whether {@code REEL_STRIPS} has at least one (left, right) pair with 2+ paylines containing {@code digit}.
     */
    public static boolean hasMultiLineCandidate(int digit) {
        for (int i0 = 0; i0 < REEL_LEN; i0++) {
            for (int i2 = 0; i2 < REEL_LEN; i2++) {
                List<PayLine> lines = evaluateReachLines(i0, i2);
                if (lines.size() >= 2 && containsReachDigitOnLines(i0, lines, digit)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Picks left/right indices that guarantee at least 2 active paylines containing {@code reachDigit}
     * (used by the Multi-Line Upgrade excitement feature).
     */
    public static int[] pickMultiLineReachIndices(RandomGenerator rng, int reachDigit, boolean win) {
        List<int[]> candidates = new ArrayList<>();
        for (int i0 = 0; i0 < REEL_LEN; i0++) {
            for (int i2 = 0; i2 < REEL_LEN; i2++) {
                List<PayLine> lines = evaluateReachLines(i0, i2);
                if (lines.size() >= 2 && containsReachDigitOnLines(i0, lines, reachDigit)) {
                    candidates.add(new int[]{i0, i2});
                }
            }
        }
        if (!candidates.isEmpty()) {
            int[] pair = candidates.get(rng.nextInt(candidates.size()));
            return finishReachIndices(pair[0], pair[1], reachDigit, win);
        }
        return pickReachTargetIndices(rng, reachDigit, win);
    }

    private static boolean containsReachDigitOnLines(int i0, List<PayLine> lines, int digit) {
        for (PayLine line : lines) {
            int d = switch (line) {
                case CENTER -> digitAt(0, i0);
                case DIAG_DOWN -> digitAt(0, i0 - 1);
                case DIAG_UP -> digitAt(0, i0 + 1);
            };
            if (d == digit) {
                return true;
            }
        }
        return false;
    }

    private static int[] finishReachIndices(int i0, int i2, int reachDigit, boolean win) {
        int winMid = findIndexOfDigit(1, reachDigit);
        if (win) {
            return new int[]{i0, winMid, i2};
        }
        for (int delta = 1; delta < REEL_LEN; delta++) {
            int candidate = wrapIndex(winMid + delta);
            if (evaluateWinningLines(i0, candidate, i2).isEmpty()) {
                return new int[]{i0, candidate, i2};
            }
        }
        return new int[]{i0, wrapIndex(winMid + 1), i2};
    }

    public static int[] pickRandomNonWinIndices(RandomGenerator rng) {
        for (int attempt = 0; attempt < 40; attempt++) {
            int i0 = rng.nextInt(REEL_LEN);
            int i1 = rng.nextInt(REEL_LEN);
            int i2 = rng.nextInt(REEL_LEN);
            if (evaluateReachLines(i0, i2).isEmpty() && evaluateWinningLines(i0, i1, i2).isEmpty()) {
                return new int[]{i0, i1, i2};
            }
        }
        // Deterministic fallback guaranteed to have zero reach/winning lines
        for (int i0 = 0; i0 < REEL_LEN; i0++) {
            for (int i2 = 0; i2 < REEL_LEN; i2++) {
                if (evaluateReachLines(i0, i2).isEmpty()) {
                    return new int[]{i0, 0, i2};
                }
            }
        }
        return new int[]{0, 4, 2};
    }

    public static ReserveEntry buildReserveEntry(
            RandomGenerator rng,
            MiningPachinkoSpec.SpinResult result,
            MiningPachinkoSpec.Mode mode
    ) {
        boolean jackpot = result.jackpot();
        boolean reach = result.reach();
        MiningPachinkoSpec.BonusType bonus = result.bonusType();

        // 1. Entry Sakibare (入賞時先バレ): 55% on jackpot, 0.22% on normal miss -> ~55.8% single reliability at 1/199
        boolean sakibare = jackpot
                ? rng.nextInt(100) < 55
                : (mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL ? rng.nextInt(10000) < 22 : rng.nextInt(200) < 3);

        // 2. Reserve color (rebalanced: Red ~45%, Gold ~75%, Rainbow 100%)
        ReserveColor color = pickReserveColor(rng, jackpot, reach, sakibare, bonus);

        // 3. In-spin Pickaxe Reserve Hammer Promotion (変動中「ピッケル保留叩き昇格」)
        ReserveColor inSpinPromoteTo = null;
        if (!sakibare && color.ordinal() < ReserveColor.GOLD.ordinal()) {
            if (jackpot && rng.nextInt(100) < 42) {
                ReserveColor cap = (bonus == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                        || bonus == MiningPachinkoSpec.BonusType.NETHER_LT_10R)
                        ? ReserveColor.RAINBOW
                        : ReserveColor.GOLD;
                int steps = rng.nextInt(100) < 60 ? 2 : 1;
                ReserveColor target = color.promote(steps, cap);
                if (target.ordinal() < ReserveColor.RED.ordinal()) {
                    target = ReserveColor.RED;
                }
                if (target != color) {
                    inSpinPromoteTo = target;
                }
            } else if (!jackpot && rng.nextInt(1000) < 12) {
                ReserveColor cap = (reach && rng.nextInt(100) < 10) ? ReserveColor.RED : ReserveColor.GREEN;
                ReserveColor target = color.promote(1, cap);
                if (target != color) {
                    inSpinPromoteTo = target;
                }
            }
        }

        // 4. Pseudo-continuous count (疑似連 0..3): ~51% reliability at pseudo-3 in normal mode
        int pseudoCount = 0;
        if (mode != MiningPachinkoSpec.Mode.NETHER_LT) {
            if (jackpot) {
                int r = rng.nextInt(100);
                pseudoCount = r < 58 ? 3 : (r < 85 ? 2 : 1);
            } else if (sakibare) {
                pseudoCount = rng.nextInt(100) < 20 ? 3 : 2;
            } else if (reach) {
                int r = rng.nextInt(1000);
                pseudoCount = r < 20 ? 3 : (r < 220 ? 2 : (r < 550 ? 1 : 0));
            } else if (rng.nextInt(100) < 5) {
                pseudoCount = 1; // occasional fake 1-step pseudo
            }
        }

        // 5. Pickaxe tier
        MiningPachinkoSpec.PickaxeTier pickaxe = pickPickaxe(rng, jackpot, reach, sakibare, mode, bonus);

        // 6. Cave biome zone trigger (only in OVERWORLD_NORMAL)
        MiningPachinkoSpec.CaveBiome triggerBiome = MiningPachinkoSpec.CaveBiome.NONE;
        if (mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
            if (jackpot && rng.nextInt(100) < 45) {
                int r = rng.nextInt(100);
                triggerBiome = r < 50
                        ? MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE
                        : (r < 85 ? MiningPachinkoSpec.CaveBiome.LUSH_CAVE : MiningPachinkoSpec.CaveBiome.DRIPSTONE_CAVE);
            } else if (sakibare) {
                triggerBiome = rng.nextBoolean()
                        ? MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE
                        : MiningPachinkoSpec.CaveBiome.LUSH_CAVE;
            } else if (rng.nextInt(100) < 12) {
                int r = rng.nextInt(100);
                triggerBiome = r < 60
                        ? MiningPachinkoSpec.CaveBiome.DRIPSTONE_CAVE
                        : (r < 90 ? MiningPachinkoSpec.CaveBiome.LUSH_CAVE : MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE);
            }
        }

        // 7. Structure SP reach
        MiningPachinkoSpec.StructureReach structure = MiningPachinkoSpec.StructureReach.NONE;
        if (reach || sakibare) {
            structure = pickStructure(rng, jackpot, sakibare, pseudoCount, mode, bonus);
        }

        // 8. Ore revealed from the mined block
        MiningPachinkoSpec.OreResult ore = pickOre(rng, jackpot, mode, bonus);

        // 9. Push chance, PUSH mash aura mode & TNT revival
        boolean hasPushChance = (reach || sakibare) && (jackpot || rng.nextInt(100) < 55);
        boolean pushMashMode = hasPushChance && (jackpot ? rng.nextInt(100) < 70 : rng.nextInt(100) < 45);
        boolean tntRevival = jackpot && rng.nextInt(100) < (mode == MiningPachinkoSpec.Mode.NETHER_LT ? 10 : 12);

        // 10. Sudden blackout / surprise event (~18% of jackpots; Warden Darkness & Torch Blackout also have rare misses)
        MiningPachinkoSpec.SuddenEvent suddenEvent = MiningPachinkoSpec.SuddenEvent.NONE;
        if (jackpot && !tntRevival) {
            int sr = rng.nextInt(100);
            if (sr < 3) {
                suddenEvent = MiningPachinkoSpec.SuddenEvent.BLACKOUT;
                pseudoCount = 0;
            } else if (sr < 7) {
                suddenEvent = MiningPachinkoSpec.SuddenEvent.SUDDEN_DROP;
                pseudoCount = 0;
            } else if (sr < 13) {
                suddenEvent = MiningPachinkoSpec.SuddenEvent.WARDEN_DARKNESS;
                pseudoCount = 0;
            } else if (sr < 18) {
                suddenEvent = MiningPachinkoSpec.SuddenEvent.TORCH_BLACKOUT;
                pseudoCount = 0;
            }
        } else if (!jackpot) {
            int mr = rng.nextInt(1000);
            if (mr < 6) {
                suddenEvent = MiningPachinkoSpec.SuddenEvent.WARDEN_DARKNESS;
                pseudoCount = 0;
            } else if (mr < 15) {
                suddenEvent = MiningPachinkoSpec.SuddenEvent.TORCH_BLACKOUT;
                pseudoCount = 0;
            }
        }

        // 11. Countdown Premonition (カウントダウン予告): reaching 0 is ~70% single reliability in normal mode
        boolean countdown = false;
        boolean countdownZero = false;
        if (suddenEvent == MiningPachinkoSpec.SuddenEvent.NONE) {
            if (jackpot) {
                int cr = rng.nextInt(100);
                if (cr < 38) {
                    countdown = true;
                    countdownZero = true;
                } else if (cr < 42) {
                    countdown = true;
                    countdownZero = false;
                }
            } else if (mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
                int cr = rng.nextInt(10000);
                if (cr < 8) {
                    countdown = true;
                    countdownZero = true;
                } else if (cr < 128) {
                    countdown = true;
                    countdownZero = false;
                }
            } else {
                int cr = rng.nextInt(1000);
                if (cr < 15) {
                    countdown = true;
                    countdownZero = true;
                } else if (cr < 55) {
                    countdown = true;
                    countdownZero = false;
                }
            }
        }

        // 12. Reach digit (7 for Diamond/Nether LT/Blackout, odd for Rush, even for normal 3R)
        int reachDigit = suddenEvent == MiningPachinkoSpec.SuddenEvent.BLACKOUT
                ? 7
                : pickReachDigit(rng, jackpot, bonus);

        // 13. 7-Digit Rewrite & Multi-Line Upgrade (~75–80% single reliability in normal mode)
        boolean effectiveReach = reach || sakibare || countdownZero;
        boolean digitRewriteToSeven = false;
        boolean multiLineUpgrade = false;
        if (effectiveReach && suddenEvent == MiningPachinkoSpec.SuddenEvent.NONE) {
            if (jackpot) {
                if (bonus != MiningPachinkoSpec.BonusType.NORMAL_3R && rng.nextInt(100) < 32) {
                    digitRewriteToSeven = true;
                    reachDigit = 7;
                }
                if (rng.nextInt(100) < 35) {
                    multiLineUpgrade = true;
                }
            } else if (mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
                if (rng.nextInt(2000) < 3) {
                    digitRewriteToSeven = true;
                }
                if (rng.nextInt(1000) < 6) {
                    multiLineUpgrade = true;
                }
            } else {
                if (rng.nextInt(1000) < 15) {
                    digitRewriteToSeven = true;
                }
                if (rng.nextInt(1000) < 20) {
                    multiLineUpgrade = true;
                }
            }
        }

        // Ensure multiLineUpgrade always uses a digit that actually supports 2+ paylines in REEL_STRIPS
        if (multiLineUpgrade && !digitRewriteToSeven && !hasMultiLineCandidate(reachDigit)) {
            int[] oddSupported = {1, 3, 7, 9};
            int[] evenSupported = {2, 4, 6, 8};
            int[] pool = (reachDigit % 2 == 1) ? oddSupported : evenSupported;
            reachDigit = pool[rng.nextInt(pool.length)];
        }

        // 14. Instant Win Announcement (一発告知: レインボーPフラッシュ＋キュイン音) — 100% jackpot guarantee!
        boolean pFlash = jackpot && !tntRevival
                && suddenEvent == MiningPachinkoSpec.SuddenEvent.NONE
                && rng.nextInt(100) < 22;

        return new ReserveEntry(
                jackpot,
                effectiveReach,
                bonus,
                color,
                sakibare,
                pseudoCount,
                pickaxe,
                triggerBiome,
                structure,
                ore,
                hasPushChance,
                tntRevival,
                reachDigit,
                mode,
                false,
                suddenEvent,
                countdown,
                countdownZero,
                inSpinPromoteTo,
                digitRewriteToSeven,
                multiLineUpgrade,
                pushMashMode,
                pFlash
        );
    }

    private static ReserveColor pickReserveColor(
            RandomGenerator rng,
            boolean jackpot,
            boolean reach,
            boolean sakibare,
            MiningPachinkoSpec.BonusType bonus
    ) {
        if (jackpot) {
            if ((bonus == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R || bonus == MiningPachinkoSpec.BonusType.NETHER_LT_10R)
                    && rng.nextInt(100) < 30) {
                return ReserveColor.RAINBOW;
            }
            if (bonus == MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R && rng.nextInt(100) < 8) {
                return ReserveColor.RAINBOW;
            }
            if (sakibare) {
                return rng.nextInt(100) < 35 ? ReserveColor.GOLD : ReserveColor.RED;
            }
            int r = rng.nextInt(100);
            if (r < 26) return ReserveColor.GOLD;
            if (r < 66) return ReserveColor.RED;
            if (r < 86) return ReserveColor.GREEN;
            return ReserveColor.BLUE;
        }
        if (sakibare) {
            return rng.nextInt(100) < 8 ? ReserveColor.GOLD : ReserveColor.RED;
        }
        if (reach) {
            int r = rng.nextInt(1000);
            if (r < 3) return ReserveColor.GOLD;
            if (r < 15) return ReserveColor.RED;
            if (r < 320) return ReserveColor.GREEN;
            if (r < 720) return ReserveColor.BLUE;
            return ReserveColor.WHITE;
        }
        return rng.nextInt(100) < 12 ? ReserveColor.BLUE : ReserveColor.WHITE;
    }

    private static MiningPachinkoSpec.PickaxeTier pickPickaxe(
            RandomGenerator rng,
            boolean jackpot,
            boolean reach,
            boolean sakibare,
            MiningPachinkoSpec.Mode mode,
            MiningPachinkoSpec.BonusType bonus
    ) {
        if (mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            return jackpot ? MiningPachinkoSpec.PickaxeTier.NETHERITE : MiningPachinkoSpec.PickaxeTier.DIAMOND;
        }
        if (jackpot) {
            if (bonus == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R) {
                return rng.nextInt(100) < 60 ? MiningPachinkoSpec.PickaxeTier.NETHERITE : MiningPachinkoSpec.PickaxeTier.DIAMOND;
            }
            int r = rng.nextInt(100);
            if (r < 25) return MiningPachinkoSpec.PickaxeTier.NETHERITE;
            if (r < 70) return MiningPachinkoSpec.PickaxeTier.DIAMOND;
            return MiningPachinkoSpec.PickaxeTier.GOLDEN;
        }
        if (sakibare) {
            return MiningPachinkoSpec.PickaxeTier.DIAMOND;
        }
        if (reach) {
            int r = rng.nextInt(100);
            if (r < 20) return MiningPachinkoSpec.PickaxeTier.DIAMOND;
            if (r < 55) return MiningPachinkoSpec.PickaxeTier.GOLDEN;
            return MiningPachinkoSpec.PickaxeTier.IRON;
        }
        if (mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
            return rng.nextBoolean() ? MiningPachinkoSpec.PickaxeTier.IRON : MiningPachinkoSpec.PickaxeTier.GOLDEN;
        }
        int r = rng.nextInt(100);
        if (r < 25) return MiningPachinkoSpec.PickaxeTier.WOODEN;
        if (r < 75) return MiningPachinkoSpec.PickaxeTier.STONE;
        return MiningPachinkoSpec.PickaxeTier.IRON;
    }

    private static MiningPachinkoSpec.StructureReach pickStructure(
            RandomGenerator rng,
            boolean jackpot,
            boolean sakibare,
            int pseudoCount,
            MiningPachinkoSpec.Mode mode,
            MiningPachinkoSpec.BonusType bonus
    ) {
        if (mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            return MiningPachinkoSpec.StructureReach.RUINED_PORTAL;
        }
        if (jackpot) {
            if (bonus == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R) {
                return rng.nextInt(100) < 65
                        ? MiningPachinkoSpec.StructureReach.ANCIENT_CITY
                        : MiningPachinkoSpec.StructureReach.RUINED_PORTAL;
            }
            int r = rng.nextInt(100);
            if (r < 45) return MiningPachinkoSpec.StructureReach.ANCIENT_CITY;
            if (r < 80) return MiningPachinkoSpec.StructureReach.RUINED_PORTAL;
            return MiningPachinkoSpec.StructureReach.MINESHAFT;
        }
        if (sakibare || pseudoCount >= 3) {
            int r = rng.nextInt(100);
            if (r < 35) return MiningPachinkoSpec.StructureReach.ANCIENT_CITY;
            if (r < 75) return MiningPachinkoSpec.StructureReach.RUINED_PORTAL;
            return MiningPachinkoSpec.StructureReach.MINESHAFT;
        }
        int r = rng.nextInt(100);
        if (r < 65) return MiningPachinkoSpec.StructureReach.MINESHAFT;
        if (r < 92) return MiningPachinkoSpec.StructureReach.RUINED_PORTAL;
        return MiningPachinkoSpec.StructureReach.ANCIENT_CITY;
    }

    private static MiningPachinkoSpec.OreResult pickOre(
            RandomGenerator rng,
            boolean jackpot,
            MiningPachinkoSpec.Mode mode,
            MiningPachinkoSpec.BonusType bonus
    ) {
        if (jackpot) {
            return switch (bonus) {
                case NETHER_LT_10R -> MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS;
                case DIAMOND_RUSH_10R -> MiningPachinkoSpec.OreResult.DIAMOND;
                case GOLD_RUSH_6R -> MiningPachinkoSpec.OreResult.GOLD;
                case RUSH_ENTRY_3R -> MiningPachinkoSpec.OreResult.DIAMOND;
                default -> MiningPachinkoSpec.OreResult.GOLD;
            };
        }
        if (mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            return rng.nextBoolean() ? MiningPachinkoSpec.OreResult.GOLD : MiningPachinkoSpec.OreResult.STONE;
        }
        int r = rng.nextInt(100);
        if (r < 38) return MiningPachinkoSpec.OreResult.STONE;
        if (r < 62) return MiningPachinkoSpec.OreResult.COAL;
        if (r < 80) return MiningPachinkoSpec.OreResult.IRON;
        if (r < 92) return MiningPachinkoSpec.OreResult.LAPIS;
        return MiningPachinkoSpec.OreResult.REDSTONE;
    }

    private static int pickReachDigit(RandomGenerator rng, boolean jackpot, MiningPachinkoSpec.BonusType bonus) {
        if (!jackpot) {
            return 1 + rng.nextInt(9);
        }
        return switch (bonus) {
            case DIAMOND_RUSH_10R, NETHER_LT_10R -> 7;
            case GOLD_RUSH_6R -> new int[]{3, 5, 7, 9}[rng.nextInt(4)];
            case RUSH_ENTRY_3R -> new int[]{1, 3, 5, 7, 9}[rng.nextInt(5)];
            default -> new int[]{2, 4, 6, 8}[rng.nextInt(4)];
        };
    }

    public static int defaultBiomeSpins(MiningPachinkoSpec.CaveBiome biome) {
        return switch (biome) {
            case DRIPSTONE_CAVE -> 4;
            case LUSH_CAVE -> 5;
            case AMETHYST_GEODE -> 6;
            case NONE -> 0;
        };
    }
}
