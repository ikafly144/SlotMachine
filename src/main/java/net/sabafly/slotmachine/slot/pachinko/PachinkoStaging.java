package net.sabafly.slotmachine.slot.pachinko;

import java.util.random.RandomGenerator;

public final class PachinkoStaging {

    public enum ReserveColor {
        WHITE,
        BLUE,
        GREEN,
        RED,
        RAINBOW;

        public boolean isHot() {
            return this == RED || this == RAINBOW;
        }
    }

    public enum PreviewType {
        NONE,
        BUBBLES,
        FISH_SCHOOL
    }

    public record ReserveEntry(
            boolean jackpot,
            boolean reach,
            int rounds,
            boolean enterSt,
            ReserveColor color,
            int pseudoCount,
            PreviewType preview,
            boolean hasPushChance
    ) {
    }

    private PachinkoStaging() {
    }

    public static ReserveEntry createReserve(RandomGenerator rng, int settingId, boolean stMode) {
        PachinkoSpec.SpinResult spin = PachinkoSpec.drawSpin(rng, settingId, stMode);
        return buildScenario(rng, spin.jackpot(), spin.reach(), spin.rounds(), spin.enterSt(), stMode);
    }

    public static ReserveEntry createForcedJackpot(RandomGenerator rng, int rounds, boolean enterSt) {
        return new ReserveEntry(
                true,
                true,
                rounds,
                enterSt,
                ReserveColor.RAINBOW,
                3,
                PreviewType.FISH_SCHOOL,
                true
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
            int r = rng.nextInt(100);
            ReserveColor color;
            if (r < 15) {
                color = ReserveColor.RAINBOW;
            } else if (r < 55) {
                color = ReserveColor.RED;
            } else if (r < 85) {
                color = ReserveColor.GREEN;
            } else {
                color = ReserveColor.BLUE;
            }
            int pseudo = stMode ? 1 : (rng.nextInt(100) < 55 ? 3 : 2);
            PreviewType preview = rng.nextInt(100) < 70 ? PreviewType.FISH_SCHOOL : PreviewType.BUBBLES;
            return new ReserveEntry(true, true, rounds, enterSt, color, pseudo, preview, true);
        }

        if (reach) {
            int r = rng.nextInt(100);
            ReserveColor color;
            if (r < 10) {
                color = ReserveColor.RED;
            } else if (r < 40) {
                color = ReserveColor.GREEN;
            } else if (r < 75) {
                color = ReserveColor.BLUE;
            } else {
                color = ReserveColor.WHITE;
            }
            int pseudo = (!stMode && rng.nextInt(100) < 35) ? 2 : 1;
            PreviewType preview = rng.nextInt(100) < 20 ? PreviewType.FISH_SCHOOL : PreviewType.BUBBLES;
            boolean push = preview == PreviewType.FISH_SCHOOL || rng.nextInt(100) < 45;
            return new ReserveEntry(false, true, 0, false, color, pseudo, preview, push);
        }

        // Normal miss
        ReserveColor color = rng.nextInt(100) < 8 ? ReserveColor.BLUE : ReserveColor.WHITE;
        return new ReserveEntry(false, false, 0, false, color, 1, PreviewType.NONE, false);
    }
}
