// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class IllusionBetAndOmenTest {

    private static RandomGenerator constantRng(int value) {
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                return value;
            }

            @Override
            public int nextInt(int bound) {
                return Math.floorMod(value, bound);
            }
        };
    }

    @Test
    void payLineActiveLinesFollowRealIllusionBetRules() {
        assertEquals(List.of(PayLine.CENTER), PayLine.activeLinesForBet(1));
        assertEquals(List.of(PayLine.TOP, PayLine.CENTER, PayLine.BOTTOM), PayLine.activeLinesForBet(2));
        assertEquals(List.of(PayLine.values()), PayLine.activeLinesForBet(3));
    }

    @Test
    void oneBetBonusAlignmentOnlyMatchesCenterLine() {
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 5;
        ram.estOutcome = new SpinOutcome(Flag.F_BB, false, false);
        ram.bonusAnnounced = true;
        // Position all 3 reels so SEVEN is within 4-frame slip of row 1 (CENTER):
        // LEFT SEVEN=9 (count=8 -> row 1), CENTER SEVEN=19 (count=18 -> row 1), RIGHT SEVEN=19 (count=18 -> row 1)
        ram.savedReelIndices = new int[]{6, 16, 16};
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betOne());
        assertEquals(1, engine.getCurrentBet());
        // Roll that produces miss for small role so held F_BB is active
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(constantRng(65535), 10_000L));
        assertEquals(1, engine.getActiveSpinBet());

        engine.stopReel(ReelPosition.LEFT, 10_050L);
        engine.stopReel(ReelPosition.CENTER, 10_100L);
        IllusionEngine.StopResult result = engine.stopReel(ReelPosition.RIGHT, 10_150L);

        assertTrue(result.allStopped());
        assertEquals(Flag.F_BB, result.matchedFlag());
        assertTrue(result.bonusStarted());
        assertEquals(PayLine.CENTER, engine.getHighlightLine());
    }

    @Test
    void replayPreservesActiveBetAndLightsReplayIndicatorWithoutRefundingOnCashout() {
        Setting setting1 = SettingSet.ILLUSION.get(1);
        int replayRoll = setting1.big() + setting1.reg() + setting1.bigCherry() + setting1.regCherry()
                + setting1.cherry() + setting1.bell() + setting1.grape() + 10;

        IllusionRamData ram = new IllusionRamData();
        ram.coin = 10;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(7, engine.getCredit());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(constantRng(replayRoll), 10_000L));
        engine.stopReel(ReelPosition.LEFT, 10_050L);
        engine.stopReel(ReelPosition.CENTER, 10_100L);
        IllusionEngine.StopResult result = engine.stopReel(ReelPosition.RIGHT, 10_150L);

        assertEquals(Flag.F_REPLAY, result.matchedFlag());
        assertTrue(engine.isReplayLit());
        assertEquals(3, engine.getCurrentBet());
        assertEquals(3, engine.getDisplayBet());
        // Cannot bet manually while replay is lit
        assertEquals(IllusionEngine.BetResult.BUSY, engine.betOne());
        assertEquals(IllusionEngine.BetResult.BUSY, engine.betMax());

        // Cashing out during replay must NOT refund free replay bet
        CashoutResult cashout = engine.tryCashOut();
        assertNotNull(cashout);
        assertEquals(7, cashout.coins());

        // Restore and spin directly using replay without needing coins
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(constantRng(65535), 20_000L));
        assertFalse(engine.isReplayLit());
        assertEquals(3, engine.getActiveSpinBet());
    }

    @Test
    void cashOutRefundsUnspunManualBet() {
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 10;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betOne());
        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betOne());
        assertEquals(8, engine.getCredit());
        assertEquals(2, engine.getCurrentBet());

        CashoutResult cashout = engine.tryCashOut();
        assertNotNull(cashout);
        assertEquals(10, cashout.coins());
        assertEquals(0, engine.getCurrentBet());
    }

    @Test
    void cherryBonusOverlapPullsBarOrSevenOnRightWhileStandaloneCherryAvoidsThem() {
        Setting setting1 = SettingSet.ILLUSION.get(1);
        int bigCherryRoll = setting1.big() + setting1.reg() + 1;
        int standaloneCherryRoll = setting1.big() + setting1.reg() + setting1.bigCherry() + setting1.regCherry() + 1;

        // RIGHT reel has BAR at 18, SEVEN at 19. Start RIGHT at index 16 so BAR/SEVEN is within 4-frame slip
        // AND indices 14..16 also allow kicking them out.
        IllusionRamData bonusRam = new IllusionRamData();
        bonusRam.coin = 10;
        bonusRam.savedReelIndices = new int[]{4, 0, 15};
        IllusionEngine bonusEngine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, bonusRam, new SlotStats());
        assertEquals(IllusionEngine.BetResult.ACCEPTED, bonusEngine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, bonusEngine.start(constantRng(bigCherryRoll), 10_000L));
        bonusEngine.stopReel(ReelPosition.LEFT, 10_050L);
        bonusEngine.stopReel(ReelPosition.CENTER, 10_100L);
        bonusEngine.stopReel(ReelPosition.RIGHT, 10_150L);

        Reel bonusRight = bonusEngine.getReel(ReelPosition.RIGHT);
        boolean hasBarOrSevenOnOverlap = hasBarOrSevenInWindow(bonusRight);
        assertTrue(hasBarOrSevenOnOverlap, "Cherry + bonus overlap should pull BAR or SEVEN onto RIGHT reel");

        // Standalone cherry from the exact same starting reel indices should avoid BAR and SEVEN on RIGHT
        IllusionRamData cherryRam = new IllusionRamData();
        cherryRam.coin = 10;
        cherryRam.savedReelIndices = new int[]{4, 0, 15};
        IllusionEngine cherryEngine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, cherryRam, new SlotStats());
        assertEquals(IllusionEngine.BetResult.ACCEPTED, cherryEngine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, cherryEngine.start(constantRng(standaloneCherryRoll), 10_000L));
        cherryEngine.stopReel(ReelPosition.LEFT, 10_050L);
        cherryEngine.stopReel(ReelPosition.CENTER, 10_100L);
        cherryEngine.stopReel(ReelPosition.RIGHT, 10_150L);

        Reel cherryRight = cherryEngine.getReel(ReelPosition.RIGHT);
        assertFalse(hasBarOrSevenInWindow(cherryRight), "Standalone cherry should kick BAR and SEVEN off RIGHT reel");
    }

    private static boolean hasBarOrSevenInWindow(Reel reel) {
        for (int row = 0; row < 3; row++) {
            WheelPattern p = reel.getPattern(row);
            if (p == WheelPattern.BAR || p == WheelPattern.SEVEN) {
                return true;
            }
        }
        return false;
    }

    @Test
    void boundStopOscillatesAndRequestsHighFrameRateOnBonusSpin() {
        // Unit test Reel bound oscillation curve directly
        Reel reel = new Reel(WheelSet.ILLUSION.getPatterns(ReelPosition.LEFT), ReelPosition.LEFT, 0);
        long t0 = 50_000L;
        reel.triggerBound(t0);
        assertTrue(reel.isBounding(t0));
        assertEquals(3, reel.getBoundPixelOffset(t0));
        assertEquals(-2, reel.getBoundPixelOffset(t0 + 80L));
        assertEquals(1, reel.getBoundPixelOffset(t0 + 140L));
        assertEquals(-1, reel.getBoundPixelOffset(t0 + 200L));
        assertFalse(reel.isBounding(t0 + Reel.BOUND_DURATION_MS));
        assertEquals(0, reel.getBoundPixelOffset(t0 + Reel.BOUND_DURATION_MS));

        // Engine triggers bound-stop on bonus-established spin when RNG rolls 0
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 10;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 6, ram, new SlotStats());
        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());

        // constantRng(0): Flag.generate hits F_BB (roll=0), earlyAnnounce=true (0%4==0),
        // effectRoll=0 (SILENT), bound trigger=0 (0%4==0), boundTargetReel=LEFT (0%3==0).
        long now = System.currentTimeMillis();
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(constantRng(0), now));
        IllusionEngine.StopResult leftResult = engine.stopReel(ReelPosition.LEFT, now);
        assertTrue(leftResult.boundStopped());
        assertTrue(engine.getReel(ReelPosition.LEFT).isBounding(now));

        engine.stopReel(ReelPosition.CENTER, now);
        engine.stopReel(ReelPosition.RIGHT, now);
        assertEquals(SlotStatus.IDLE, engine.getStatus());
        // Even though all reels stopped, LEFT is still bounding so high frame rate stays active
        assertTrue(engine.needsHighFrameRate());
    }

    @Test
    void betButtonsHitTestCleanlyWithoutOverlap() {
        assertEquals(IllusionScreenRenderer.ButtonAction.BET_1, IllusionScreenRenderer.hitTest(106, 70));
        assertEquals(IllusionScreenRenderer.ButtonAction.MAX_BET, IllusionScreenRenderer.hitTest(118, 70));
        assertEquals(IllusionScreenRenderer.ButtonAction.STOP_RIGHT, IllusionScreenRenderer.hitTest(99, 70));
        assertEquals(IllusionScreenRenderer.ButtonAction.LEND_COINS, IllusionScreenRenderer.hitTest(118, 58));
    }
}
