package net.sabafly.slotmachine.slot.pachinko;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.random.RandomGenerator;

public class PachinkoBoard {
    public static final int FIELD_LEFT = 5;
    public static final int FIELD_RIGHT = 107;
    public static final int FIELD_TOP = 4;
    public static final int FIELD_BOTTOM = 100;

    public static final double ARCH_CENTER_X = 56.0;
    public static final double ARCH_CENTER_Y = 55.0;
    public static final double ARCH_RADIUS = 51.0;

    public static final double SHOOTER_X = 8.0;
    public static final double SHOOTER_Y = 88.0;
    public static final double SHOOTER_WALL_X = 13.0;
    public static final double SHOOTER_WALL_TOP_Y = 46.0;

    public static final double BALL_RADIUS = 1.6;
    public static final double NAIL_RADIUS = 1.1;
    public static final int MAX_ACTIVE_BALLS = 20;
    private static final int MAX_BALL_AGE_TICKS = 220;
    private static final int SUBSTEPS_PER_TICK = 3;
    private static final double GRAVITY = 0.22;
    private static final double RESTITUTION = 0.58;
    private static final double MAX_SPEED = 9.0;

    public record Nail(double x, double y) {
    }

    public record PocketRect(double x, double y, double width, double height) {
        public boolean contains(double px, double py) {
            return px >= x && px <= x + width && py >= y && py <= y + height;
        }
    }

    public enum HitType {
        HESO,
        DENCHU,
        ATTACKER,
        OUT
    }

    // Modern full-LCD front-glass layout: no solid LCD box blocking Heso
    public static final PocketRect HESO_POCKET = new PocketRect(47, 84, 18, 8);
    public static final PocketRect DENCHU_POCKET = new PocketRect(90, 56, 15, 8);
    public static final PocketRect ATTACKER_POCKET = new PocketRect(88, 78, 17, 9);

    private static final List<Nail> NAILS = createNails();

    private final List<PachinkoBall> balls = new ArrayList<>();

