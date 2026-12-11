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
        for (int i = 0; i < 60; i++) {
            animator.clearBalls();
            PachinkoState.ShootLane lane = (i < 40) ? PachinkoState.ShootLane.LEFT : PachinkoState.ShootLane.CENTER;
            assertTrue(animator.launchBall(lane, false, false, rng));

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
        assertTrue(hesoHits >= 6, "Expected multiple Heso hits, got " + hesoHits);
        assertTrue(outHits >= 10, "Expected realistic Out misses too, got " + outHits);
    }

    @Test
    void rightLaneHitsDenchuDuringStAndAttackerDuringJackpot() {
        PachinkoBallAnimator animator = new PachinkoBallAnimator();
        Random rng = new Random(42);

        int denchuHits = 0;
        for (int i = 0; i < 30; i++) {
            animator.clearBalls();
            assertTrue(animator.launchBall(PachinkoState.ShootLane.RIGHT, true, false, rng));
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
            assertTrue(animator.launchBall(PachinkoState.ShootLane.RIGHT, false, true, rng));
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
            assertTrue(animator.launchBall(PachinkoState.ShootLane.LEFT, false, false, rng));
        }
        assertFalse(animator.launchBall(PachinkoState.ShootLane.LEFT, false, false, rng));
    }
}
