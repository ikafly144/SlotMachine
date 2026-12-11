package net.sabafly.slotmachine.slot.pachinko;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Scripted pachinko ball trajectory animator sized for a 128x128 (~55cm) board.
 * Settings 1..6 visibly adjust Heso/Hakama/Yori nail placement and control Heso entry probability.
 */
public class PachinkoBallAnimator {
    public static final int FIELD_LEFT = 3;
    public static final int FIELD_RIGHT = 109;
    public static final int FIELD_TOP = 3;
    public static final int FIELD_BOTTOM = 123;

    public static final double ARCH_CENTER_X = 56.0;
    public static final double ARCH_CENTER_Y = 56.0;
    public static final double ARCH_RADIUS = 53.0;

    public static final double SHOOTER_WALL_X = 11.0;
    public static final double SHOOTER_WALL_TOP_Y = 48.0;

    public static final int MAX_ACTIVE_BALLS = 24;

    public record Nail(double x, double y, boolean isInochi) {
        public Nail(double x, double y) {
            this(x, y, false);
        }
    }

    public record PocketRect(double x, double y, double width, double height) {
    }

    public enum HitType {
        HESO,
        DENCHU,
        ATTACKER,
        OUT
    }

    public static final PocketRect HESO_POCKET = new PocketRect(49, 103, 14, 8);
    public static final PocketRect DENCHU_POCKET = new PocketRect(94, 68, 12, 8);
    public static final PocketRect ATTACKER_POCKET = new PocketRect(92, 95, 14, 9);

    @SuppressWarnings("unchecked")
    private static final List<Nail>[] NAILS_BY_SETTING = buildNailsBySetting();

    private record TrajectoryPreset(double[][] waypoints, int durationTicks, HitType result) {
    }

