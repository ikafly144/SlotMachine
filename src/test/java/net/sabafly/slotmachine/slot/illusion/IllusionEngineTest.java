// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;

import org.junit.jupiter.api.Test;

import java.util.List;

import java.util.Random;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class IllusionEngineTest {

    @Test
    void startRequiresManualBetUnlessReplay() {
        IllusionEngine engine = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 1);
        assertEquals(IllusionEngine.StartResult.NO_BET, engine.start(new Random(42)));
        assertEquals(IllusionEngine.BetResult.INSUFFICIENT_COINS, engine.betMax());

        engine.addPayout(3);
        for (int t = 0; t <= 6; t += 3) {
            assertTrue(engine.processPayoutTick(t));
        }
        assertEquals(3, engine.getRamSnapshot().coin);
        assertEquals(IllusionEngine.StartResult.NO_BET, engine.start(new Random(42)));

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(0, engine.getRamSnapshot().coin);
        assertEquals(3, engine.getCurrentBet());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(new Random(42)));
        assertEquals(0, engine.getCurrentBet());
        assertEquals(3, engine.getActiveSpinBet());
        assertEquals(SlotStatus.PLAYING, engine.getStatus());
    }

    @Test
    void startInBonusModeRequiresTwoCoins() {
        IllusionRamData ram = new IllusionRamData();
        ram.bonusFlag = Flag.F_BB;
        ram.coin = 2;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betOne());
        assertEquals(1, engine.getCurrentBet());
        assertEquals(IllusionEngine.StartResult.NO_BET, engine.start(new Random(42)));

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betOne());
        assertEquals(2, engine.getCurrentBet());
        assertEquals(IllusionEngine.BetResult.ALREADY_MAX, engine.betOne());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(new Random(42)));
        assertEquals(0, engine.getRamSnapshot().coin);
        assertEquals(2, engine.getActiveSpinBet());
        assertEquals(SlotStatus.PLAYING, engine.getStatus());
    }

    @Test
    void startInReplayModeDeductsZeroCoinsAndClearsReplayFlag() {
        IllusionRamData ram = new IllusionRamData();
        ram.replay = true;
        ram.currentBet = 3;
        ram.coin = 2;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(new Random(42)));
        assertEquals(2, engine.getRamSnapshot().coin);
        assertFalse(engine.getRamSnapshot().replay);
        assertEquals(SlotStatus.PLAYING, engine.getStatus());
    }

    @Test
    void waitReservationStartsAutomaticallyAfter4100Ms() {
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 10;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(new Random(1), 10_000L));
        engine.stopReel(ReelPosition.LEFT);
        engine.stopReel(ReelPosition.CENTER);
        engine.stopReel(ReelPosition.RIGHT);

        // Bet for next spin, then pull lever within 4.1s -> queued in WAITING
        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(4, engine.getRamSnapshot().coin);
        assertEquals(3, engine.getCurrentBet());
        assertEquals(IllusionEngine.StartResult.WAITING, engine.start(new Random(1), 12_000L));
        assertEquals(SlotStatus.WAITING, engine.getStatus());

        // Still within 4.1s
        assertEquals(IllusionEngine.StartResult.WAITING, engine.processWaitTick(new Random(1), 14_099L));
        assertEquals(SlotStatus.WAITING, engine.getStatus());

        // At 4100ms elapsed -> starts spin and consumes currentBet
        assertEquals(IllusionEngine.StartResult.STARTED, engine.processWaitTick(new Random(1), 14_100L));
        assertEquals(SlotStatus.PLAYING, engine.getStatus());
        assertEquals(0, engine.getCurrentBet());
        assertEquals(4, engine.getRamSnapshot().coin);
    }

    @Test
    void creditCapsAt50OverflowGoesToTrayAndAutoRefillsOnBet() {
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 49;
        ram.payOut = 5;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        for (int t = 0; t < 15; t += 3) {
            assertTrue(engine.processPayoutTick(t));
        }
        assertEquals(50, engine.getRamSnapshot().coin);
        assertEquals(4, engine.getRamSnapshot().tray);

        // Cash out combines credit + tray
        CashoutResult cashout = engine.tryCashOut();
        assertNotNull(cashout);
        assertEquals(54, cashout.coins());
        assertEquals(50, cashout.creditCoins());
        assertEquals(4, cashout.trayCoins());
        assertEquals(0, engine.getRamSnapshot().coin);
        assertEquals(0, engine.getRamSnapshot().tray);

        // Restore preserves credit/tray split
        engine.restoreCashedOutCoins(cashout.creditCoins(), cashout.trayCoins());
        assertEquals(50, engine.getRamSnapshot().coin);
        assertEquals(4, engine.getRamSnapshot().tray);

        // Auto-refill from tray when credit < 3 during BET
        IllusionRamData lowCreditRam = new IllusionRamData();
        lowCreditRam.coin = 1;
        lowCreditRam.tray = 10;
        IllusionEngine lowEngine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, lowCreditRam, new SlotStats());
        assertEquals(IllusionEngine.BetResult.ACCEPTED, lowEngine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, lowEngine.start(new Random(42)));
        assertEquals(8, lowEngine.getRamSnapshot().coin);
        assertEquals(0, lowEngine.getRamSnapshot().tray);
    }

    @Test
    void smallRoleIsDrawnWhileBonusFlagIsHeldWithoutClearingBonus() {
        Setting setting1 = SettingSet.ILLUSION.get(1);
        int grapeRoll = setting1.big() + setting1.reg() + setting1.bigCherry() + setting1.regCherry()
                + setting1.cherry() + setting1.bell() + 10;
        RandomGenerator fixedGrapeRng = new RandomGenerator() {
            @Override
            public long nextLong() { return 0L; }
            @Override
            public int nextInt(int bound) { return grapeRoll; }
        };

        IllusionRamData ram = new IllusionRamData();
        ram.coin = 10;
        ram.estOutcome = new SpinOutcome(Flag.F_BB, false, false);
        ram.bonusAnnounced = true;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(fixedGrapeRng));
        engine.stopReel(ReelPosition.LEFT);
        engine.stopReel(ReelPosition.CENTER);
        IllusionEngine.StopResult result = engine.stopReel(ReelPosition.RIGHT);

        assertTrue(result.allStopped());
        assertEquals(Flag.F_GRAPE, result.matchedFlag());
        assertFalse(result.bonusStarted());
        assertEquals(Flag.F_GRAPE.getCoin(), engine.getRamSnapshot().payOut);
        assertNotNull(engine.getRamSnapshot().estOutcome);
        assertEquals(Flag.F_BB, engine.getRamSnapshot().estOutcome.flag());
        assertTrue(engine.isBonusAnnounced());
    }

    @Test
    void bonusPayoutEndsAt294CoinsForBigBonusAnd112ForRegular() {
        IllusionRamData ram = new IllusionRamData();
        ram.bonusFlag = Flag.F_BB;
        ram.bonusCoinCount = 292;
        ram.payOut = 3;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertTrue(engine.processPayoutTick(0));
        assertTrue(engine.isBonusNow());
        assertEquals(293, engine.getRamSnapshot().bonusCoinCount);

        assertTrue(engine.processPayoutTick(3));
        assertFalse(engine.isBonusNow());
        assertEquals(0, engine.getRamSnapshot().bonusCoinCount);
        assertEquals(1, engine.getRamSnapshot().payOut);
        assertEquals(2, engine.getRamSnapshot().coin);

        // Regular bonus ends at 112 payout coins (8G x 14, net +96)
        IllusionRamData regRam = new IllusionRamData();
        regRam.bonusFlag = Flag.F_RB;
        regRam.bonusCoinCount = 111;
        regRam.payOut = 1;
        IllusionEngine regEngine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, regRam, new SlotStats());
        assertTrue(regEngine.processPayoutTick(0));
        assertFalse(regEngine.isBonusNow());
    }

    @Test
    void spinOutcomeDoesNotMutateSharedFlagState() {
        SpinOutcome outcome1 = new SpinOutcome(Flag.F_BB, true, false);
        SpinOutcome outcome2 = new SpinOutcome(Flag.F_BB, false, true);

        assertTrue(outcome1.isCherry());
        assertFalse(outcome2.isCherry());
        assertFalse(outcome1.withoutCherry().isCherry());
        assertTrue(outcome1.isCherry());
    }

    @Test
    void cashOutReturnsAllCoinsAndUpdatesStats() {
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 50;
        ram.tray = 75;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 3, ram, new SlotStats());

        long cashedOut = engine.cashOutCoins();
        assertEquals(125, cashedOut);
        assertEquals(0, engine.getRamSnapshot().coin);
        assertEquals(0, engine.getRamSnapshot().tray);
        assertEquals(125, engine.getStatsSnapshot().totalPayOut);

        engine.restoreCashedOutCoins(50, 75);
        assertEquals(50, engine.getRamSnapshot().coin);
        assertEquals(75, engine.getRamSnapshot().tray);
        assertEquals(0, engine.getStatsSnapshot().totalPayOut);
    }

    @Test
    void cashOutRejectsWhenPlayingOrPayingOut() {
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 10;
        ram.payOut = 5;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertNull(engine.tryCashOut());
        assertEquals(-1L, engine.cashOutCoins());
        assertEquals(10, engine.getRamSnapshot().coin);

        ram.payOut = 0;
        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(new Random(42)));
        assertNull(engine.tryCashOut());
        assertEquals(7, engine.getRamSnapshot().coin);
    }

    @Test
    void bonusModeAlignsGrapeAcrossStopTimingsAndPays14Coins() {
        for (int shift = 0; shift < 21; shift++) {
            IllusionRamData ram = new IllusionRamData();
            ram.bonusFlag = Flag.F_BB;
            ram.coin = 10;
            IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

            assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
            assertEquals(2, engine.getCurrentBet());
            assertEquals(IllusionEngine.StartResult.STARTED, engine.start(new Random(42)));
            for (int s = 0; s < shift; s++) {
                engine.getReel(ReelPosition.LEFT).step();
                engine.getReel(ReelPosition.CENTER).step();
                engine.getReel(ReelPosition.RIGHT).step();
            }
            engine.stopReel(ReelPosition.LEFT);
            engine.stopReel(ReelPosition.CENTER);
            IllusionEngine.StopResult result = engine.stopReel(ReelPosition.RIGHT);

            assertTrue(result.allStopped());
            assertEquals(Flag.F_GRAPE, result.matchedFlag(), "Failed at shift=" + shift);
            assertEquals(14, engine.getRamSnapshot().payOut, "Failed payout at shift=" + shift);
        }
    }

    @Test
    void totalGameCountIncrementsOnEverySpinAndPayoutDoesNotPolluteTotalPayIn() {
        // Force a miss (roll near 65535)
        RandomGenerator missRng = new RandomGenerator() {
            @Override
            public long nextLong() { return 0L; }
            @Override
            public int nextInt(int bound) { return bound - 1; }
        };
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 10;
        IllusionEngine engine = new IllusionEngine(IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 1, ram, new SlotStats());

        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(missRng, 10_000L));
        engine.stopReel(ReelPosition.LEFT);
        engine.stopReel(ReelPosition.CENTER);
        IllusionEngine.StopResult missResult = engine.stopReel(ReelPosition.RIGHT);

        assertTrue(missResult.lost());
        assertEquals(1, engine.getStatsSnapshot().totalGameCount);
        assertEquals(0, engine.getStatsSnapshot().totalPayIn);

        // Now force a grape win and ensure totalPayIn remains 0 while totalGameCount becomes 2
        Setting setting1 = SettingSet.ILLUSION.get(1);
        int grapeRoll = setting1.big() + setting1.reg() + setting1.bigCherry() + setting1.regCherry()
                + setting1.cherry() + setting1.bell() + 10;
        RandomGenerator grapeRng = new RandomGenerator() {
            @Override
            public long nextLong() { return 0L; }
            @Override
            public int nextInt(int bound) { return grapeRoll; }
        };
        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        assertEquals(IllusionEngine.StartResult.STARTED, engine.start(grapeRng, 20_000L));
        engine.stopReel(ReelPosition.LEFT);
        engine.stopReel(ReelPosition.CENTER);
        IllusionEngine.StopResult winResult = engine.stopReel(ReelPosition.RIGHT);

        assertEquals(Flag.F_GRAPE, winResult.matchedFlag());
        assertEquals(2, engine.getStatsSnapshot().totalGameCount);
        assertEquals(0, engine.getStatsSnapshot().totalPayIn);
    }

    @Test
    void setSettingIdClampsToValidRange() {
        IllusionEngine engine = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 2);
        assertEquals(6, engine.setSettingId(6));
        assertEquals(6, engine.getSettingId());

        assertEquals(1, engine.setSettingId(0));
        assertEquals(1, engine.getSettingId());

        assertEquals(6, engine.setSettingId(99));
        assertEquals(6, engine.getSettingId());
    }

    @Test
    void flagMatchLineDetectsValidCombinations() {
        assertEquals(Flag.F_BB, Flag.matchLine(WheelPattern.SEVEN, WheelPattern.SEVEN, WheelPattern.SEVEN));
        assertEquals(Flag.F_RB, Flag.matchLine(WheelPattern.SEVEN, WheelPattern.SEVEN, WheelPattern.BAR));
        assertEquals(Flag.F_CHERRY, Flag.matchLine(WheelPattern.CHERRY, WheelPattern.GRAPE, WheelPattern.BELL));
        assertNull(Flag.matchLine(WheelPattern.GRAPE, WheelPattern.BELL, WheelPattern.BAR));
    }

    @Test
    void stateJsonRoundTripPreservesIllusionState() {
        IllusionMachineType type = new IllusionMachineType();
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 35;
        ram.tray = 120;
        ram.payOut = 15;
        ram.gameCount = 77;
        ram.estOutcome = new SpinOutcome(Flag.F_RB, true, true);
        ram.bonusFlag = Flag.F_BB;
        ram.bonusCoinCount = 42;
        ram.bonusAnnounced = true;
        ram.replay = true;
        ram.currentBet = 2;
        ram.lastBet = 2;

        IllusionEngine original = new IllusionEngine(
                IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 5, ram, new SlotStats()
        );
        String json = original.serializeState();

        IllusionEngine restored = (IllusionEngine) type.createEngine(
                original.getSettingId(),
                original.getCredit(),
                original.getTray(),
                original.getPayOut(),
                original.getGameCount(),
                json,
                original.getStatsSnapshot()
        );

        assertEquals(IllusionMachineType.ID, restored.typeId());
        assertEquals(5, restored.getSettingId());
        assertEquals(35, restored.getCredit());
        assertEquals(120, restored.getTray());
        assertEquals(15, restored.getPayOut());
        assertEquals(77, restored.getGameCount());
        IllusionRamData restoredRam = restored.getRamSnapshot();
        assertNotNull(restoredRam.estOutcome);
        assertEquals(Flag.F_RB, restoredRam.estOutcome.flag());
        assertTrue(restoredRam.estOutcome.withCherry());
        assertTrue(restoredRam.estOutcome.earlyAnnounce());
        assertEquals(Flag.F_BB, restoredRam.bonusFlag);
        assertEquals(42, restoredRam.bonusCoinCount);
        assertTrue(restoredRam.bonusAnnounced);
        assertTrue(restoredRam.replay);
        assertEquals(2, restoredRam.currentBet);
        assertEquals(2, restoredRam.lastBet);
    }

    @Test
    void snapshotCapturesConsistentBalancesStateAndStats() {
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 49;
        ram.tray = 10;
        ram.payOut = 3;
        ram.gameCount = 25;
        ram.bonusAnnounced = true;
        SlotStats stats = new SlotStats();
        stats.totalPayIn = 500;
        stats.totalGameCount = 25;

        IllusionEngine engine = new IllusionEngine(
                IllusionMachineType.ID, WheelSet.ILLUSION, SettingSet.ILLUSION, 6, ram, stats
        );
        MachineSnapshot snap = engine.snapshot();

        assertEquals(6, snap.settingId());
        assertEquals(49, snap.coin());
        assertEquals(10, snap.tray());
        assertEquals(3, snap.payOut());
        assertEquals(25, snap.gameCount());
        assertEquals(500, snap.stats().totalPayIn);
        assertEquals(25, snap.stats().totalGameCount);

        // Subsequent payout tick must not mutate previously captured snapshot
        assertTrue(engine.processPayoutTick(0));
        assertEquals(49, snap.coin());
        assertEquals(3, snap.payOut());
        assertEquals(50, engine.getCredit());
        assertEquals(2, engine.getPayOut());

        IllusionRamData restored = IllusionRamData.fromState(
                snap.coin(), snap.tray(), snap.payOut(), snap.gameCount(), snap.stateJson()
        );
        assertTrue(restored.bonusAnnounced);
    }

    @Test
    void seatingAndOverlayHintLifecycle() {
        IllusionEngine engine = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 6);
        assertTrue(engine.supportsSeating());

        // Utility and BET buttons remain directly clickable while seated/unseated
        assertTrue(engine.isSeatedClickButton(115, 55));  // LEND_COINS
        assertTrue(engine.isSeatedClickButton(11, 74));   // CASHOUT
        assertTrue(engine.isSeatedClickButton(117, 47));  // WITHDRAW_MEDAL
        assertTrue(engine.isSeatedClickButton(105, 70));  // BET_1
        assertTrue(engine.isSeatedClickButton(118, 70));  // MAX_BET

        // Play buttons and screen body seat the player first
        assertFalse(engine.isSeatedClickButton(20, 70));  // START_LEVER
        assertFalse(engine.isSeatedClickButton(35, 70));  // STOP_LEFT
        assertFalse(engine.isSeatedClickButton(60, 70));  // STOP_CENTER
        assertFalse(engine.isSeatedClickButton(85, 70));  // STOP_RIGHT
        assertFalse(engine.isSeatedClickButton(64, 30));  // Reel area

        // Overlay HUD only shown while seated
        List<OverlayLine> unseatedLines = engine.getOverlayLines(0);
        assertEquals(1, unseatedLines.size());
        assertNull(unseatedLines.getFirst().text());

        engine.onSeatChanged(true);
        List<OverlayLine> seatedLines = engine.getOverlayLines(0);
        assertEquals(1, seatedLines.size());
        assertNotNull(seatedLines.getFirst().text());

        engine.onSeatChanged(false);
        assertNull(engine.getOverlayLines(0).getFirst().text());
    }

    @Test
    void seatInputSpaceBetsWStartsAndASDStopsIndividualReels() {
        IllusionEngine engine = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 6);
        engine.addPayout(10);
        for (int t = 0; t < 30; t++) {
            engine.processPayoutTick(t);
        }
        engine.onSeatChanged(true);

        // Press Space while IDLE -> MAX BET
        engine.handleSeatInput(false, false, false, false, true, 9_900L, MachineContext.NOOP);
        assertEquals(3, engine.getCurrentBet());
        engine.handleSeatInput(false, false, false, false, false, 9_950L, MachineContext.NOOP);

        // Press W -> start spin
        engine.handleSeatInput(true, false, false, false, false, 10_000L, MachineContext.NOOP);
        assertTrue(engine.getStatus().isPlaying());
        assertTrue(engine.getReel(ReelPosition.LEFT).isRunning());
        assertTrue(engine.getReel(ReelPosition.CENTER).isRunning());
        assertTrue(engine.getReel(ReelPosition.RIGHT).isRunning());

        // Release W, press D -> stops RIGHT reel only
        engine.handleSeatInput(false, false, false, true, false, 10_100L, MachineContext.NOOP);
        assertTrue(engine.getReel(ReelPosition.LEFT).isRunning());
        assertTrue(engine.getReel(ReelPosition.CENTER).isRunning());
        assertFalse(engine.getReel(ReelPosition.RIGHT).isRunning());

        // Press S -> stops CENTER reel
        engine.handleSeatInput(false, true, false, false, false, 10_200L, MachineContext.NOOP);
        assertTrue(engine.getReel(ReelPosition.LEFT).isRunning());
        assertFalse(engine.getReel(ReelPosition.CENTER).isRunning());

        // Press A -> stops LEFT reel and ends game
        engine.handleSeatInput(false, false, true, false, false, 10_300L, MachineContext.NOOP);
        assertFalse(engine.getReel(ReelPosition.LEFT).isRunning());
        assertEquals(SlotStatus.IDLE, engine.getStatus());
    }

    @Test
    void seatInputSpaceStopsSequentiallyWithEdgeDetection() {
        IllusionEngine engine = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 6);
        engine.addPayout(10);
        for (int t = 0; t < 30; t++) {
            engine.processPayoutTick(t);
        }
        engine.onSeatChanged(true);

        // MAX BET with Space, release, then start with W
        engine.handleSeatInput(false, false, false, false, true, 19_900L, MachineContext.NOOP);
        engine.handleSeatInput(false, false, false, false, false, 19_950L, MachineContext.NOOP);
        engine.handleSeatInput(true, false, false, false, false, 20_000L, MachineContext.NOOP);
        assertTrue(engine.getStatus().isPlaying());

        // Press Space once -> stops LEFT
        engine.handleSeatInput(false, false, false, false, true, 20_100L, MachineContext.NOOP);
        assertFalse(engine.getReel(ReelPosition.LEFT).isRunning());
        assertTrue(engine.getReel(ReelPosition.CENTER).isRunning());
        assertTrue(engine.getReel(ReelPosition.RIGHT).isRunning());

        // Hold Space -> must NOT stop CENTER on repeated tick
        engine.handleSeatInput(false, false, false, false, true, 20_150L, MachineContext.NOOP);
        assertTrue(engine.getReel(ReelPosition.CENTER).isRunning());
        assertTrue(engine.getReel(ReelPosition.RIGHT).isRunning());

        // Release then press Space -> stops CENTER
        engine.handleSeatInput(false, false, false, false, false, 20_200L, MachineContext.NOOP);
        engine.handleSeatInput(false, false, false, false, true, 20_250L, MachineContext.NOOP);
        assertFalse(engine.getReel(ReelPosition.CENTER).isRunning());
        assertTrue(engine.getReel(ReelPosition.RIGHT).isRunning());

        // Release then press Space -> stops RIGHT
        engine.handleSeatInput(false, false, false, false, false, 20_300L, MachineContext.NOOP);
        engine.handleSeatInput(false, false, false, false, true, 20_350L, MachineContext.NOOP);
        assertFalse(engine.getReel(ReelPosition.RIGHT).isRunning());
        assertEquals(SlotStatus.IDLE, engine.getStatus());
    }

    @Test
    void midSpinStatePersistsAndRestoresAcrossChunkReload() {
        IllusionMachineType type = new IllusionMachineType();
        IllusionEngine engine = (IllusionEngine) type.createEngine(
                1, 10, 0, 0, 0, null, new net.sabafly.slotmachine.slot.SlotStats()
        );
        // Bet and trigger spin via lever (past initial wait time)
        assertEquals(IllusionEngine.BetResult.ACCEPTED, engine.betMax());
        engine.handleSeatInput(true, false, false, false, false, 10_000L, MachineContext.NOOP);
        assertEquals(SlotStatus.PLAYING, engine.getStatus());

        // Stop left reel only, leaving center & right running
        engine.handleSeatInput(false, false, true, false, false, 10_100L, MachineContext.NOOP);
        assertTrue(engine.getReel(ReelPosition.LEFT).isStopped());
        assertTrue(engine.getReel(ReelPosition.CENTER).isRunning());
        assertTrue(engine.getReel(ReelPosition.RIGHT).isRunning());
        int stoppedLeftIdx = engine.getReel(ReelPosition.LEFT).getCount();

        // Snapshot (simulating chunk unload) and restore (simulating chunk reload)
        MachineSnapshot snap = engine.snapshot();
        IllusionEngine restored = (IllusionEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(),
                snap.gameCount(), snap.stateJson(), snap.stats()
        );
        assertEquals(SlotStatus.PLAYING, restored.getStatus());
        assertTrue(restored.getReel(ReelPosition.LEFT).isStopped());
        assertEquals(stoppedLeftIdx, restored.getReel(ReelPosition.LEFT).getCount());
        assertTrue(restored.getReel(ReelPosition.CENTER).isRunning());
        assertTrue(restored.getReel(ReelPosition.RIGHT).isRunning());

        // Player can finish stopping the remaining reels and complete the game
        restored.handleSeatInput(false, true, false, false, false, 10_200L, MachineContext.NOOP);
        restored.handleSeatInput(false, false, false, true, false, 10_300L, MachineContext.NOOP);
        assertEquals(SlotStatus.IDLE, restored.getStatus());
    }
}
