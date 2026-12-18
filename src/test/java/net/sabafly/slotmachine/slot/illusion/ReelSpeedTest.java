// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ReelSpeedTest {

    @Test
    void reelCompletesOneRevolutionIn750MsAt80Rpm() {
        Reel reel = new Reel(WheelSet.ILLUSION.getPatterns(ReelPosition.LEFT), ReelPosition.LEFT, 3);
        reel.start();

        // 40 FPS (25ms/frame) * 30 frames = 750ms = 1 full revolution (21 symbols) at 80 RPM
        double symbolsPer25Ms = 25.0 * (IllusionEngine.REEL_RPM * reel.getLength()) / 60_000.0;
        assertEquals(0.7, symbolsPer25Ms, 1e-9);

        for (int frame = 0; frame < 30; frame++) {
            reel.advance(symbolsPer25Ms);
            assertTrue(reel.getFraction() >= 0.0 && reel.getFraction() < 1.0);
        }

        assertEquals(3, reel.getCount());
        assertEquals(0.0, reel.getFraction(), 1e-6);

        reel.advance(0.45);
        assertEquals(0.45, reel.getFraction(), 1e-6);

        reel.stop(2);
        assertTrue(reel.isStopped());
        assertEquals(5, reel.getCount());
        assertEquals(0.0, reel.getFraction(), 1e-9);
    }

    @Test
    void illusionEngineRequestsHighFrameRateOnlyWhileSpinningAndAdvancesAt80Rpm() {
        IllusionEngine engine = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 1);
        engine.addPayout(10);
        // Move payout into credit
        for (int i = 0; i < 30; i++) {
            engine.processPayoutTick(i * 3L);
        }

        assertFalse(engine.needsHighFrameRate());

        long startMs = 10_000L;
        int initialLeft = engine.getReel(ReelPosition.LEFT).getCount();
        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(new Random(42L), startMs));
        assertTrue(engine.needsHighFrameRate());

        // Advance 30 frames of 25ms (750ms total = 1 full revolution at 80 RPM)
        long t = startMs;
        for (int i = 0; i < 30; i++) {
            t += 25L;
            assertTrue(engine.advanceReels(t));
        }
        assertEquals(initialLeft, engine.getReel(ReelPosition.LEFT).getCount());

        // Stop reels one by one; high FPS stays enabled until the final reel stops
        engine.stopReel(ReelPosition.LEFT, t);
        assertTrue(engine.needsHighFrameRate());
        engine.stopReel(ReelPosition.CENTER, t);
        assertTrue(engine.needsHighFrameRate());
        engine.stopReel(ReelPosition.RIGHT, t);
        assertFalse(engine.needsHighFrameRate());
    }

    @Test
    void advanceReelsClampsLargeTimeJumps() {
        IllusionEngine engine = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 1);
        engine.addPayout(10);
        for (int i = 0; i < 30; i++) {
            engine.processPayoutTick(i * 3L);
        }

        long startMs = 5_000L;
        int initialLeft = engine.getReel(ReelPosition.LEFT).getCount();
        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(new Random(1L), startMs));

        // 10 second pause should be clamped to 200ms = 5.6 symbols (5 whole steps, 0.6 fraction)
        assertTrue(engine.advanceReels(startMs + 10_000L));
        Reel left = engine.getReel(ReelPosition.LEFT);
        assertEquals((initialLeft + 5) % left.getLength(), left.getCount());
        assertEquals(0.6, left.getFraction(), 1e-6);
    }
}