    private static final TrajectoryPreset[] LEFT_HESO_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 54}, {13, 24}, {26, 13}, {20, 34}, {28, 50}, {24, 66}, {36, 80}, {46, 94}, {56, 106}
            }, 26, HitType.HESO),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 52}, {15, 22}, {32, 12}, {25, 36}, {18, 55}, {30, 72}, {43, 88}, {55, 106}
            }, 28, HitType.HESO),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 55}, {14, 26}, {24, 16}, {32, 40}, {26, 60}, {38, 76}, {50, 92}, {57, 106}
            }, 25, HitType.HESO)
    };

    private static final TrajectoryPreset[] LEFT_OUT_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 54}, {13, 25}, {25, 14}, {19, 38}, {24, 58}, {18, 82}, {24, 105}, {34, 120}
            }, 27, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 52}, {15, 22}, {29, 13}, {22, 42}, {31, 64}, {26, 88}, {38, 108}, {44, 120}
            }, 28, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 56}, {13, 28}, {22, 18}, {17, 46}, {22, 72}, {16, 96}, {22, 120}
            }, 26, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 53}, {14, 24}, {27, 14}, {34, 38}, {28, 62}, {42, 86}, {46, 106}, {47, 120}
            }, 27, HitType.OUT)
    };

    private static final TrajectoryPreset[] CENTER_HESO_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 50}, {16, 20}, {38, 8}, {56, 7}, {52, 26}, {59, 52}, {53, 80}, {56, 106}
            }, 27, HitType.HESO),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 50}, {16, 20}, {40, 8}, {58, 8}, {63, 30}, {54, 62}, {58, 86}, {55, 106}
            }, 28, HitType.HESO)
    };

    private static final TrajectoryPreset[] CENTER_OUT_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 50}, {16, 20}, {38, 8}, {54, 7}, {44, 32}, {38, 64}, {43, 94}, {41, 120}
            }, 27, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 50}, {16, 20}, {40, 8}, {60, 8}, {70, 34}, {74, 68}, {68, 96}, {70, 120}
            }, 27, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 50}, {16, 20}, {39, 8}, {56, 7}, {66, 28}, {62, 58}, {72, 92}, {66, 120}
            }, 28, HitType.OUT)
    };

    private static final TrajectoryPreset[] RIGHT_DENCHU_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 48}, {16, 18}, {42, 6}, {74, 7}, {96, 19}, {103, 42}, {99, 56}, {100, 72}
            }, 22, HitType.DENCHU),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 48}, {17, 17}, {44, 6}, {76, 8}, {98, 22}, {101, 46}, {103, 58}, {99, 72}
            }, 23, HitType.DENCHU)
    };

    private static final TrajectoryPreset[] RIGHT_ATTACKER_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 48}, {16, 18}, {42, 6}, {74, 7}, {96, 19}, {103, 44}, {99, 70}, {101, 86}, {99, 99}
            }, 25, HitType.ATTACKER),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 48}, {17, 17}, {44, 6}, {76, 8}, {97, 21}, {102, 48}, {97, 74}, {99, 88}, {98, 99}
            }, 26, HitType.ATTACKER)
    };

    private static final TrajectoryPreset[] RIGHT_OUT_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 48}, {16, 18}, {42, 6}, {74, 7}, {96, 19}, {103, 46}, {96, 74}, {88, 98}, {82, 120}
            }, 28, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 114}, {7, 48}, {17, 17}, {44, 6}, {76, 8}, {98, 22}, {104, 52}, {101, 82}, {92, 108}, {86, 120}
            }, 29, HitType.OUT)
    };

    private static final class AnimatedBall {
        final TrajectoryPreset preset;
        final double jitterX;
        final double jitterY;
        int elapsedTicks;
        final PachinkoBall view;

        AnimatedBall(TrajectoryPreset preset, double jitterX, double jitterY) {
            this.preset = preset;
            this.jitterX = jitterX;
            this.jitterY = jitterY;
            this.elapsedTicks = 0;
            this.view = new PachinkoBall(preset.waypoints()[0][0], preset.waypoints()[0][1], 0, 0);
        }

        boolean step() {
            elapsedTicks++;
            double t = Math.min(1.0, (double) elapsedTicks / preset.durationTicks());
            double[][] pts = preset.waypoints();
            int segCount = pts.length - 1;
            double scaled = t * segCount;
            int idx = Math.min(segCount - 1, (int) scaled);
            double localT = scaled - idx;

            double x = pts[idx][0] + (pts[idx + 1][0] - pts[idx][0]) * localT;
            double y = pts[idx][1] + (pts[idx + 1][1] - pts[idx][1]) * localT;
            double jitterWeight = Math.sin(Math.PI * t);
            view.x = x + jitterX * jitterWeight;
            view.y = y + jitterY * jitterWeight;
            view.ageTicks = elapsedTicks;
            return elapsedTicks >= preset.durationTicks();
        }
    }

    private final List<AnimatedBall> activeBalls = new ArrayList<>();

    @SuppressWarnings("unchecked")
    private static List<Nail>[] buildNailsBySetting() {
        List<Nail>[] result = new List[PachinkoSpec.MAX_SETTING];
        for (int s = 1; s <= PachinkoSpec.MAX_SETTING; s++) {
            PachinkoSpec.NailSetting ns = PachinkoSpec.nailSetting(s);
            List<Nail> list = new ArrayList<>();
            // Upper crown (Ten-kugi)
            list.add(new Nail(48, 10));
            list.add(new Nail(56, 9));
            list.add(new Nail(64, 10));

            // Left approach (Yori-kugi: shifts inward toward Heso on higher settings)
            double yori = ns.yoriBiasX();
            list.add(new Nail(16, 30));
            list.add(new Nail(22 + yori * 0.5, 36));
            list.add(new Nail(17, 46));
            list.add(new Nail(24 + yori * 0.7, 54));
            list.add(new Nail(16, 66));
            list.add(new Nail(23 + yori, 76));
            list.add(new Nail(18, 88));
            list.add(new Nail(28 + yori, 94));

            // Hakama funnel pair (dramatically widens on high settings, pinches on low settings)
            double spread = ns.hakamaSpread();
            list.add(new Nail(38 - spread, 96));
            list.add(new Nail(74 + spread, 96));
            list.add(new Nail(41 - spread * 0.6, 104));
            list.add(new Nail(71 + spread * 0.6, 104));

            // Heso Inochi-kugi pair (primary visual tell for nail reading: 6px..22px gap!)
            double gap = ns.inochiHalfGap();
            list.add(new Nail(56.0 - gap, 101, true));
            list.add(new Nail(56.0 + gap, 101, true));

            // Right lane guide nails
            list.add(new Nail(95, 30));
            list.add(new Nail(102, 40));
            list.add(new Nail(96, 52));
            list.add(new Nail(103, 60));
            list.add(new Nail(95, 84));
            list.add(new Nail(103, 88));

            result[s - 1] = Collections.unmodifiableList(list);
        }
        return result;
    }

    public static List<Nail> nailsForSetting(int settingId) {
        return NAILS_BY_SETTING[PachinkoSpec.clampSetting(settingId) - 1];
    }

    public List<PachinkoBall> getBalls() {
        List<PachinkoBall> result = new ArrayList<>(activeBalls.size());
        for (AnimatedBall b : activeBalls) {
            result.add(b.view);
        }
        return Collections.unmodifiableList(result);
    }

    public int activeBallCount() {
        return activeBalls.size();
    }

    public void clearBalls() {
        activeBalls.clear();
    }

    public boolean launchBall(
            PachinkoState.ShootLane lane,
            int settingId,
            boolean denchuOpen,
            boolean attackerOpen,
            RandomGenerator rng
    ) {
        if (activeBalls.size() >= MAX_ACTIVE_BALLS) {
            return false;
        }
        TrajectoryPreset preset = choosePreset(lane, settingId, denchuOpen, attackerOpen, rng);
        double jx = (rng.nextDouble() - 0.5) * 3.0;
        double jy = (rng.nextDouble() - 0.5) * 2.0;
        activeBalls.add(new AnimatedBall(preset, jx, jy));
        return true;
    }

    public List<HitType> stepTick() {
        List<HitType> hits = new ArrayList<>();
        Iterator<AnimatedBall> it = activeBalls.iterator();
        while (it.hasNext()) {
            AnimatedBall ball = it.next();
            if (ball.step()) {
                hits.add(ball.preset.result());
                it.remove();
            }
        }
        return hits;
    }

    private TrajectoryPreset choosePreset(
            PachinkoState.ShootLane lane,
            int settingId,
            boolean denchuOpen,
            boolean attackerOpen,
            RandomGenerator rng
    ) {
        PachinkoSpec.NailSetting ns = PachinkoSpec.nailSetting(settingId);
        int roll = rng.nextInt(100);
        return switch (lane) {
            case LEFT -> roll < ns.leftHesoPercent()
                    ? LEFT_HESO_PRESETS[rng.nextInt(LEFT_HESO_PRESETS.length)]
                    : LEFT_OUT_PRESETS[rng.nextInt(LEFT_OUT_PRESETS.length)];
            case CENTER -> roll < ns.centerHesoPercent()
                    ? CENTER_HESO_PRESETS[rng.nextInt(CENTER_HESO_PRESETS.length)]
                    : CENTER_OUT_PRESETS[rng.nextInt(CENTER_OUT_PRESETS.length)];
            case RIGHT -> {
                if (attackerOpen && roll < 78) {
                    yield RIGHT_ATTACKER_PRESETS[rng.nextInt(RIGHT_ATTACKER_PRESETS.length)];
                }
                if (denchuOpen && roll < 65) {
                    yield RIGHT_DENCHU_PRESETS[rng.nextInt(RIGHT_DENCHU_PRESETS.length)];
                }
                yield RIGHT_OUT_PRESETS[rng.nextInt(RIGHT_OUT_PRESETS.length)];
            }
        };
    }
}
