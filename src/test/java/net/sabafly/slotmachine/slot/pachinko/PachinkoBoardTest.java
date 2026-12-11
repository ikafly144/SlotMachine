package net.sabafly.slotmachine.slot.pachinko;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PachinkoBoardTest {

    @Test
    void leftShootEntersHesoRepeatedlyWithoutObstruction() {
        PachinkoBoard board = new PachinkoBoard();
        Random rng = new Random(12345);

        int hesoHits = 0;
        for (int trial = 0; trial < 50; trial++) {
            board.clearBalls();
            assertTrue(board.launchBall(2, rng));

            boolean exited = false;
            for (int t = 0; t < 250; t++) {
                List<PachinkoBoard.HitType> hits = board.stepTick(false, false, rng);
                if (!hits.isEmpty()) {
                    exited = true;
                    for (PachinkoBoard.HitType h : hits) {
                        if (h == PachinkoBoard.HitType.HESO) {
                            hesoHits++;
                        }
                    }
                    break;
                }
            }
            assertTrue(exited, "Ball must exit via pocket or out without getting stuck on trial " + trial);
        }
        assertTrue(hesoHits >= 3, "Unobstructed left-shoot (power 2) should land in Heso reliably, got " + hesoHits + "/50");
    }

    @Test
    void rightShootTraversesTopArchIntoRightLaneAndCanHitRightPockets() {
        PachinkoBoard board = new PachinkoBoard();
        Random rng = new Random(42);

        int rightLaneEntries = 0;
        int rightPocketHits = 0;
        for (int trial = 0; trial < 30; trial++) {
            board.clearBalls();
            assertTrue(board.launchBall(5, rng));
            boolean reachedRight = false;
            boolean exited = false;
            for (int t = 0; t < 250; t++) {
                for (PachinkoBall b : board.getBalls()) {
                    if (b.x >= 84.0) {
                        reachedRight = true;
                    }
                }
                List<PachinkoBoard.HitType> hits = board.stepTick(true, true, rng);
                if (!hits.isEmpty()) {
                    exited = true;
                    for (PachinkoBoard.HitType h : hits) {
                        if (h == PachinkoBoard.HitType.DENCHU || h == PachinkoBoard.HitType.ATTACKER) {
                            rightPocketHits++;
                        }
                    }
                    break;
                }
            }
            assertTrue(exited, "Ball must exit cleanly on trial " + trial);
            if (reachedRight) {
                rightLaneEntries++;
            }
        }
        assertTrue(rightLaneEntries >= 20, "Right-shoot (power 5) should reach right lane, got " + rightLaneEntries);
        assertTrue(rightPocketHits > 0, "Right-shoot should hit Denchu or Attacker when open");
    }

    @Test
    void activeBallCountRespectsCap() {
        PachinkoBoard board = new PachinkoBoard();
        Random rng = new Random(1);
        for (int i = 0; i < PachinkoBoard.MAX_ACTIVE_BALLS; i++) {
            assertTrue(board.launchBall(2, rng));
        }
        assertFalse(board.launchBall(2, rng));
    }
}
