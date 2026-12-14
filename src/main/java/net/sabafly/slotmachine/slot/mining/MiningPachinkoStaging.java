package net.sabafly.slotmachine.slot.mining;

import java.util.random.RandomGenerator;

/**
 * Presentation choreography generator for P MINING RUSH.
 * Generates Sakibare (入賞時先バレ), Pseudo-continuous (疑似連), Cave Biome zones,
 * Structure SP reaches, Pickaxe tiers, and TNT Revival flags consistently from spin outcomes.
 */
public final class MiningPachinkoStaging {
    public static final int REEL_LEN = 9;

    private static final int[][] REEL_STRIPS = {
            {1, 2, 3, 4, 5, 6, 7, 8, 9},
            {1, 4, 7, 2, 5, 8, 3, 6, 9},
            {9, 8, 7, 6, 5, 4, 3, 2, 1}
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
            MiningPachinkoSpec.Mode drawnMode
    ) {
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

    public static int[] pickRandomNonWinIndices(RandomGenerator rng) {
        int i0 = rng.nextInt(REEL_LEN);
        int i2 = rng.nextInt(REEL_LEN);
        int d0 = digitAt(0, i0);
        int d2 = digitAt(2, i2);
        int i1 = rng.nextInt(REEL_LEN);
        if (d0 == d2) {
            i2 = wrapIndex(i2 + 1);
        }
        return new int[]{i0, i1, i2};
    }

    public static ReserveEntry buildReserveEntry(
            RandomGenerator rng,
            MiningPachinkoSpec.SpinResult result,
            MiningPachinkoSpec.Mode mode
    ) {
        boolean jackpot = result.jackpot();
        boolean reach = result.reach();
        MiningPachinkoSpec.BonusType bonus = result.bonusType();

        // 1. Entry Sakibare (入賞時先バレ): 60% on jackpot, 0.4% on normal miss -> ~43.1% reliability at 1/199
        boolean sakibare = jackpot
                ? rng.nextInt(100) < 60
                : (mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL ? rng.nextInt(1000) < 4 : rng.nextInt(100) < 2);

        // 2. Reserve color
        ReserveColor color = pickReserveColor(rng, jackpot, reach, sakibare, bonus);

        // 3. Pseudo-continuous count (疑似連 0..3): ~50% reliability at pseudo-3 in normal mode
        int pseudoCount = 0;
        if (mode != MiningPachinkoSpec.Mode.NETHER_LT) {
            if (jackpot) {
                int r = rng.nextInt(100);
                pseudoCount = r < 55 ? 3 : (r < 85 ? 2 : 1);
            } else if (sakibare) {
                pseudoCount = rng.nextInt(100) < 60 ? 3 : 2;
            } else if (reach) {
                int r = rng.nextInt(200);
                pseudoCount = r == 0 ? 3 : (r < 45 ? 2 : (r < 120 ? 1 : 0));
            } else if (rng.nextInt(100) < 6) {
                pseudoCount = 1; // occasional fake 1-step pseudo
            }
        }

        // 4. Pickaxe tier
        MiningPachinkoSpec.PickaxeTier pickaxe = pickPickaxe(rng, jackpot, reach, sakibare, mode, bonus);

        // 5. Cave biome zone trigger (only in OVERWORLD_NORMAL)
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

        // 6. Structure SP reach
        MiningPachinkoSpec.StructureReach structure = MiningPachinkoSpec.StructureReach.NONE;
        if (reach || sakibare) {
            structure = pickStructure(rng, jackpot, sakibare, pseudoCount, mode, bonus);
        }

        // 7. Ore revealed from the mined block
        MiningPachinkoSpec.OreResult ore = pickOre(rng, jackpot, mode, bonus);

        // 8. Push chance & TNT revival
        boolean hasPushChance = (reach || sakibare) && (jackpot || rng.nextInt(100) < 55);
        boolean tntRevival = jackpot && rng.nextInt(100) < (mode == MiningPachinkoSpec.Mode.NETHER_LT ? 10 : 12);

        // 9. Reach digit (7 for Diamond/Nether LT, odd for Rush, even for normal 4R)
        int reachDigit = pickReachDigit(rng, jackpot, bonus);

        return new ReserveEntry(
                jackpot,
                reach || sakibare,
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
                mode
        );
    }

    private static ReserveColor pickReserveColor(
            RandomGenerator rng,
            boolean jackpot,
            boolean reach,
            boolean sakibare,
            MiningPachinkoSpec.BonusType bonus
    ) {
        if (jackpot && (bonus == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R || bonus == MiningPachinkoSpec.BonusType.NETHER_LT_10R)
                && rng.nextInt(100) < 30) {
            return ReserveColor.RAINBOW;
        }
        if (sakibare) {
            return (jackpot && rng.nextInt(100) < 25) ? ReserveColor.GOLD : ReserveColor.RED;
        }
        if (jackpot) {
            int r = rng.nextInt(100);
            if (r < 15) return ReserveColor.GOLD;
            if (r < 55) return ReserveColor.RED;
            if (r < 85) return ReserveColor.GREEN;
            return ReserveColor.BLUE;
        }
        if (reach) {
            int r = rng.nextInt(100);
            if (r < 15) return ReserveColor.RED;
            if (r < 45) return ReserveColor.GREEN;
            if (r < 80) return ReserveColor.BLUE;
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
        return rng.nextInt(100) < 35 ? MiningPachinkoSpec.PickaxeTier.IRON : MiningPachinkoSpec.PickaxeTier.STONE;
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
