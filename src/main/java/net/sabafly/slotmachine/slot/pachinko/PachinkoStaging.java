package net.sabafly.slotmachine.slot.pachinko;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Wither Subjugation staging model:
 * - 3-line reel strip evaluation (Center horizontal + 2 diagonals, supporting double-reach)
 * - Reach digit reliability tiers (7 > 3 > odd > even)
 * - Vanilla-faithful 10-tier weapons (no Diamond Bow; Bow -> Crossbow -> Enchanted Bow -> Firework Crossbow)
 * - Reserve pre-reads, Wither attack patterns, ally reinforcements, Totem revivals, and rule-break guarantees.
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
        private final int damageHp; // out of 20 HP (10 hearts)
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
        NONE("ソロ討伐"),
        AXOLOTL("ウーパールーパー参戦!"),
        BEES("ミツバチ群参戦!"),
        WOLF("オオカミ参戦!"),
        IRON_GOLEM("アイアンゴーレム参戦!!"),
        PLAYER("味方プレイヤー参戦!!");

        private final String displayName;

        AllyType(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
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
            int skullCount, // 1..3 Wither Skeleton Skulls collected
            WeaponTier weapon,
            WitherAttack witherAttack,
            AllyType ally,
            boolean hasPushChance,
            boolean revival,
            boolean ruleBreak,
            int reachDigit,
            PayLine payLine
    ) {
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
     * Evaluates which of the 3 paylines (CENTER, DIAG_DOWN, DIAG_UP) have matching col0 and col2 digits.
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
     * Evaluates which of the 3 paylines have all 3 columns matching.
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

    public static int reachDigitOnLine(int col0Idx, PayLine line) {
        return switch (line) {
            case CENTER -> digitAt(0, col0Idx);
            case DIAG_DOWN -> digitAt(0, col0Idx - 1);
            case DIAG_UP -> digitAt(0, col0Idx + 1);
        };
    }

    public static int digitTier(int digit) {
        if (digit == 7) return 4; // Super Hot / 10R+ST guaranteed on win
        if (digit == 3) return 3; // Strong chance
        if (digit % 2 == 1) return 2; // Odd chance
        return 1; // Even normal
    }

    public static String reachDigitTag(int digit) {
        return switch (digitTier(digit)) {
            case 4 -> "【7テンパイ激熱!!】";
            case 3 -> "【3テンパイ強チャンス!】";
            case 2 -> "【奇数テンパイ】";
            default -> "";
        };
    }

    /**
     * Computes exact 0..8 strip indices for columns 0, 1, 2 that honor jackpot/reach/miss
     * across all 3 paylines without accidental false wins.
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
            for (int attempt = 0; attempt < 40; attempt++) {
                int c0 = rng.nextInt(9);
                int c2 = rng.nextInt(9);
                if (evaluateReachLines(c0, c2).isEmpty()) {
                    int c1 = rng.nextInt(9);
                    return new int[]{c0, c1, c2};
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

        // Miss reach: stop col1 near winC1 (+/-1 or +/-2) without winning on ANY of the 3 paylines
        int[] offsets = {1, -1, 2, -2, 3, -3};
        for (int off : offsets) {
            int candidate = wrapIndex(winC1 + off);
            if (evaluateWinningLines(c0, candidate, c2).isEmpty()) {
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
        return createForcedJackpot(rounds, enterSt, false, false);
    }

    public static ReserveEntry createForcedJackpot(int rounds, boolean enterSt, boolean revival, boolean ruleBreak) {
        if (ruleBreak) {
            return new ReserveEntry(
                    true, true, PachinkoSpec.BIG_ROUNDS, true,
                    ReserveColor.RED, 3,
                    WeaponTier.WOOD_HOE, WitherAttack.BLUE_SKULL, AllyType.PLAYER,
                    true, revival, true,
                    7, PayLine.DIAG_DOWN
            );
        }
        int digit = rounds >= PachinkoSpec.BIG_ROUNDS ? 7 : 3;
        return new ReserveEntry(
                true, true, rounds, enterSt,
                ReserveColor.RAINBOW, 3,
                revival ? WeaponTier.IRON_SWORD : WeaponTier.ENCHANTED_NETHERITE_SWORD,
                revival ? WitherAttack.BLUE_SKULL : WitherAttack.BLACK_SKULL,
                revival ? AllyType.IRON_GOLEM : AllyType.PLAYER,
                true, revival, false,
                digit, PayLine.CENTER
        );
    }

    public static ReserveEntry createForcedMissReach() {
        return new ReserveEntry(
                false, true, 0, false,
                ReserveColor.BLUE, 2,
                WeaponTier.STONE_PICKAXE, WitherAttack.BLUE_SKULL, AllyType.AXOLOTL,
                true, false, false,
                4, PayLine.DIAG_UP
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
            boolean ruleBreak = !stMode && rng.nextInt(100) < 12;
            if (ruleBreak) {
                WeaponTier lowWeapon = rng.nextBoolean() ? WeaponTier.WOOD_HOE : WeaponTier.STONE_PICKAXE;
                AllyType strongAlly = rng.nextInt(100) < 60 ? AllyType.PLAYER : AllyType.IRON_GOLEM;
                WitherAttack atk = rng.nextBoolean() ? WitherAttack.BLUE_SKULL : WitherAttack.WITHER_ARMOR;
                int digit = rng.nextBoolean() ? 7 : 3;
                return new ReserveEntry(
                        true, true, PachinkoSpec.BIG_ROUNDS, true,
                        rng.nextInt(100) < 55 ? ReserveColor.RED : ReserveColor.GREEN,
                        3, lowWeapon, atk, strongAlly, true, false, true,
                        digit, line
                );
            }

            int digit = pickJackpotDigit(rng, rounds, enterSt);
            int finalRounds = (digit == 7) ? PachinkoSpec.BIG_ROUNDS : rounds;
            boolean finalEnterSt = (digit == 7) || enterSt;

            boolean revival = rng.nextInt(100) < (stMode ? 22 : 25);
            int skullCount = stMode ? 1 : (rng.nextInt(100) < 70 ? 3 : 2);
            ReserveColor color = pickJackpotColor(rng, revival);
            WeaponTier weapon = pickJackpotWeapon(rng, revival);
            WitherAttack attack = pickJackpotAttack(rng, revival);
            AllyType ally = pickJackpotAlly(rng, revival);

            return new ReserveEntry(
                    true, true, finalRounds, finalEnterSt,
                    color, skullCount, weapon, attack, ally, true, revival, false,
                    digit, line
            );
        }

        if (reach) {
            int digit = pickMissReachDigit(rng);
            int skullCount = stMode ? 1 : (rng.nextInt(100) < 40 ? 2 : 1);
            ReserveColor color = pickMissReachColor(rng);
            WeaponTier weapon = pickMissWeapon(rng);
            WitherAttack attack = pickMissAttack(rng);
            AllyType ally = pickMissAlly(rng);
            boolean hasPush = rng.nextInt(100) < 65;
            return new ReserveEntry(
                    false, true, 0, false,
                    color, skullCount, weapon, attack, ally, hasPush, false, false,
                    digit, line
            );
        }

        int r = rng.nextInt(100);
        ReserveColor color = r < 72 ? ReserveColor.WHITE : (r < 93 ? ReserveColor.BLUE : ReserveColor.GREEN);
        return new ReserveEntry(
                false, false, 0, false,
                color, 1, WeaponTier.IRON_SWORD, WitherAttack.BLACK_SKULL, AllyType.NONE, false, false, false,
                2, PayLine.CENTER
        );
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

    private static int pickJackpotDigit(RandomGenerator rng, int rounds, boolean enterSt) {
        if (rounds >= PachinkoSpec.BIG_ROUNDS && rng.nextInt(100) < 65) return 7;
        int r = rng.nextInt(100);
        if (enterSt) {
            if (r < 35) return 7;
            if (r < 62) return 3;
            int[] odds = {1, 5, 9};
            return odds[rng.nextInt(odds.length)];
        }
        int[] evens = {2, 4, 6, 8};
        return evens[rng.nextInt(evens.length)];
    }

    private static int pickMissReachDigit(RandomGenerator rng) {
        int r = rng.nextInt(100);
        if (r < 62) {
            int[] evens = {2, 4, 6, 8};
            return evens[rng.nextInt(evens.length)];
        }
        if (r < 88) {
            int[] odds = {1, 5, 9};
            return odds[rng.nextInt(odds.length)];
        }
        if (r < 97) return 3;
        return 7; // Rare exciting 7 miss
    }

    private static ReserveColor pickJackpotColor(RandomGenerator rng, boolean revival) {
        int r = rng.nextInt(100);
        if (revival) {
            if (r < 30) return ReserveColor.BLUE;
            if (r < 70) return ReserveColor.GREEN;
            return ReserveColor.RED;
        }
        if (r < 18) return ReserveColor.RAINBOW;
        if (r < 64) return ReserveColor.RED;
        if (r < 90) return ReserveColor.GREEN;
        return ReserveColor.BLUE;
    }

    private static ReserveColor pickMissReachColor(RandomGenerator rng) {
        int r = rng.nextInt(100);
        if (r < 42) return ReserveColor.WHITE;
        if (r < 74) return ReserveColor.BLUE;
        if (r < 93) return ReserveColor.GREEN;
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
