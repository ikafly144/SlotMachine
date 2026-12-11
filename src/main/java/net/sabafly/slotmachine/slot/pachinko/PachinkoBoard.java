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

    public static final int LCD_LEFT = 28;
    public static final int LCD_RIGHT = 83;
    public static final int LCD_TOP = 28;
    public static final int LCD_BOTTOM = 62;
    public static final double LCD_ROOF_PEAK_X = 56.0;
    public static final double LCD_ROOF_PEAK_Y = 20.0;

    public static final double BALL_RADIUS = 2.0;
    public static final double NAIL_RADIUS = 1.2;
    public static final int MAX_ACTIVE_BALLS = 20;
    private static final int MAX_BALL_AGE_TICKS = 240;
    private static final int SUBSTEPS_PER_TICK = 3;
    private static final double GRAVITY = 0.22;
    private static final double RESTITUTION = 0.62;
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

    public static final PocketRect HESO_POCKET = new PocketRect(49, 78, 14, 7);
    public static final PocketRect DENCHU_POCKET = new PocketRect(88, 56, 14, 7);
    public static final PocketRect ATTACKER_POCKET = new PocketRect(86, 78, 18, 8);

    private static final List<Nail> NAILS = createNails();

    private final List<PachinkoBall> balls = new ArrayList<>();

    private static List<Nail> createNails() {
        List<Nail> list = new ArrayList<>();
        // Left field nail rows (guiding balls toward center Heso)
        double[][] coords = {
                // Upper-left deflection nails
                {21, 24}, {30, 21}, {24, 33}, {18, 41}, {24, 48},
                {19, 56}, {25, 63}, {19, 71}, {27, 74},
                // Lower-left funnel toward Heso
                {34, 68}, {42, 70}, {38, 77}, {46, 76},
                // Center-right guard nails below LCD
                {66, 70}, {74, 68}, {64, 76}, {72, 77},
                // Right lane nails (light scatter so right-shoot hits Denchu & Attacker reliably)
                {88, 28}, {96, 34}, {91, 43}, {99, 48},
                {89, 68}, {97, 71}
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
            case 1 -> 5.4;
            case 2 -> 6.0;
            case 3 -> 6.6;
            case 4 -> 7.5;
            default -> 8.3;
        };
        double jitter = (rng.nextDouble() - 0.5) * 0.24;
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
                    // Low friction along the arch so right-shoot smoothly travels over the top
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

        // LCD obstacle collision (with pitched roof so balls slide off left or right)
        collideLcd(ball, rng);

        // Nail collisions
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
                    // Micro horizontal perturbation prevents vertical deadlocks on top of nails
                    ball.vx += (rng.nextDouble() - 0.5) * 0.28;
                }
            }
        }

        // Pocket hit tests (only when falling / moving through pocket)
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

    private void collideLcd(PachinkoBall ball, RandomGenerator rng) {
        // Pitched roof above LCD: triangle from (LCD_LEFT, LCD_TOP) -> (LCD_ROOF_PEAK_X, LCD_ROOF_PEAK_Y) -> (LCD_RIGHT, LCD_TOP)
        if (ball.x >= LCD_LEFT - BALL_RADIUS && ball.x <= LCD_RIGHT + BALL_RADIUS
                && ball.y >= LCD_ROOF_PEAK_Y - BALL_RADIUS && ball.y <= LCD_TOP + 2) {
            double roofY;
            boolean leftSlope = ball.x < LCD_ROOF_PEAK_X;
            if (leftSlope) {
                double t = Math.max(0.0, Math.min(1.0, (ball.x - LCD_LEFT) / (LCD_ROOF_PEAK_X - LCD_LEFT)));
                roofY = LCD_TOP - t * (LCD_TOP - LCD_ROOF_PEAK_Y);
            } else {
                double t = Math.max(0.0, Math.min(1.0, (ball.x - LCD_ROOF_PEAK_X) / (LCD_RIGHT - LCD_ROOF_PEAK_X)));
                roofY = LCD_ROOF_PEAK_Y + t * (LCD_TOP - LCD_ROOF_PEAK_Y);
            }
            if (ball.y + BALL_RADIUS > roofY && ball.y < LCD_TOP) {
                ball.y = roofY - BALL_RADIUS;
                ball.vy = -Math.abs(ball.vy) * 0.35;
                double slide = leftSlope ? -0.55 : 0.55;
                if (Math.abs(ball.x - LCD_ROOF_PEAK_X) < 1.5) {
                    slide = rng.nextBoolean() ? -0.55 : 0.55;
                }
                ball.vx += slide;
            }
        }

        // Rectangular LCD body
        double closestX = Math.max(LCD_LEFT, Math.min(ball.x, LCD_RIGHT));
        double closestY = Math.max(LCD_TOP, Math.min(ball.y, LCD_BOTTOM));
        double dx = ball.x - closestX;
        double dy = ball.y - closestY;
        double distSq = dx * dx + dy * dy;
        if (distSq < BALL_RADIUS * BALL_RADIUS) {
            if (distSq < 1e-6) {
                // Inside box: push out to nearest side
                double dLeft = Math.abs(ball.x - LCD_LEFT);
                double dRight = Math.abs(LCD_RIGHT - ball.x);
                if (dLeft < dRight) {
                    ball.x = LCD_LEFT - BALL_RADIUS;
                    ball.vx = -Math.abs(ball.vx) * RESTITUTION - 0.3;
                } else {
                    ball.x = LCD_RIGHT + BALL_RADIUS;
                    ball.vx = Math.abs(ball.vx) * RESTITUTION + 0.3;
                }
            } else {
                double dist = Math.sqrt(distSq);
                double nx = dx / dist;
                double ny = dy / dist;
                ball.x = closestX + nx * BALL_RADIUS;
                ball.y = closestY + ny * BALL_RADIUS;
                double vn = ball.vx * nx + ball.vy * ny;
                if (vn < 0) {
                    ball.vx -= (1.0 + RESTITUTION) * vn * nx;
                    ball.vy -= (1.0 + RESTITUTION) * vn * ny;
                }
            }
        }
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
