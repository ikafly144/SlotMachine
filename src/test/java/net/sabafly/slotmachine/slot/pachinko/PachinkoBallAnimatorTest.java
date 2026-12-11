package net.sabafly.slotmachine.slot.pachinko;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PachinkoBallAnimatorTest {

    @Test
    void leftAndCenterLanesCompleteCleanlyAndScoreHesoHits() {
        PachinkoBallAnimator animator = new PachinkoBallAnimator();
        Random rng = new Random(12345);

        int hesoHits = 0;
        int outHits = 0;
        for (int i = 0; i < 200; i++) {
            animator.clearBalls();
            PachinkoState.ShootLane lane = (i < 130) ? PachinkoState.ShootLane.LEFT : PachinkoState.ShootLane.CENTER;
            assertTrue(animator.launchBall(lane, 3, false, false, rng));

            boolean completed = false;
            for (int t = 0; t < 50; t++) {
                List<PachinkoBallAnimator.HitType> hits = animator.stepTick();
                if (!hits.isEmpty()) {
                    completed = true;
                    for (PachinkoBallAnimator.HitType h : hits) {
                        if (h == PachinkoBallAnimator.HitType.HESO) hesoHits++;
                        if (h == PachinkoBallAnimator.HitType.OUT) outHits++;
                    }
                    break;
                }
            }
            assertTrue(completed, "Animated ball must complete within 50 ticks on trial " + i);
        }
        assertTrue(hesoHits >= 4, "Expected multiple Heso hits, got " + hesoHits);
        assertTrue(outHits >= 10, "Expected realistic Out misses too, got " + outHits);
    }

    @Test
    void settingsOneThroughSixVisiblyWidenInochiNailsAndIncreaseHesoRate() {
        double prevGap = -1.0;
        for (int setting = 1; setting <= PachinkoSpec.MAX_SETTING; setting++) {
            List<PachinkoBallAnimator.Nail> inochi = PachinkoBallAnimator.nailsForSetting(setting).stream()
                    .filter(PachinkoBallAnimator.Nail::isInochi)
                    .toList();
            assertEquals(2, inochi.size(), "Setting " + setting + " must have exactly 2 Inochi-kugi nails");
            double gap = Math.abs(inochi.get(1).x() - inochi.get(0).x());
            if (prevGap >= 0.0) {
                assertTrue(gap > prevGap, "Inochi-kugi gap must widen monotonically from setting " + (setting - 1) + " to " + setting);
            }
            prevGap = gap;
        }

        int s1Hits = sampleHesoHits(1, 1000, new Random(101));
        int s6Hits = sampleHesoHits(6, 1000, new Random(101));
        assertTrue(s6Hits > s1Hits * 2, "Setting 6 Heso hit count (" + s6Hits + ") should be much higher than Setting 1 (" + s1Hits + ")");
    }

    private static int sampleHesoHits(int settingId, int trials, Random rng) {
        PachinkoBallAnimator animator = new PachinkoBallAnimator();
        int hesoHits = 0;
        for (int i = 0; i < trials; i++) {
            animator.clearBalls();
            assertTrue(animator.launchBall(PachinkoState.ShootLane.LEFT, settingId, false, false, rng));
            for (int t = 0; t < 50; t++) {
                for (PachinkoBallAnimator.HitType h : animator.stepTick()) {
                    if (h == PachinkoBallAnimator.HitType.HESO) hesoHits++;
                }
            }
        }
        return hesoHits;
    }

    @Test
    void rightLaneHitsDenchuDuringStAndAttackerDuringJackpot() {
        PachinkoBallAnimator animator = new PachinkoBallAnimator();
        Random rng = new Random(42);

        int denchuHits = 0;
        for (int i = 0; i < 30; i++) {
            animator.clearBalls();
            assertTrue(animator.launchBall(PachinkoState.ShootLane.RIGHT, 3, true, false, rng));
            for (int t = 0; t < 50; t++) {
                for (PachinkoBallAnimator.HitType h : animator.stepTick()) {
                    if (h == PachinkoBallAnimator.HitType.DENCHU) denchuHits++;
                }
            }
        }
        assertTrue(denchuHits >= 10, "Right-shoot during ST should hit Denchu frequently, got " + denchuHits);

        int attackerHits = 0;
        for (int i = 0; i < 30; i++) {
            animator.clearBalls();
            assertTrue(animator.launchBall(PachinkoState.ShootLane.RIGHT, 3, false, true, rng));
            for (int t = 0; t < 50; t++) {
                for (PachinkoBallAnimator.HitType h : animator.stepTick()) {
                    if (h == PachinkoBallAnimator.HitType.ATTACKER) attackerHits++;
                }
            }
        }
        assertTrue(attackerHits >= 15, "Right-shoot during jackpot should hit Attacker frequently, got " + attackerHits);
    }

    @Test
    void activeBallCountRespectsCap() {
        PachinkoBallAnimator animator = new PachinkoBallAnimator();
        Random rng = new Random(1);
        for (int i = 0; i < PachinkoBallAnimator.MAX_ACTIVE_BALLS; i++) {
            assertTrue(animator.launchBall(PachinkoState.ShootLane.LEFT, 3, false, false, rng));
        }
        assertFalse(animator.launchBall(PachinkoState.ShootLane.LEFT, 3, false, false, rng));
    }
}
