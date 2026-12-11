package net.sabafly.slotmachine.slot.pachinko;

import java.util.random.RandomGenerator;

/**
 * Wither Subjugation staging model: reserve pre-reads, player equipment tiers,
 * Wither attack patterns, ally reinforcements, Totem of Undying revivals, and rule-break guarantees.
 */
public final class PachinkoStaging {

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
        WOOD_HOE("木のクワ", "wooden_hoe", false, 1),
        STONE_PICKAXE("石のピッケル", "stone_pickaxe", false, 1),
        IRON_BOW("鉄の弓", "bow", false, 2),
        IRON_SWORD("鉄の剣", "iron_sword", false, 2),
        DIAMOND_BOW("ダイヤの弓", "bow", true, 3),
        DIAMOND_SWORD("ダイヤの剣", "diamond_sword", false, 3),
        NETHERITE_SWORD("ネザライトの剣", "netherite_sword", false, 4),
        ENCHANTED_NETHERITE_SWORD("エンチャントネザライト剣", "netherite_sword", true, 5);

        private final String displayName;
        private final String itemKey;
        private final boolean glint;
        private final int tierRank;

        WeaponTier(String displayName, String itemKey, boolean glint, int tierRank) {
            this.displayName = displayName;
            this.itemKey = itemKey;
            this.glint = glint;
            this.tierRank = tierRank;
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

        public boolean isLowTier() {
            return tierRank <= 1;
        }

        public boolean isGuaranteed() {
            return this == ENCHANTED_NETHERITE_SWORD;
        }
    }

    public enum WitherAttack {
        BLACK_SKULL("黒ウィザースカル連射"),
        CHARGE("ウィザー突進攻撃!"),
        BLUE_SKULL("青ウィザースカル強攻撃!!"),
        WITHER_ARMOR("ウィザーアーマー展開!!");

        private final String displayName;

        WitherAttack(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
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
            int skullCount, // 1..3 Wither Skeleton Skulls collected (pseudo-continuous)
            WeaponTier weapon,
            WitherAttack witherAttack,
            AllyType ally,
            boolean hasPushChance,
            boolean revival,
            boolean ruleBreak
    ) {
    }