    private static List<Nail> createNails() {
        List<Nail> list = new ArrayList<>();
        // Light modern nail array: leaves center LCD unobstructed while gently guiding
        // left-shoot balls toward the Heso funnel and right-shoot balls down the right lane
        double[][] coords = {
                // Left-side guiding slope (steers left-shoot balls diagonally toward center Heso)
                {19, 34}, {26, 44}, {18, 52}, {33, 55},
                {24, 62}, {39, 66}, {31, 72}, {44, 77},
                // Heso entry guard pair (hakama)
                {46, 82}, {66, 82},
                // Right-side light scatter nails
                {69, 76}, {76, 68},
                {92, 34}, {99, 44}, {93, 69}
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
        return Collections.unmodifiableList(balls);
    }

    public int activeBallCount() {
        return balls.size();
    }

    public void clearBalls() {
        balls.clear();
    }

    public boolean launchBall(int handlePower, RandomGenerator rng) {
        if (balls.size() >= MAX_ACTIVE_BALLS) {
            return false;
        }
        int clamped = Math.max(1, Math.min(5, handlePower));
        double baseSpeed = switch (clamped) {
            case 1 -> 5.5;
            case 2 -> 6.2;
            case 3 -> 6.8;
            case 4 -> 7.6;
            default -> 8.3;
        };
        double jitter = (rng.nextDouble() - 0.5) * 0.28;
        double vy = -(baseSpeed + jitter);
        double vx = (rng.nextDouble() - 0.5) * 0.08;
        balls.add(new PachinkoBall(SHOOTER_X, SHOOTER_Y, vx, vy));
        return true;
    }

    public List<HitType> stepTick(boolean denchuOpen, boolean attackerOpen, RandomGenerator rng) {
        List<HitType> hits = new ArrayList<>();
        Iterator<PachinkoBall> it = balls.iterator();
        while (it.hasNext()) {
            PachinkoBall ball = it.next();
            ball.ageTicks++;
            HitType hit = null;
            for (int s = 0; s < SUBSTEPS_PER_TICK; s++) {
                hit = stepSubstep(ball, denchuOpen, attackerOpen, rng);
                if (hit != null) {
                    break;
                }
            }
            if (hit == null && ball.ageTicks >= MAX_BALL_AGE_TICKS) {
                hit = HitType.OUT;
            }
            if (hit != null) {
                hits.add(hit);
                it.remove();
            }
        }
        return hits;
    }

    private HitType stepSubstep(PachinkoBall ball, boolean denchuOpen, boolean attackerOpen, RandomGenerator rng) {
        ball.vy += GRAVITY;
        clampSpeed(ball);
        ball.x += ball.vx;
        ball.y += ball.vy;

        // Outer top circular arch collision (y < ARCH_CENTER_Y)
        if (ball.y < ARCH_CENTER_Y) {
            double dx = ball.x - ARCH_CENTER_X;
            double dy = ball.y - ARCH_CENTER_Y;
            double dist = Math.hypot(dx, dy);
            double maxDist = ARCH_RADIUS - BALL_RADIUS;
            if (dist > maxDist && dist > 1e-6) {
                double nx = dx / dist;
                double ny = dy / dist;
                ball.x = ARCH_CENTER_X + nx * maxDist;
                ball.y = ARCH_CENTER_Y + ny * maxDist;
                double vn = ball.vx * nx + ball.vy * ny;
                if (vn > 0) {
                    ball.vx -= 1.15 * vn * nx;
                    ball.vy -= 1.15 * vn * ny;
                    ball.vx *= 0.992;
                    ball.vy *= 0.992;
                }
            }
        } else {
            // Left and right vertical side walls below arch center
            if (ball.x - BALL_RADIUS < FIELD_LEFT) {
                ball.x = FIELD_LEFT + BALL_RADIUS;
                ball.vx = Math.abs(ball.vx) * RESTITUTION;
            } else if (ball.x + BALL_RADIUS > FIELD_RIGHT) {
                ball.x = FIELD_RIGHT - BALL_RADIUS;
                ball.vx = -Math.abs(ball.vx) * RESTITUTION;
            }
        }

        // Shooter inner guide wall (keeps launching ball in left rail until y < SHOOTER_WALL_TOP_Y)
        if (ball.y >= SHOOTER_WALL_TOP_Y && ball.y <= SHOOTER_Y + 4) {
            double distFromWall = ball.x - SHOOTER_WALL_X;
            if (Math.abs(distFromWall) < BALL_RADIUS) {
                if (distFromWall < 0) {
                    ball.x = SHOOTER_WALL_X - BALL_RADIUS;
                    if (ball.vx > 0) ball.vx = -ball.vx * 0.4;
                } else {
                    ball.x = SHOOTER_WALL_X + BALL_RADIUS;
                    if (ball.vx < 0) ball.vx = -ball.vx * RESTITUTION;
                }
            }
        }

        // Nail collisions (light bounce with subtle funnel bias on left side)
        double minDist = BALL_RADIUS + NAIL_RADIUS;
        for (Nail nail : NAILS) {
            double dx = ball.x - nail.x();
            double dy = ball.y - nail.y();
            double distSq = dx * dx + dy * dy;
            if (distSq < minDist * minDist) {
                double dist = Math.sqrt(distSq);
                double nx;
                double ny;
                if (dist < 1e-5) {
                    nx = rng.nextBoolean() ? 1.0 : -1.0;
                    ny = -0.2;
                } else {
                    nx = dx / dist;
                    ny = dy / dist;
                }
                ball.x = nail.x() + nx * minDist;
                ball.y = nail.y() + ny * minDist;
                double vn = ball.vx * nx + ball.vy * ny;
                if (vn < 0) {
                    ball.vx -= (1.0 + RESTITUTION) * vn * nx;
                    ball.vy -= (1.0 + RESTITUTION) * vn * ny;
                    ball.vx += (rng.nextDouble() - 0.5) * 0.25;
                    // Gentle inward slope on left guiding nails toward center Heso
                    if (nail.x() < 45.0 && nail.y() >= 30.0) {
                        ball.vx += 0.22;
                    }
                }
            }
        }

        // Pocket hit tests
        if (HESO_POCKET.contains(ball.x, ball.y)) {
            return HitType.HESO;
        }
        if (denchuOpen && DENCHU_POCKET.contains(ball.x, ball.y)) {
            return HitType.DENCHU;
        }
        if (attackerOpen && ATTACKER_POCKET.contains(ball.x, ball.y)) {
            return HitType.ATTACKER;
        }
        if (ball.y >= FIELD_BOTTOM - BALL_RADIUS) {
            return HitType.OUT;
        }
        return null;
    }

    private void clampSpeed(PachinkoBall ball) {
        double speed = Math.hypot(ball.vx, ball.vy);
        if (speed > MAX_SPEED) {
            double scale = MAX_SPEED / speed;
            ball.vx *= scale;
            ball.vy *= scale;
        }
    }
}
