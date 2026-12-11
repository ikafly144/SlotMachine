package net.sabafly.slotmachine.slot.pachinko;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Scripted, natural-looking pachinko ball trajectory animator sized for a 128x128 (~55cm) board.
 * Replaces heavy physics simulation with curated nail-bounce waypoint animations for LEFT, CENTER, and RIGHT lanes.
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

    public record Nail(double x, double y) {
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

    private static final List<Nail> NAILS = createNails();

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
            // Fade jitter out at launch rail and final pocket entry so pockets look crisp
            double jitterWeight = Math.sin(Math.PI * t);
            view.x = x + jitterX * jitterWeight;
            view.y = y + jitterY * jitterWeight;
            view.ageTicks = elapsedTicks;
            return elapsedTicks >= preset.durationTicks();
        }
    }

    private final List<AnimatedBall> activeBalls = new ArrayList<>();

    private static List<Nail> createNails() {
        // Real-scale (~55cm / 128px) fine nail layout framing the open center LCD
        List<Nail> list = new ArrayList<>();
        double[][] coords = {
                // Upper crown (Ten-kugi)
                {48, 10}, {56, 9}, {64, 10},
                // Left approach (Yorikugi / Kazaguruma area)
                {16, 30}, {22, 36}, {17, 46}, {24, 54},
                {16, 66}, {23, 76}, {18, 88}, {28, 94},
                // Heso funnel (Hakama & Heso)
                {39, 97}, {47, 101}, {65, 101}, {73, 97},
                // Right lane guide nails
                {95, 30}, {102, 40}, {96, 52}, {103, 60},
                {95, 84}, {103, 88}
        };
        for (double[] c : coords) {
            list.add(new Nail(c[0], c[1]));
        }
        return Collections.unmodifiableList(list);
    }

    public static List<Nail> nails() {
        return NAILS;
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
            boolean denchuOpen,
            boolean attackerOpen,
            RandomGenerator rng
    ) {
        if (activeBalls.size() >= MAX_ACTIVE_BALLS) {
            return false;
        }
        TrajectoryPreset preset = choosePreset(lane, denchuOpen, attackerOpen, rng);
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
            boolean denchuOpen,
            boolean attackerOpen,
            RandomGenerator rng
    ) {
        int roll = rng.nextInt(100);
        return switch (lane) {
            case LEFT -> roll < 28
                    ? LEFT_HESO_PRESETS[rng.nextInt(LEFT_HESO_PRESETS.length)]
                    : LEFT_OUT_PRESETS[rng.nextInt(LEFT_OUT_PRESETS.length)];
            case CENTER -> roll < 20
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