    private PachinkoStaging() {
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
                    true, revival, true
            );
        }
        return new ReserveEntry(
                true, true, rounds, enterSt,
                ReserveColor.RAINBOW, 3,
                revival ? WeaponTier.IRON_SWORD : WeaponTier.ENCHANTED_NETHERITE_SWORD,
                revival ? WitherAttack.BLUE_SKULL : WitherAttack.BLACK_SKULL,
                revival ? AllyType.IRON_GOLEM : AllyType.PLAYER,
                true, revival, false
        );
    }

    public static ReserveEntry createForcedMissReach() {
        return new ReserveEntry(
                false, true, 0, false,
                ReserveColor.BLUE, 2,
                WeaponTier.STONE_PICKAXE, WitherAttack.BLUE_SKULL, AllyType.AXOLOTL,
                true, false, false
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
        if (jackpot) {
            // Check for exciting rule-break pattern (low-tier hoe/pickaxe comeback -> guaranteed 10R + ST!)
            boolean ruleBreak = !stMode && rng.nextInt(100) < 12;
            if (ruleBreak) {
                WeaponTier lowWeapon = rng.nextBoolean() ? WeaponTier.WOOD_HOE : WeaponTier.STONE_PICKAXE;
                AllyType ally = rng.nextBoolean() ? AllyType.PLAYER : AllyType.IRON_GOLEM;
                boolean revival = rng.nextInt(100) < 40;
                return new ReserveEntry(
                        true, true, PachinkoSpec.BIG_ROUNDS, true,
                        ReserveColor.RED, 3,
                        lowWeapon, WitherAttack.BLUE_SKULL, ally,
                        true, revival, true
                );
            }

            // Standard jackpot scenario
            int cr = rng.nextInt(100);
            ReserveColor color;
            if (cr < 15) color = ReserveColor.RAINBOW;
            else if (cr < 55) color = ReserveColor.RED;
            else if (cr < 85) color = ReserveColor.GREEN;
            else color = ReserveColor.BLUE;

            int skulls = stMode ? 1 : (rng.nextInt(100) < 60 ? 3 : 2);

            int wr = rng.nextInt(100);
            WeaponTier weapon;
            if (wr < 16) weapon = WeaponTier.ENCHANTED_NETHERITE_SWORD;
            else if (wr < 46) weapon = WeaponTier.NETHERITE_SWORD;
            else if (wr < 72) weapon = WeaponTier.DIAMOND_SWORD;
            else if (wr < 88) weapon = WeaponTier.DIAMOND_BOW;
            else weapon = WeaponTier.IRON_SWORD;

            int ar = rng.nextInt(100);
            WitherAttack attack;
            if (ar < 45) attack = WitherAttack.BLACK_SKULL;
            else if (ar < 72) attack = WitherAttack.CHARGE;
            else if (ar < 90) attack = WitherAttack.BLUE_SKULL;
            else attack = WitherAttack.WITHER_ARMOR;

            int alr = rng.nextInt(100);
            AllyType ally;
            if (alr < 18) ally = AllyType.PLAYER;
            else if (alr < 48) ally = AllyType.IRON_GOLEM;
            else if (alr < 72) ally = AllyType.WOLF;
            else if (alr < 86) ally = AllyType.BEES;
            else if (alr < 94) ally = AllyType.AXOLOTL;
            else ally = AllyType.NONE;

            // Totem of Undying comeback revival (~25% of jackpots, higher if high-danger attack)
            boolean revival = !weapon.isGuaranteed() && !ally.isGuaranteed()
                    && rng.nextInt(100) < (attack.isHighDanger() ? 45 : 22);
            boolean finalEnterSt = enterSt || revival;
            return new ReserveEntry(
                    true, true, rounds, finalEnterSt,
                    color, skulls, weapon, attack, ally,
                    true, revival, false
            );
        }

        if (reach) {
            int cr = rng.nextInt(100);
            ReserveColor color;
            if (cr < 8) color = ReserveColor.RED;
            else if (cr < 35) color = ReserveColor.GREEN;
            else if (cr < 70) color = ReserveColor.BLUE;
            else color = ReserveColor.WHITE;

            int skulls = (!stMode && rng.nextInt(100) < 35) ? 2 : 1;

            int wr = rng.nextInt(100);
            WeaponTier weapon;
            if (wr < 24) weapon = WeaponTier.WOOD_HOE;
            else if (wr < 48) weapon = WeaponTier.STONE_PICKAXE;
            else if (wr < 72) weapon = WeaponTier.IRON_BOW;
            else if (wr < 88) weapon = WeaponTier.IRON_SWORD;
            else if (wr < 96) weapon = WeaponTier.DIAMOND_BOW;
            else weapon = WeaponTier.DIAMOND_SWORD;

            int ar = rng.nextInt(100);
            WitherAttack attack;
            if (ar < 35) attack = WitherAttack.BLUE_SKULL;
            else if (ar < 65) attack = WitherAttack.WITHER_ARMOR;
            else if (ar < 88) attack = WitherAttack.CHARGE;
            else attack = WitherAttack.BLACK_SKULL;

            int alr = rng.nextInt(100);
            AllyType ally;
            if (alr < 48) ally = AllyType.NONE;
            else if (alr < 72) ally = AllyType.AXOLOTL;
            else if (alr < 88) ally = AllyType.BEES;
            else if (alr < 97) ally = AllyType.WOLF;
            else ally = AllyType.IRON_GOLEM;

            boolean push = weapon.tierRank() >= 2 || rng.nextInt(100) < 50;
            return new ReserveEntry(
                    false, true, 0, false,
                    color, skulls, weapon, attack, ally,
                    push, false, false
            );
        }

        // Normal miss
        ReserveColor color = rng.nextInt(100) < 8 ? ReserveColor.BLUE : ReserveColor.WHITE;
        return new ReserveEntry(
                false, false, 0, false,
                color, 1, WeaponTier.IRON_SWORD, WitherAttack.BLACK_SKULL, AllyType.NONE,
                false, false, false
        );
    }
}
