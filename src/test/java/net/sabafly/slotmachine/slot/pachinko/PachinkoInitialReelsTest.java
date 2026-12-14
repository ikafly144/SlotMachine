// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import net.sabafly.slotmachine.slot.SlotStats;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PachinkoInitialReelsTest {

    @Test
    void pickRandomNonWinIndicesNeverFormsFiveLineWinAndAllowsReach() {
        Random rng = new Random(12345L);
        Set<String> seen = new HashSet<>();
        boolean sawReach = false;

        for (int i = 0; i < 500; i++) {
            int[] idx = PachinkoStaging.pickRandomNonWinIndices(rng);
            assertEquals(3, idx.length);
            for (int v : idx) {
                assertTrue(v >= 0 && v < 9);
            }
            assertFalse(PachinkoStaging.hasAnyFiveLineWin(idx[0], idx[1], idx[2]),
                    "Should never form a 5-line 3-in-a-row win: " + Arrays.toString(idx));
            if (PachinkoStaging.hasAnyFiveLineReach(idx[0], idx[2])) {
                sawReach = true;
            }
            seen.add(Arrays.toString(idx));
        }

        assertTrue(seen.size() > 50, "Expected diverse random initial arrangements");
        assertTrue(sawReach, "Expected 2-of-a-kind reach arrangements to remain allowed");
    }

    @Test
    void newStateFromNullJsonRandomizesWithoutWinAndPreservesSavedJson() {
        PachinkoState fresh = PachinkoState.fromState(0, 0, 0, 0, null);
        assertFalse(PachinkoStaging.hasAnyFiveLineWin(
                fresh.targetIndices[0], fresh.targetIndices[1], fresh.targetIndices[2]
        ));
        for (int col = 0; col < 3; col++) {
            assertEquals(PachinkoStaging.digitAt(col, fresh.targetIndices[col]), fresh.displayDigits[col]);
            assertEquals(fresh.targetIndices[col], fresh.reelOffset[col], 1e-9);
            assertTrue(fresh.reelStopped[col]);
            assertFalse(fresh.reelStopping[col]);
        }

        // Saved stateJson must restore its exact saved indices without re-randomizing
        PachinkoState saved = new PachinkoState();
        saved.applyStoppedReelIndices(new int[]{1, 4, 2});
        String json = saved.toStateJson();

        PachinkoState restored = PachinkoState.fromState(0, 0, 0, 0, json);
        assertArrayEquals(new int[]{1, 4, 2}, restored.targetIndices);
        assertArrayEquals(saved.displayDigits, restored.displayDigits);
    }

    @Test
    void resetRamRandomizesReelsWithoutFiveLineWin() {
        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 1, new PachinkoState(), new SlotStats(), () -> 5
        );

        for (int i = 0; i < 30; i++) {
            engine.resetRam();
            PachinkoState snap = engine.getStateSnapshot();
            assertFalse(PachinkoStaging.hasAnyFiveLineWin(
                    snap.targetIndices[0], snap.targetIndices[1], snap.targetIndices[2]
            ));
            for (int col = 0; col < 3; col++) {
                assertEquals(PachinkoStaging.digitAt(col, snap.targetIndices[col]), snap.displayDigits[col]);
                assertEquals(snap.targetIndices[col], snap.reelOffset[col], 1e-9);
                assertTrue(snap.reelStopped[col]);
            }
        }
    }
}
