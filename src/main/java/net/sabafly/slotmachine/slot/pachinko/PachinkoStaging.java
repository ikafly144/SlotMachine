// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Wither Subjugation staging model:
 * - 3-line payline evaluation (Center horizontal + 2 diagonals, supporting double-reach)
 * - Strict 5-line (all 3 horizontals + 2 diagonals) non-reach / non-win validation for misses
 * - Reach digit reliability tiers (7 > 3 > odd > even)
 * - Vanilla-faithful 10-tier weapons, cut-in colors, blackout (プチュン) freeze, Totem revivals,
 *   4R -> 10R promotion staging, and rule-break 10R.
 */
public final class PachinkoStaging {

    public static final int[] STRIP_STD = {1, 2, 3, 4, 5, 6, 7, 8, 9};
    public static final int[] STRIP_RIGHT = {1, 3, 2, 4, 6, 5, 8, 7, 9};

    public enum PayLine {
        CENTER("中段"),
        DIAG_DOWN("右下がり"),
        DIAG_UP("右上がり");

        private final String label;

        PayLine(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum ReserveColor {
        WHITE,   // Soul Sand
        BLUE,    // Netherrack
        GREEN,   // Blaze
        RED,     // Magma (Hot)
        RAINBOW; // Nether Star (Guaranteed)

        public boolean isHot() {
            return this == RED || this == RAINBOW;
        }
    }

    public enum CutInColor {
        BLUE,
        RED,
        GOLD,
        RAINBOW
    }

    public enum WeaponTier {
        WOOD_HOE("木のクワ", "wooden_hoe", false, 1, false),
        STONE_PICKAXE("石のピッケル", "stone_pickaxe", false, 1, false),
        BOW("通常の弓", "bow", false, 2, true),
        IRON_SWORD("鉄の剣", "iron_sword", false, 2, false),
        CROSSBOW("クロスボウ", "crossbow", false, 3, true),
        DIAMOND_SWORD("ダイヤの剣", "diamond_sword", false, 3, false),
        ENCHANTED_BOW("エンチャント弓(パワーV)", "bow", true, 4, true),
        NETHERITE_SWORD("ネザライトの剣", "netherite_sword", false, 4, false),
        FIREWORK_CROSSBOW("花火装填クロスボウ", "crossbow", true, 5, true),
        ENCHANTED_NETHERITE_SWORD("エンチャントネザライト剣", "netherite_sword", true, 5, false);

        private final String displayName;
        private final String itemKey;
        private final boolean glint;
        private final int tierRank;
        private final boolean ranged;

        WeaponTier(String displayName, String itemKey, boolean glint, int tierRank, boolean ranged) {
            this.displayName = displayName;
            this.itemKey = itemKey;
            this.glint = glint;
            this.tierRank = tierRank;
            this.ranged = ranged;
        }

        public String displayName() {
            return displayName;
        }

        public String itemKey() {
            return itemKey;
        }

        public boolean glint() {
            return glint;
        }

        public int tierRank() {
            return tierRank;
        }

        public boolean isRanged() {
            return ranged;
        }

        public boolean isLowTier() {
            return tierRank <= 1;
        }

        public boolean isGuaranteed() {
            return tierRank >= 5;
        }
    }

    public enum WitherAttack {
        BLACK_SKULL("黒ウィザースカル連射", 4, false),
        CHARGE("ウィザー突進攻撃!", 6, false),
        BLUE_SKULL("青ウィザースカル強攻撃!!", 10, true),
        WITHER_ARMOR("ウィザーアーマー展開!!", 8, true);

        private final String displayName;
        private final int damageHp;
        private final boolean appliesWitherEffect;

        WitherAttack(String displayName, int damageHp, boolean appliesWitherEffect) {
            this.displayName = displayName;
            this.damageHp = damageHp;
            this.appliesWitherEffect = appliesWitherEffect;
        }

        public String displayName() {
            return displayName;
        }

        public int damageHp() {
            return damageHp;
        }

        public boolean appliesWitherEffect() {
            return appliesWitherEffect;
        }

        public boolean isHighDanger() {
            return this == BLUE_SKULL || this == WITHER_ARMOR;
        }
    }

    public enum AllyType {
        NONE("ソロ討伐", null, 0.25f),
        AXOLOTL("ウーパールーパー参戦!", "axolotl", 0.35f),
        BEES("ミツバチ群参戦!", "bee", 0.35f),
        WOLF("オオカミ参戦!", "wolf", 0.32f),
        IRON_GOLEM("アイアンゴーレム参戦!!", "iron_golem", 0.16f),
        PLAYER("味方プレイヤー参戦!!", "mannequin", 0.22f);

        private final String displayName;
        private final @Nullable String entityKey;
        private final float displayScale;

        AllyType(String displayName, @Nullable String entityKey, float displayScale) {
            this.displayName = displayName;
            this.entityKey = entityKey;
            this.displayScale = displayScale;
        }

        public String displayName() {
            return displayName;
        }

        public @Nullable String entityKey() {
            return entityKey;
        }

        public float displayScale() {
            return displayScale;
        }

        public boolean isGuaranteed() {
            return this == PLAYER;
        }
    }

    public record ReserveEntry(
            boolean jackpot,
            boolean reach,
            int rounds,
            boolean enterSt,
            ReserveColor color,
            int skullCount,
            WeaponTier weapon,
            WitherAttack witherAttack,
            AllyType ally,
            boolean hasPushChance,
            boolean revival,
            boolean ruleBreak,
            int reachDigit,
            PayLine payLine,
            CutInColor cutIn,
            boolean blackout,
            boolean promoteTo10R,
            boolean stDrawn,
            boolean countedForRate
    ) {
        public ReserveEntry(
                boolean jackpot,
                boolean reach,
                int rounds,
                boolean enterSt,
                ReserveColor color,
                int skullCount,
                WeaponTier weapon,
                WitherAttack witherAttack,
                AllyType ally,
                boolean hasPushChance,
                boolean revival,
                boolean ruleBreak,
                int reachDigit,
                PayLine payLine,
                CutInColor cutIn,
                boolean blackout,
                boolean promoteTo10R,
                boolean stDrawn
        ) {
            this(jackpot, reach, rounds, enterSt, color, skullCount, weapon, witherAttack, ally,
                    hasPushChance, revival, ruleBreak, reachDigit, payLine, cutIn, blackout, promoteTo10R, stDrawn, false);
        }

        public ReserveEntry(
                boolean jackpot,
                boolean reach,
                int rounds,
                boolean enterSt,
                ReserveColor color,
                int skullCount,
                WeaponTier weapon,
                WitherAttack witherAttack,
                AllyType ally,
                boolean hasPushChance,
                boolean revival,
                boolean ruleBreak,
                int reachDigit,
                PayLine payLine,
                CutInColor cutIn,
                boolean blackout,
                boolean promoteTo10R
        ) {
            this(jackpot, reach, rounds, enterSt, color, skullCount, weapon, witherAttack, ally,
                    hasPushChance, revival, ruleBreak, reachDigit, payLine, cutIn, blackout, promoteTo10R, false, false);
        }

        public ReserveEntry withCountedForRate(boolean counted) {
            return new ReserveEntry(
                    jackpot, reach, rounds, enterSt, color, skullCount, weapon, witherAttack, ally,
                    hasPushChance, revival, ruleBreak, reachDigit, payLine, cutIn, blackout, promoteTo10R, stDrawn, counted
            );
        }
    }

    private PachinkoStaging() {
    }

    public static int wrapIndex(int idx) {
        int m = idx % 9;
        return m < 0 ? m + 9 : m;
    }

    public static int digitAt(int col, int stripIndex) {
        int[] strip = (col == 2) ? STRIP_RIGHT : STRIP_STD;
        return strip[wrapIndex(stripIndex)];
    }

    public static int indexOfDigit(int col, int digit) {
        int[] strip = (col == 2) ? STRIP_RIGHT : STRIP_STD;
        for (int i = 0; i < strip.length; i++) {
            if (strip[i] == digit) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Evaluates active paylines (CENTER, DIAG_DOWN, DIAG_UP) with matching col0 and col2 digits.
     */
    public static List<PayLine> evaluateReachLines(int col0Idx, int col2Idx) {
        List<PayLine> lines = new ArrayList<>(3);
        if (digitAt(0, col0Idx) == digitAt(2, col2Idx)) {
            lines.add(PayLine.CENTER);
        }
        if (digitAt(0, col0Idx - 1) == digitAt(2, col2Idx + 1)) {
            lines.add(PayLine.DIAG_DOWN);
        }
        if (digitAt(0, col0Idx + 1) == digitAt(2, col2Idx - 1)) {
            lines.add(PayLine.DIAG_UP);
        }
        return lines;
    }

    /**
     * Evaluates active paylines (CENTER, DIAG_DOWN, DIAG_UP) with all 3 columns matching.
     */
    public static List<PayLine> evaluateWinningLines(int col0Idx, int col1Idx, int col2Idx) {
        List<PayLine> lines = new ArrayList<>(3);
        int mid1 = digitAt(1, col1Idx);
        if (digitAt(0, col0Idx) == mid1 && mid1 == digitAt(2, col2Idx)) {
            lines.add(PayLine.CENTER);
        }
        if (digitAt(0, col0Idx - 1) == mid1 && mid1 == digitAt(2, col2Idx + 1)) {
            lines.add(PayLine.DIAG_DOWN);
        }
        if (digitAt(0, col0Idx + 1) == mid1 && mid1 == digitAt(2, col2Idx - 1)) {
            lines.add(PayLine.DIAG_UP);
        }
        return lines;
    }

    /**
     * Returns true if col0 and col2 match on ANY of the 5 visual lines (top/mid/bot horizontal + 2 diagonals).
     */
    public static boolean hasAnyFiveLineReach(int col0Idx, int col2Idx) {
        if (digitAt(0, col0Idx - 1) == digitAt(2, col2Idx - 1)) return true; // Top horizontal
        if (digitAt(0, col0Idx) == digitAt(2, col2Idx)) return true;         // Mid horizontal
        if (digitAt(0, col0Idx + 1) == digitAt(2, col2Idx + 1)) return true; // Bot horizontal
        if (digitAt(0, col0Idx - 1) == digitAt(2, col2Idx + 1)) return true; // Diag down
        if (digitAt(0, col0Idx + 1) == digitAt(2, col2Idx - 1)) return true; // Diag up
        return false;
    }

    /**
     * Returns true if all 3 columns match on ANY of the 5 visual lines (top/mid/bot horizontal + 2 diagonals).
     */
    public static boolean hasAnyFiveLineWin(int col0Idx, int col1Idx, int col2Idx) {
        int t0 = digitAt(0, col0Idx - 1), m0 = digitAt(0, col0Idx), b0 = digitAt(0, col0Idx + 1);
        int t1 = digitAt(1, col1Idx - 1), m1 = digitAt(1, col1Idx), b1 = digitAt(1, col1Idx + 1);
        int t2 = digitAt(2, col2Idx - 1), m2 = digitAt(2, col2Idx), b2 = digitAt(2, col2Idx + 1);
        return (t0 == t1 && t1 == t2)
                || (m0 == m1 && m1 == m2)
                || (b0 == b1 && b1 == b2)
                || (t0 == m1 && m1 == b2)
                || (b0 == m1 && m1 == t2);
    }

    /**
     * Picks random 0..8 strip indices for columns 0, 1, 2 that do not form a 3-in-a-row win
     * on any of the 5 visual lines (2-of-a-kind reach arrangements are allowed).
     */
    public static int[] pickRandomNonWinIndices(RandomGenerator rng) {
        for (int attempt = 0; attempt < 64; attempt++) {
            int c0 = rng.nextInt(9);
            int c1 = rng.nextInt(9);
            int c2 = rng.nextInt(9);
            if (!hasAnyFiveLineWin(c0, c1, c2)) {
                return new int[]{c0, c1, c2};
            }
        }
        int base0 = rng.nextInt(9);
        int base2 = rng.nextInt(9);
        for (int i = 0; i < 9; i++) {
            int c1 = (base0 + i) % 9;
            if (!hasAnyFiveLineWin(base0, c1, base2)) {
                return new int[]{base0, c1, base2};
            }
        }
        return new int[]{0, 1, 2};
    }

    public static int digitTier(int digit) {
        if (digit == 7) return 4;
        if (digit == 3) return 3;
        if (digit % 2 == 1) return 2;
        return 1;
    }

    /**
     * Computes exact 0..8 strip indices for columns 0, 1, 2:
     * - Non-reach miss: GUARANTEES zero matches across ALL 5 visual lines (no false reach, no false 3-in-a-row)
     * - Reach miss: aligns col0 & col2 on preferredLine, GUARANTEES col1 does NOT complete ANY of the 5 visual lines
     * - Jackpot: aligns all 3 columns on preferredLine with reachDigit
     */
    public static int[] computeTargetIndices(
            RandomGenerator rng,
            boolean jackpot,
            boolean reach,
            int reachDigit,
            PayLine payLine
    ) {
        int d = Math.max(1, Math.min(9, reachDigit));
        PayLine line = payLine != null ? payLine : PayLine.CENTER;

        if (!reach && !jackpot) {
            int startC0 = rng.nextInt(9);
            int startC2 = rng.nextInt(9);
            int startC1 = rng.nextInt(9);
            for (int i = 0; i < 9; i++) {
                int c0 = (startC0 + i) % 9;
                for (int j = 0; j < 9; j++) {
                    int c2 = (startC2 + j) % 9;
                    if (!hasAnyFiveLineReach(c0, c2)) {
                        for (int k = 0; k < 9; k++) {
                            int c1 = (startC1 + k) % 9;
                            if (!hasAnyFiveLineWin(c0, c1, c2)) {
                                return new int[]{c0, c1, c2};
                            }
                        }
                    }
                }
            }
            return new int[]{0, 4, 2};
        }

        int idx0Std = indexOfDigit(0, d);
        int idx2Right = indexOfDigit(2, d);
        int c0 = switch (line) {
            case CENTER -> idx0Std;
            case DIAG_DOWN -> wrapIndex(idx0Std + 1);
            case DIAG_UP -> wrapIndex(idx0Std - 1);
        };
        int c2 = switch (line) {
            case CENTER -> idx2Right;
            case DIAG_DOWN -> wrapIndex(idx2Right - 1);
            case DIAG_UP -> wrapIndex(idx2Right + 1);
        };
        int winC1 = indexOfDigit(1, d);
        if (jackpot) {
            return new int[]{c0, winC1, c2};
        }

        // Reach miss: stop col1 near winC1 without completing ANY of the 5 visual lines!
        int[] offsets = {1, -1, 2, -2, 3, -3, 4, -4};
        for (int off : offsets) {
            int candidate = wrapIndex(winC1 + off);
            if (!hasAnyFiveLineWin(c0, candidate, c2)) {
                return new int[]{c0, candidate, c2};
            }
        }
        return new int[]{c0, wrapIndex(winC1 + 4), c2};
    }

    public static ReserveEntry createReserve(RandomGenerator rng, boolean stMode) {
        PachinkoSpec.SpinResult spin = PachinkoSpec.drawSpin(rng, stMode);
        return buildScenario(rng, spin.jackpot(), spin.reach(), spin.rounds(), spin.enterSt(), stMode);
    }

    public static ReserveEntry createForcedJackpot(RandomGenerator rng, int rounds, boolean enterSt) {
        return createForcedJackpot(rounds, enterSt, false, false, false);
    }

    public static ReserveEntry createForcedJackpot(int rounds, boolean enterSt, boolean revival, boolean ruleBreak) {
        return createForcedJackpot(rounds, enterSt, revival, ruleBreak, false);
    }

    public static ReserveEntry createForcedJackpot(
            int rounds,
            boolean enterSt,
            boolean revival,
            boolean ruleBreak,
            boolean promoteTo10R
    ) {
        if (ruleBreak) {
            return new ReserveEntry(
                    true, true, PachinkoSpec.BIG_ROUNDS, true,
                    ReserveColor.RED, 3,
                    WeaponTier.WOOD_HOE, WitherAttack.BLUE_SKULL, AllyType.PLAYER,
                    true, revival, true,
                    7, PayLine.DIAG_DOWN, CutInColor.RAINBOW, false, false
            );
        }
        int finalRounds = promoteTo10R ? PachinkoSpec.BIG_ROUNDS : rounds;
        int digit = (finalRounds >= PachinkoSpec.BIG_ROUNDS && !promoteTo10R) ? 7 : 3;
        return new ReserveEntry(
                true, true, finalRounds, enterSt,
                ReserveColor.RAINBOW, 3,
                revival ? WeaponTier.IRON_SWORD : WeaponTier.ENCHANTED_NETHERITE_SWORD,
                revival ? WitherAttack.BLUE_SKULL : WitherAttack.BLACK_SKULL,
                revival ? AllyType.IRON_GOLEM : AllyType.PLAYER,
                true, revival, false,
                digit, PayLine.CENTER, revival ? CutInColor.RED : CutInColor.GOLD, false, promoteTo10R
        );
    }

    public static ReserveEntry createForcedBlackout() {
        return new ReserveEntry(
                true, true, PachinkoSpec.BIG_ROUNDS, true,
                ReserveColor.RAINBOW, 0,
                WeaponTier.ENCHANTED_NETHERITE_SWORD, WitherAttack.BLACK_SKULL, AllyType.PLAYER,
                false, false, false,
                7, PayLine.CENTER, CutInColor.RAINBOW, true, false
        );
    }

    public static ReserveEntry createForcedMissReach() {
        return new ReserveEntry(
                false, true, 0, false,
                ReserveColor.BLUE, 2,
                WeaponTier.STONE_PICKAXE, WitherAttack.BLUE_SKULL, AllyType.AXOLOTL,
                true, false, false,
                4, PayLine.DIAG_UP, CutInColor.BLUE, false, false
        );
    }

    private static ReserveEntry buildScenario(
            RandomGenerator rng,
            boolean jackpot,
            boolean reach,
            int rounds,
            boolean enterSt,
            boolean stMode
    ) {
        PayLine line = pickPayLine(rng, jackpot);
        if (jackpot) {
            // Premium Blackout (プチュン) freeze (~15% of jackpots -> guaranteed 10R + ST!)
            if (rng.nextInt(100) < 15) {
                return new ReserveEntry(
                        true, true, PachinkoSpec.BIG_ROUNDS, true,
                        rng.nextInt(100) < 50 ? ReserveColor.RED : ReserveColor.WHITE,
                        0, WeaponTier.ENCHANTED_NETHERITE_SWORD, WitherAttack.BLACK_SKULL, AllyType.PLAYER,
                        false, false, false,
                        7, PayLine.CENTER, CutInColor.RAINBOW, true, false, stMode
                );
            }

            boolean ruleBreak = !stMode && rng.nextInt(100) < 12;
            if (ruleBreak) {
                WeaponTier lowWeapon = rng.nextBoolean() ? WeaponTier.WOOD_HOE : WeaponTier.STONE_PICKAXE;
                AllyType strongAlly = rng.nextInt(100) < 60 ? AllyType.PLAYER : AllyType.IRON_GOLEM;
                WitherAttack atk = rng.nextBoolean() ? WitherAttack.BLUE_SKULL : WitherAttack.WITHER_ARMOR;
                int digit = rng.nextBoolean() ? 7 : 3;
                boolean hasPush = rng.nextInt(100) < 92;
                return new ReserveEntry(
                        true, true, PachinkoSpec.BIG_ROUNDS, true,
                        rng.nextInt(100) < 55 ? ReserveColor.RED : ReserveColor.GREEN,
                        3, lowWeapon, atk, strongAlly, hasPush, false, true,
                        digit, line, CutInColor.RAINBOW, false, false
                );
            }

            int digit = pickJackpotDigit(rng, rounds, enterSt, stMode);
            int finalRounds = (digit == 7) ? PachinkoSpec.BIG_ROUNDS : rounds;
            boolean finalEnterSt = (digit == 7) || enterSt;
            // ~40% of 10R jackpots start as 4R and dramatically promote to 10R!
            boolean promoteTo10R = (finalRounds >= PachinkoSpec.BIG_ROUNDS) && rng.nextInt(100) < 40;

            boolean revival = rng.nextInt(100) < (stMode ? 22 : 25);
            int rSkullHit = rng.nextInt(100);
            int skullCount = stMode ? 0 : (rSkullHit < 70 ? 3 : (rSkullHit < 90 ? 2 : (rSkullHit < 95 ? 1 : 0)));
            boolean hasPush = rng.nextInt(100) < 92;
            ReserveColor color = pickJackpotColor(rng, revival);
            WeaponTier weapon = pickJackpotWeapon(rng, revival);
            WitherAttack attack = pickJackpotAttack(rng, revival);
            AllyType ally = pickJackpotAlly(rng, revival);
            CutInColor cutIn = pickJackpotCutIn(rng, revival);

            return new ReserveEntry(
                    true, true, finalRounds, finalEnterSt,
                    color, skullCount, weapon, attack, ally, hasPush, revival, false,
                    digit, line, cutIn, false, promoteTo10R, stMode
            );
        }

        if (reach) {
            int digit = pickMissReachDigit(rng, stMode);
            int rSkull = rng.nextInt(100);
            int skullCount = stMode ? 0 : (rSkull < 20 ? 3 : (rSkull < 40 ? 2 : (rSkull < 65 ? 1 : 0)));
            ReserveColor color = pickMissReachColor(rng);
            WeaponTier weapon = pickMissWeapon(rng);
            WitherAttack attack = pickMissAttack(rng);
            AllyType ally = pickMissAlly(rng);
            boolean hasPush = rng.nextInt(100) < 90;
            int rCi = rng.nextInt(100);
            CutInColor cutIn = rCi < 91 ? CutInColor.BLUE : (rCi < 99 ? CutInColor.RED : CutInColor.GOLD);
            return new ReserveEntry(
                    false, true, 0, false,
                    color, skullCount, weapon, attack, ally, hasPush, false, false,
                    digit, line, cutIn, false, false, stMode
            );
        }

        int r = rng.nextInt(100);
        ReserveColor color = r < 86 ? ReserveColor.WHITE : (r < 98 ? ReserveColor.BLUE : ReserveColor.GREEN);
        return new ReserveEntry(
                false, false, 0, false,
                color, 0, WeaponTier.IRON_SWORD, WitherAttack.BLACK_SKULL, AllyType.NONE, false, false, false,
                2, PayLine.CENTER, CutInColor.BLUE, false, false, stMode
        );
    }

    private static CutInColor pickJackpotCutIn(RandomGenerator rng, boolean revival) {
        int r = rng.nextInt(100);
        if (revival) {
            return r < 60 ? CutInColor.BLUE : CutInColor.RED;
        }
        if (r < 15) return CutInColor.RAINBOW;
        if (r < 60) return CutInColor.GOLD;
        return CutInColor.RED;
    }

    private static PayLine pickPayLine(RandomGenerator rng, boolean jackpot) {
        int r = rng.nextInt(100);
        if (jackpot) {
            if (r < 45) return PayLine.CENTER;
            if (r < 73) return PayLine.DIAG_DOWN;
            return PayLine.DIAG_UP;
        }
        if (r < 50) return PayLine.CENTER;
        if (r < 75) return PayLine.DIAG_DOWN;
        return PayLine.DIAG_UP;
    }

    private static int pickJackpotDigit(RandomGenerator rng, int rounds, boolean enterSt, boolean stMode) {
        int[] odds = {1, 5, 9};
        int[] evens = {2, 4, 6, 8};
        if (stMode) {
            int r = rng.nextInt(100);
            if (rounds >= PachinkoSpec.BIG_ROUNDS) {
                if (r < 60) return 7;
                if (r < 85) return 3;
                return odds[rng.nextInt(odds.length)];
            }
            if (r < 45) return evens[rng.nextInt(evens.length)];
            if (r < 80) return odds[rng.nextInt(odds.length)];
            if (r < 95) return 3;
            return 7;
        }
        if (rounds >= PachinkoSpec.BIG_ROUNDS && rng.nextInt(100) < 65) return 7;
        int r = rng.nextInt(100);
        if (enterSt) {
            if (r < 35) return 7;
            if (r < 62) return 3;
            return odds[rng.nextInt(odds.length)];
        }
        return evens[rng.nextInt(evens.length)];
    }

    private static int pickMissReachDigit(RandomGenerator rng, boolean stMode) {
        int[] evens = {2, 4, 6, 8};
        int[] odds = {1, 5, 9};
        int r = rng.nextInt(100);
        if (stMode) {
            if (r < 45) return evens[rng.nextInt(evens.length)];
            if (r < 80) return odds[rng.nextInt(odds.length)];
            if (r < 95) return 3;
            return 7;
        }
        if (r < 62) return evens[rng.nextInt(evens.length)];
        if (r < 88) return odds[rng.nextInt(odds.length)];
        if (r < 97) return 3;
        return 7;
    }

    private static ReserveColor pickJackpotColor(RandomGenerator rng, boolean revival) {
        int r = rng.nextInt(100);
        if (revival) {
            if (r < 30) return ReserveColor.BLUE;
            if (r < 70) return ReserveColor.GREEN;
            return ReserveColor.RED;
        }
        if (r < 15) return ReserveColor.RAINBOW;
        if (r < 60) return ReserveColor.RED;
        if (r < 90) return ReserveColor.GREEN;
        return ReserveColor.BLUE;
    }

    private static ReserveColor pickMissReachColor(RandomGenerator rng) {
        int r = rng.nextInt(100);
        if (r < 50) return ReserveColor.WHITE;
        if (r < 79) return ReserveColor.BLUE;
        if (r < 94) return ReserveColor.GREEN;
        return ReserveColor.RED;
    }

    private static WeaponTier pickJackpotWeapon(RandomGenerator rng, boolean revival) {
        int r = rng.nextInt(100);
        if (revival) {
            if (r < 25) return WeaponTier.BOW;
            if (r < 55) return WeaponTier.IRON_SWORD;
            if (r < 80) return WeaponTier.CROSSBOW;
            return WeaponTier.DIAMOND_SWORD;
        }
        if (r < 12) return WeaponTier.ENCHANTED_NETHERITE_SWORD;
        if (r < 22) return WeaponTier.FIREWORK_CROSSBOW;
        if (r < 44) return WeaponTier.NETHERITE_SWORD;
        if (r < 62) return WeaponTier.ENCHANTED_BOW;
        if (r < 78) return WeaponTier.DIAMOND_SWORD;
        if (r < 90) return WeaponTier.CROSSBOW;
        return WeaponTier.IRON_SWORD;
    }

    private static WeaponTier pickMissWeapon(RandomGenerator rng) {
        int r = rng.nextInt(100);
        if (r < 22) return WeaponTier.WOOD_HOE;
        if (r < 44) return WeaponTier.STONE_PICKAXE;
        if (r < 62) return WeaponTier.BOW;
        if (r < 78) return WeaponTier.IRON_SWORD;
        if (r < 88) return WeaponTier.CROSSBOW;
        if (r < 96) return WeaponTier.DIAMOND_SWORD;
        return rng.nextBoolean() ? WeaponTier.ENCHANTED_BOW : WeaponTier.NETHERITE_SWORD;
    }

    private static WitherAttack pickJackpotAttack(RandomGenerator rng, boolean revival) {
        int r = rng.nextInt(100);
        if (revival) {
            return r < 55 ? WitherAttack.BLUE_SKULL : WitherAttack.WITHER_ARMOR;
        }
        if (r < 48) return WitherAttack.BLACK_SKULL;
        if (r < 76) return WitherAttack.CHARGE;
        if (r < 90) return WitherAttack.WITHER_ARMOR;
        return WitherAttack.BLUE_SKULL;
    }

    private static WitherAttack pickMissAttack(RandomGenerator rng) {
        int r = rng.nextInt(100);
        if (r < 40) return WitherAttack.BLUE_SKULL;
        if (r < 72) return WitherAttack.WITHER_ARMOR;
        if (r < 90) return WitherAttack.CHARGE;
        return WitherAttack.BLACK_SKULL;
    }

    private static AllyType pickJackpotAlly(RandomGenerator rng, boolean revival) {
        int r = rng.nextInt(100);
        if (revival) {
            if (r < 40) return AllyType.NONE;
            if (r < 65) return AllyType.WOLF;
            return AllyType.IRON_GOLEM;
        }
        if (r < 22) return AllyType.PLAYER;
        if (r < 54) return AllyType.IRON_GOLEM;
        if (r < 74) return AllyType.WOLF;
        if (r < 88) return AllyType.BEES;
        return AllyType.AXOLOTL;
    }

    private static AllyType pickMissAlly(RandomGenerator rng) {
        int r = rng.nextInt(100);
        if (r < 48) return AllyType.NONE;
        if (r < 68) return AllyType.AXOLOTL;
        if (r < 84) return AllyType.BEES;
        if (r < 95) return AllyType.WOLF;
        return AllyType.IRON_GOLEM;
    }
}
