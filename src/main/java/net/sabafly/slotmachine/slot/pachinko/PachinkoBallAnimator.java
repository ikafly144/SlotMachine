// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Natural multi-bounce pachinko ball animator and realistic nail layout sized for a 128x128 board
 * using a 2x2px ball scale (~11mm real pachinko ball).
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
    public static final double SHOOTER_WALL_TOP_Y = 42.0;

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

    public record BallHit(HitType type, boolean launchedInNormal) {
    }

    // 2x2 ball scale pockets
    public static final PocketRect HESO_POCKET = new PocketRect(51, 104, 10, 7);
    public static final PocketRect DENCHU_POCKET = new PocketRect(95, 69, 9, 6);
    public static final PocketRect ATTACKER_POCKET = new PocketRect(92, 96, 14, 6);

    @SuppressWarnings("unchecked")
    private static final List<Nail>[] NAILS_BY_SETTING = buildNailsBySetting();

    private record TrajectoryPreset(double[][] waypoints, int railEndIndex, int durationTicks, HitType result) {
    }

    private static final TrajectoryPreset[] LEFT_HESO_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 56}, {10, 26}, {22, 13}, {18, 28}, {15, 42}, {19, 56}, {18, 70}, {25, 84}, {39, 93}, {50, 99}, {56, 106}
            }, 3, 28, HitType.HESO),
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 54}, {11, 24}, {26, 12}, {21, 30}, {16, 48}, {20, 65}, {28, 82}, {44, 92}, {55, 106}
            }, 3, 30, HitType.HESO),
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 58}, {10, 28}, {20, 15}, {17, 34}, {22, 52}, {18, 68}, {26, 86}, {41, 96}, {56, 106}
            }, 3, 27, HitType.HESO)
    };

    private static final TrajectoryPreset[] LEFT_OUT_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 56}, {10, 26}, {22, 14}, {17, 34}, {15, 52}, {18, 69}, {15, 88}, {22, 106}, {32, 121}
            }, 3, 29, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 54}, {11, 24}, {26, 12}, {21, 32}, {16, 54}, {22, 74}, {32, 94}, {43, 109}, {46, 121}
            }, 3, 30, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 58}, {10, 28}, {19, 16}, {15, 40}, {18, 62}, {14, 84}, {17, 104}, {24, 121}
            }, 3, 28, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 55}, {11, 25}, {24, 13}, {19, 36}, {23, 58}, {34, 84}, {45, 98}, {48, 110}, {49, 121}
            }, 3, 29, HitType.OUT)
    };

    private static final TrajectoryPreset[] RIGHT_DENCHU_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 52}, {12, 22}, {36, 10}, {72, 10}, {96, 20}, {103, 38}, {99, 54}, {101, 63}, {99, 71}
            }, 5, 24, HitType.DENCHU),
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 50}, {13, 20}, {40, 9}, {75, 10}, {97, 22}, {102, 42}, {104, 56}, {100, 71}
            }, 5, 25, HitType.DENCHU)
    };

    private static final TrajectoryPreset[] RIGHT_ATTACKER_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 52}, {12, 22}, {36, 10}, {72, 10}, {96, 20}, {103, 40}, {99, 64}, {102, 82}, {99, 98}
            }, 5, 27, HitType.ATTACKER),
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 50}, {13, 20}, {40, 9}, {75, 10}, {97, 22}, {102, 46}, {98, 70}, {101, 86}, {98, 98}
            }, 5, 28, HitType.ATTACKER)
    };

    private static final TrajectoryPreset[] RIGHT_OUT_PRESETS = {
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 52}, {12, 22}, {36, 10}, {72, 10}, {96, 20}, {103, 44}, {97, 72}, {88, 96}, {81, 121}
            }, 5, 29, HitType.OUT),
            new TrajectoryPreset(new double[][]{
                    {7, 116}, {7, 50}, {13, 20}, {40, 9}, {75, 10}, {98, 23}, {104, 50}, {95, 76}, {85, 100}, {78, 121}
            }, 5, 30, HitType.OUT)
    };

    private static final class AnimatedBall {
        final TrajectoryPreset preset;
        final double jitterX;
        final double jitterY;
        final double bounceAmp;
        final boolean launchedInNormal;
        int elapsedTicks;
        final PachinkoBall view;

        AnimatedBall(TrajectoryPreset preset, double jitterX, double jitterY, double bounceAmp, boolean launchedInNormal) {
            this.preset = preset;
            this.jitterX = jitterX;
            this.jitterY = jitterY;
            this.bounceAmp = bounceAmp;
            this.launchedInNormal = launchedInNormal;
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

            double x0 = pts[idx][0];
            double y0 = pts[idx][1];
            double x1 = pts[idx + 1][0];
            double y1 = pts[idx + 1][1];

            double x;
            double y;
            if (idx < preset.railEndIndex()) {
                // Smooth acceleration along outer shooter rail
                x = x0 + (x1 - x0) * localT;
                y = y0 + (y1 - y0) * localT;
            } else {
                // Natural gravity-assisted fall with subtle nail-deflection hop arc between waypoints
                double gravT = 0.65 * localT + 0.35 * localT * localT;
                double hop = Math.sin(Math.PI * localT) * bounceAmp;
                double lateralDeflect = Math.sin(Math.PI * localT) * (((idx & 1) == 0 ? 1.0 : -1.0) * 0.9);
                x = x0 + (x1 - x0) * localT + lateralDeflect;
                y = y0 + (y1 - y0) * gravT - hop;
            }

            double jitterWeight = (idx >= preset.railEndIndex()) ? Math.sin(Math.PI * t) : 0.0;
            double nx = x + jitterX * jitterWeight;
            double ny = y + jitterY * jitterWeight;
            view.vx = nx - view.x;
            view.vy = ny - view.y;
            view.x = nx;
            view.y = ny;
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

            // Upper crown (Ten-kugi) at 2x2 ball scale
            list.add(new Nail(50, 11));
            list.add(new Nail(56, 10));
            list.add(new Nail(62, 11));

            // Left shoulder & Yori-kugi (staggered 5-6px spacing around windmill at x=18, y=68)
            double yori = ns.yoriBiasX();
            list.add(new Nail(14, 26));
            list.add(new Nail(20 + yori * 0.4, 30));
            list.add(new Nail(14, 38));
            list.add(new Nail(21 + yori * 0.6, 43));
            list.add(new Nail(14, 50));
            list.add(new Nail(21 + yori * 0.8, 56));
            list.add(new Nail(14, 62));
            // Below windmill (y=68)
            list.add(new Nail(15, 76));
            list.add(new Nail(22 + yori, 79));

            // Michi-kugi (sloped guide rail of 5 nails leading toward Heso)
            for (int i = 0; i < 5; i++) {
                list.add(new Nail(24 + i * 4.5, 89 + i * 2.2));
            }

            // Hakama funnel pair (left & right around Heso)
            double spread = ns.hakamaSpread();
            list.add(new Nail(44 - spread, 98));
            list.add(new Nail(68 + spread, 98));
            list.add(new Nail(46 - spread * 0.5, 104));
            list.add(new Nail(66 + spread * 0.5, 104));

            // Heso Inochi-kugi pair (3.0px..6.5px full gap for 2x2px ball scale)
            double gap = ns.inochiHalfGap();
            list.add(new Nail(56.0 - gap, 102, true));
            list.add(new Nail(56.0 + gap, 102, true));

            // Right lane guide nails (Through -> Denchu -> Attacker)
            list.add(new Nail(98, 28));
            list.add(new Nail(104, 34));
            list.add(new Nail(99, 44));
            list.add(new Nail(104, 52));
            list.add(new Nail(98, 60));
            list.add(new Nail(104, 64));
            list.add(new Nail(98, 82));
            list.add(new Nail(104, 88));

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
        return launchBall(lane, settingId, denchuOpen, attackerOpen, rng, true);
    }

    public boolean launchBall(
            PachinkoState.ShootLane lane,
            int settingId,
            boolean denchuOpen,
            boolean attackerOpen,
            RandomGenerator rng,
            boolean launchedInNormal
    ) {
        if (activeBalls.size() >= MAX_ACTIVE_BALLS) {
            return false;
        }
        TrajectoryPreset preset = choosePreset(lane, settingId, denchuOpen, attackerOpen, rng);
        double jx = (rng.nextDouble() - 0.5) * 1.8;
        double jy = (rng.nextDouble() - 0.5) * 1.2;
        double bounceAmp = 1.2 + rng.nextDouble() * 1.4;
        activeBalls.add(new AnimatedBall(preset, jx, jy, bounceAmp, launchedInNormal));
        return true;
    }

    public List<BallHit> stepTickHits() {
        List<BallHit> hits = new ArrayList<>();
        Iterator<AnimatedBall> it = activeBalls.iterator();
        while (it.hasNext()) {
            AnimatedBall ball = it.next();
            if (ball.step()) {
                hits.add(new BallHit(ball.preset.result(), ball.launchedInNormal));
                it.remove();
            }
        }
        return hits;
    }

    public List<HitType> stepTick() {
        List<BallHit> ballHits = stepTickHits();
        List<HitType> hits = new ArrayList<>(ballHits.size());
        for (BallHit hit : ballHits) {
            hits.add(hit.type());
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
