package net.sabafly.slotmachine.slot.god;

import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.List;
import java.util.ArrayList;
import net.sabafly.slotmachine.sound.SlotSound;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class GodEngineTest {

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
    void autoThreeBetStartsAndDeductsCoinsUnlessReplay() {
        GodEngine engine = new GodEngine(1);
        assertEquals(GodEngine.StartResult.INSUFFICIENT_COINS, engine.start(new Random(1), 10_000L));

        engine.addPayout(6);
        for (int t = 0; t < 12; t += 2) {
            assertTrue(engine.processPayoutTick(t));
        }
        assertEquals(6, engine.getCredit());

        engine.setDebugForcedFlag(GodFlag.BLUE7_COMMON);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        assertEquals(3, engine.getCredit());
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        engine.stopReel(2, constantRng(1));
        assertTrue(engine.getStateSnapshot().replay);

        // Next spin is free replay
        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 20_000L));
        assertEquals(3, engine.getCredit());
        assertFalse(engine.getStateSnapshot().replay);
    }

    @Test
    void normalModeIrregularStopTriggersFiveGamePenaltyAndPausesCeiling() {
        GodState state = new GodState();
        state.coin = 30;
        state.gamesSinceLastGg = 100;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        // Stop RIGHT reel first in NORMAL mode -> triggers 5G penalty
        GodEngine.StopResult r1 = engine.stopReel(2, constantRng(1));
        assertTrue(r1.penaltyTriggered());
        engine.stopReel(1, constantRng(1));
        engine.stopReel(0, constantRng(1));

        GodState snap = engine.getStateSnapshot();
        assertEquals(GodSpec.PENALTY_GAMES, snap.penaltyRemaining);
        assertEquals(100, snap.gamesSinceLastGg, "Ceiling counter must not advance on penalty spin");
    }

    @Test
    void ceilingAt1480GamesTriggersGodGame() {
        GodState state = new GodState();
        state.coin = 10;
        state.gamesSinceLastGg = GodSpec.CEILING_GAMES - 1;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 10_000L));
        engine.stopReel(0, constantRng(0));
        engine.stopReel(1, constantRng(0));
        GodEngine.StopResult result = engine.stopReel(2, constantRng(0));

        assertTrue(result.ggTriggered());
        GodState snap = engine.getStateSnapshot();
        assertEquals(GodState.Phase.GG, snap.phase);
        assertEquals(GodSpec.GG_GAMES, snap.ggRemainingGames);
        assertEquals(0, snap.gamesSinceLastGg);
        assertEquals(80, snap.ggLoopRate);
    }

    @Test
    void ggPushOrderNaviPays15WhenFollowedAndZeroWhenIgnored() {
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.GG;
        state.ggRemainingGames = 50;
        GodEngine engine = new GodEngine(GodMachineType.ID, 6, state, new SlotStats());

        // Follow navi via Space auto-stop -> 15 coins payout
        engine.setDebugForcedFlag(GodFlag.YELLOW7_NAVI);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(4), 10_000L));
        int[] navi = engine.getVisibleNaviOrder();
        assertNotNull(navi);

        // Press Space 3 times (with release between presses)
        for (int i = 0; i < 3; i++) {
            engine.handleSeatInput(false, false, false, false, true, 10_100L + i * 100L, MachineContext.NOOP);
            engine.handleSeatInput(false, false, false, false, false, 10_150L + i * 100L, MachineContext.NOOP);
        }
        assertEquals(SlotStatus.IDLE, engine.getStatus());
        assertEquals(15, engine.getPayOut());

        // Drain payout and test ignoring navi -> 0 coins
        for (int t = 0; t < 40; t += 2) {
            engine.processPayoutTick(t);
        }
        assertEquals(0, engine.getPayOut());

        engine.setDebugForcedFlag(GodFlag.YELLOW7_NAVI);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(4), 20_000L));
        int[] navi2 = engine.getVisibleNaviOrder();
        assertNotNull(navi2);
        // Deliberately push in reverse order
        engine.stopReel(navi2[2], constantRng(1));
        engine.stopReel(navi2[1], constantRng(1));
        GodEngine.StopResult missNavi = engine.stopReel(navi2[0], constantRng(1));
        assertFalse(missNavi.naviMatched());
        assertEquals(0, missNavi.payoutCoins());
    }

    @Test
    void godFlagTriggersBlackoutFreezeAndAwardsFiveSets() {
        GodState state = new GodState();
        state.coin = 10;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.GOD);
        // constantRng(0) hits 0 % 3 == 0 -> triggers blackout freeze
        assertEquals(GodEngine.StartResult.FREEZING, engine.start(constantRng(0), 10_000L));
        assertTrue(engine.isFreezeActive());
        assertTrue(engine.needsHighFrameRate());

        // Advance freeze ticks
        for (int t = 0; t < GodSpec.FREEZE_DURATION_TICKS; t++) {
            engine.tick(t, 10_000L + t * 50L, MachineContext.NOOP);
        }
        assertFalse(engine.isFreezeActive());
        assertTrue(engine.getReel(0).isRunning());

        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        GodEngine.StopResult result = engine.stopReel(2, constantRng(1));

        assertTrue(result.godAligned());
        assertTrue(result.ggTriggered());
        GodState snap = engine.getStateSnapshot();
        assertEquals(GodState.Phase.GG, snap.phase);
        assertEquals(GodSpec.GG_GAMES, snap.ggRemainingGames);
        assertEquals(4, snap.ggStockCount); // 1 active + 4 stock = 5 sets
        assertTrue(snap.ggLoopRate >= 50);
    }

    @Test
    void red7EntersSggAndResetsStOnRed7Hit() {
        GodState state = new GodState();
        state.coin = 20;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.RED7);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        GodEngine.StopResult res = engine.stopReel(2, constantRng(1));

        assertTrue(res.sggTriggered());
        assertEquals(GodState.Phase.SGG, engine.getStateSnapshot().phase);
        assertEquals(GodSpec.SGG_GAMES, engine.getStateSnapshot().sggRemaining);
        assertEquals(1, engine.getStateSnapshot().ggStockCount);

        // Drain 3-coin payout
        for (int t = 0; t < 10; t += 2) engine.processPayoutTick(t);

        // 1st SGG spin: forced MISS decrements sggRemaining to 15
        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 20_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        engine.stopReel(2, constantRng(1));
        assertEquals(GodSpec.SGG_GAMES - 1, engine.getStateSnapshot().sggRemaining);

        // 2nd SGG spin: drawFlag rolls MISS (high value), then SGG 1/14 pre-roll hits 0 -> upgrades to RED7 on reels
        RandomGenerator sggHitRng = new RandomGenerator() {
            int calls = 0;
            @Override public long nextLong() { return 0L; }
            @Override public int nextInt(int bound) {
                calls++;
                if (calls == 1) return bound - 1; // drawFlag -> MISS
                if (calls == 2) return 0;         // SGG 1/14 pre-roll -> hit RED7
                return 1;
            }
        };
        assertEquals(GodEngine.StartResult.STARTED, engine.start(sggHitRng, 30_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        GodEngine.StopResult resetRes = engine.stopReel(2, constantRng(1));
        assertTrue(resetRes.sggTriggered());
        assertEquals(GodSymbol.RED7, engine.getReel(0).getPattern(1));
        assertEquals(GodSymbol.RED7, engine.getReel(1).getPattern(1));
        assertEquals(GodSymbol.RED7, engine.getReel(2).getPattern(1));
        assertEquals(2, engine.getStateSnapshot().ggStockCount);
        assertEquals(GodSpec.SGG_GAMES, engine.getStateSnapshot().sggRemaining);
    }

    @Test
    void midSpinStatePersistsAcrossReload() {
        GodMachineType type = new GodMachineType();
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.GG;
        state.ggRemainingGames = 50;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.YELLOW7_NAVI);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 10_000L));
        int[] order = engine.getVisibleNaviOrder();
        assertNotNull(order);

        // Stop first reel according to navi, then simulate chunk unload/reload
        GodEngine.StopResult stop1 = engine.stopReel(order[0], constantRng(1));
        assertTrue(stop1.accepted());
        assertFalse(stop1.allStopped());

        MachineSnapshot snap = engine.snapshot();
        GodEngine restored = (GodEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(), snap.gameCount(), snap.stateJson(), snap.stats());

        assertEquals(SlotStatus.PLAYING, restored.getStatus());
        assertTrue(restored.getReel(order[0]).isStopped());
        assertFalse(restored.getReel(order[1]).isStopped());
        assertFalse(restored.getReel(order[2]).isStopped());
        assertArrayEquals(order, restored.getVisibleNaviOrder());

        // Complete the remaining stops after reload
        assertTrue(restored.stopReel(order[1], constantRng(1)).accepted());
        GodEngine.StopResult stop3 = restored.stopReel(order[2], constantRng(1));
        assertTrue(stop3.allStopped());
        assertTrue(stop3.naviMatched());
        assertEquals(15, stop3.payoutCoins());
        assertEquals(SlotStatus.IDLE, restored.getStatus());
    }

    @Test
    void freezeStatePersistsAcrossReload() {
        GodMachineType type = new GodMachineType();
        GodState state = new GodState();
        state.coin = 20;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.GOD);
        assertEquals(GodEngine.StartResult.FREEZING, engine.start(constantRng(0), 10_000L));
        assertTrue(engine.isFreezeActive());

        MachineSnapshot snap = engine.snapshot();
        GodEngine restored = (GodEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(), snap.gameCount(), snap.stateJson(), snap.stats());

        assertEquals(SlotStatus.PLAYING, restored.getStatus());
        assertTrue(restored.isFreezeActive());

        for (int t = 1; t <= GodSpec.FREEZE_DURATION_TICKS; t++) {
            restored.tick(t, 10_000L + t * 50L, MachineContext.NOOP);
        }
        assertFalse(restored.isFreezeActive());
        assertFalse(restored.getReel(0).isStopped());

        restored.stopReel(0, constantRng(1));
        restored.stopReel(1, constantRng(1));
        GodEngine.StopResult res = restored.stopReel(2, constantRng(1));
        assertTrue(res.godAligned());
        assertEquals(GodState.Phase.GG, restored.getStateSnapshot().phase);
    }

    @Test
    void processWaitTickWaitsWhilePayoutRemains() {
        GodState state = new GodState();
        state.coin = 20;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        // First spin to set lastSpinStartMs
        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        engine.stopReel(2, constantRng(1));

        // Second start within WAIT_MILLIS enters WAITING
        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.WAITING, engine.start(constantRng(1), 11_000L));

        // Simulate async medal payout added while WAITING
        engine.addPayout(4);
        assertEquals(GodEngine.StartResult.WAITING, engine.processWaitTick(constantRng(1), 20_000L, MachineContext.NOOP));

        // Once payout finishes draining, processWaitTick starts the spin
        for (int t = 0; t < 10; t += 2) engine.processPayoutTick(t);
        assertEquals(GodEngine.StartResult.STARTED, engine.processWaitTick(constantRng(1), 20_500L, MachineContext.NOOP));
    }

    @Test
    void godDuringGgStartsFreshPggAndAddsFiveStock() {
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.GG;
        state.ggRemainingGames = 1;
        state.ggSetCount = 1;
        state.ggStockCount = 0;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.GOD);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        GodEngine.StopResult res = engine.stopReel(2, constantRng(1));

        assertTrue(res.godAligned());
        GodState after = engine.getStateSnapshot();
        assertEquals(GodState.Phase.GG, after.phase);
        assertEquals(GodSpec.GG_GAMES, after.ggRemainingGames);
        assertEquals(5, after.ggStockCount);
        assertEquals(2, after.ggSetCount);
    }

    @Test
    void returningFromSggToGgAmazingReevaluatesBgm() {
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.SGG;
        state.stage = GodStage.SGG_STAGE;
        state.sggRemaining = 1;
        state.ggRemainingGames = 50;
        state.ggStockCount = 5;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        List<SlotSound> bgmCalls = new ArrayList<>();
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) {}
            @Override public void playSound(SlotSound sound, int delayTicks, @org.jetbrains.annotations.Nullable Runnable onComplete) {}
            @Override public void playPlayerSound(net.kyori.adventure.key.Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, java.util.function.BooleanSupplier shouldContinue, @org.jetbrains.annotations.Nullable SlotSound endSound) {
                bgmCalls.add(loopSound);
            }
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
        };

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L, ctx));
        engine.stopReel(0, constantRng(1), ctx);
        engine.stopReel(1, constantRng(1), ctx);
        engine.stopReel(2, constantRng(0), ctx); // rng=0 -> pickGgStage returns GG_AMAZING

        assertEquals(GodState.Phase.GG, engine.getStateSnapshot().phase);
        assertEquals(GodStage.GG_AMAZING, engine.getStateSnapshot().stage);
        assertTrue(bgmCalls.contains(SlotSound.GOD_AMAZING_BGM));
    }

    @Test
    void stateJsonRoundTripAndRendererButtonsAndAssetsWork() {
        GodMachineType type = new GodMachineType();
        assertEquals(GodMachineType.ID, type.id());
        assertTrue(type.glowingFrame());

        GodState st = new GodState();
        st.coin = 45;
        st.tray = 120;
        st.gamesSinceLastGg = 777;
        st.phase = GodState.Phase.GG;
        st.ggRemainingGames = 64;
        st.ggStockCount = 5;
        st.ggLoopRate = 80;
        st.stage = GodStage.GG_AMAZING;
        st.history = "YYBBY";

        GodEngine orig = new GodEngine(GodMachineType.ID, 6, st, new SlotStats());
        String json = orig.serializeState();

        GodEngine restored = (GodEngine) type.createEngine(6, 45, 120, 0, 100, json, orig.getStatsSnapshot());
        GodState rs = restored.getStateSnapshot();
        assertEquals(777, rs.gamesSinceLastGg);
        assertEquals(GodState.Phase.GG, rs.phase);
        assertEquals(64, rs.ggRemainingGames);
        assertEquals(5, rs.ggStockCount);
        assertEquals(80, rs.ggLoopRate);
        assertEquals(GodStage.GG_AMAZING, rs.stage);
        assertEquals("YYBBY", rs.history);

        // Verify all GOD PNG assets load and render cleanly without overlapping buttons
        byte[] mapBytes = type.renderer().render(restored, 10L, -1, -1);
        assertEquals(128 * 128, mapBytes.length);

        GodScreenRenderer.ButtonAction[] actions = GodScreenRenderer.ButtonAction.values();
        for (int i = 0; i < actions.length; i++) {
            for (int j = i + 1; j < actions.length; j++) {
                GodScreenRenderer.ButtonAction a = actions[i];
                GodScreenRenderer.ButtonAction b = actions[j];
                boolean overlaps = a.x < b.x + b.width && a.x + a.width > b.x
                        && a.y < b.y + b.height && a.y + a.height > b.y;
                assertFalse(overlaps, "Button overlap between " + a + " and " + b);
            }
        }
    }

    @Test
    void clickOnGodButtonsTriggersHandSwing() {
        GodEngine engine = new GodEngine(1);
        engine.addPayout(10);
        for (int t = 0; t < 20; t += 2) engine.processPayoutTick(t);

        AtomicInteger swings = new AtomicInteger(0);
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(net.sabafly.slotmachine.sound.SlotSound sound) {}
            @Override public void playSound(net.sabafly.slotmachine.sound.SlotSound sound, int delayTicks, @org.jetbrains.annotations.Nullable Runnable onComplete) {}
            @Override public void playPlayerSound(net.kyori.adventure.key.Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(net.sabafly.slotmachine.sound.SlotSound loopSound, int barDelayTicks, java.util.function.BooleanSupplier shouldContinue, @org.jetbrains.annotations.Nullable net.sabafly.slotmachine.sound.SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
            @Override public void swingHand() { swings.incrementAndGet(); }
        };

        engine.setDebugForcedFlag(GodFlag.MISS);
        engine.handleClick(20, 110, false, 10_000L, ctx); // START_LEVER
        assertEquals(1, swings.get());
        engine.handleClick(40, 110, false, 10_100L, ctx); // STOP_LEFT
        assertEquals(2, swings.get());
    }

    @Test
    void specProbabilitiesMatchRealTriumphOrderOfMagnitude() {
        Random rng = new Random(2026L);
        int trials = 163_840; // 20 x 8192
        int gods = 0;
        int red7s = 0;
        for (int i = 0; i < trials; i++) {
            GodFlag f = GodSpec.drawFlag(rng, 1);
            if (f == GodFlag.GOD) gods++;
            else if (f == GodFlag.RED7) red7s++;
        }
        // Expected GOD = 20 (1/8192), allow generous statistical margin [8..35]
        assertTrue(gods >= 8 && gods <= 35, "Unexpected GOD count: " + gods);
        // Expected RED7 = 30 (1/5461), allow generous margin [15..50]
        assertTrue(red7s >= 15 && red7s <= 50, "Unexpected RED7 count: " + red7s);
    }

    @Test
    void lcdDigitsLockPerStopAndNeverChangeOnThirdStop() {
        // 1. Normal miss: digits decided at start stay identical across stops 1 -> 2 -> 3
        GodState state = new GodState();
        state.coin = 30;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(new Random(42L), 10_000L));
        engine.stopReel(0, new Random(1L));
        int d0AfterStop1 = engine.getStateSnapshot().lcdDigits[0];

        engine.stopReel(1, new Random(2L));
        int d0AfterStop2 = engine.getStateSnapshot().lcdDigits[0];
        int d1AfterStop2 = engine.getStateSnapshot().lcdDigits[1];
        assertEquals(d0AfterStop1, d0AfterStop2, "1st LCD digit must not change on 2nd stop");

        engine.stopReel(2, new Random(3L));
        int[] finalNormal = engine.getStateSnapshot().lcdDigits;
        assertEquals(d0AfterStop1, finalNormal[0], "1st LCD digit must not change on 3rd stop");
        assertEquals(d1AfterStop2, finalNormal[1], "2nd LCD digit must not change on 3rd stop");
        assertFalse(finalNormal[0] == finalNormal[1] && finalNormal[1] == finalNormal[2], "Miss spin must not form a trio");

        // 2. G-ZONE continuation with 3 stock -> pre-locks V-V-V (8-8-8) reach from 1st & 2nd stop
        GodState gzState = new GodState();
        gzState.coin = 20;
        gzState.phase = GodState.Phase.G_ZONE;
        gzState.gZoneRemaining = 1;
        gzState.ggStockCount = 3; // after consuming 1 -> 2 remaining -> V-V-V
        GodEngine gzEngine = new GodEngine(GodMachineType.ID, 1, gzState, new SlotStats());

        gzEngine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, gzEngine.start(constantRng(0), 10_000L));
        gzEngine.stopReel(0, constantRng(1));
        assertEquals(8, gzEngine.getStateSnapshot().lcdDigits[0]);
        gzEngine.stopReel(1, constantRng(1));
        assertEquals(8, gzEngine.getStateSnapshot().lcdDigits[0]);
        assertEquals(8, gzEngine.getStateSnapshot().lcdDigits[1]);
        GodEngine.StopResult gzRes = gzEngine.stopReel(2, constantRng(1));
        assertTrue(gzRes.ggTriggered());
        assertArrayEquals(new int[]{8, 8, 8}, gzEngine.getStateSnapshot().lcdDigits);

        // 3. G-STOP win -> S-S-S (9-9-9) reach from 1st & 2nd stop without changing on 3rd stop
        GodState gsState = new GodState();
        gsState.coin = 20;
        gsState.phase = GodState.Phase.G_STOP;
        gsState.gStopRemaining = 5;
        GodEngine gsEngine = new GodEngine(GodMachineType.ID, 1, gsState, new SlotStats());

        gsEngine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, gsEngine.start(constantRng(0), 10_000L));
        gsEngine.stopReel(0, constantRng(1));
        assertEquals(9, gsEngine.getStateSnapshot().gStopDigits[0]);
        gsEngine.stopReel(1, constantRng(1));
        assertEquals(9, gsEngine.getStateSnapshot().gStopDigits[1]);
        GodEngine.StopResult gsRes = gsEngine.stopReel(2, constantRng(1));
        assertTrue(gsRes.sggTriggered());
        assertArrayEquals(new int[]{9, 9, 9}, gsEngine.getStateSnapshot().gStopDigits);
    }

    @Test
    void penaltyOnPlannedWinCancelsWinWithoutChangingFirstStoppedDigit() {
        GodState state = new GodState();
        state.coin = 20;
        state.gamesSinceLastGg = GodSpec.CEILING_GAMES - 1; // planned ceiling GG win
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 10_000L));
        int plannedDigit = engine.getStateSnapshot().lcdDigits[2];

        // Irregular 1st stop on RIGHT reel triggers penalty and cancels planned GG
        GodEngine.StopResult r1 = engine.stopReel(2, constantRng(1));
        assertTrue(r1.penaltyTriggered());
        assertEquals(plannedDigit, engine.getStateSnapshot().lcdDigits[2], "Stopped 1st digit must remain unchanged");

        engine.stopReel(1, constantRng(1));
        GodEngine.StopResult r3 = engine.stopReel(0, constantRng(1));
        assertFalse(r3.ggTriggered());
        int[] digits = engine.getStateSnapshot().lcdDigits;
        assertEquals(plannedDigit, digits[2], "Stopped 1st digit must still remain unchanged after 3rd stop");
        assertFalse(digits[0] == digits[1] && digits[1] == digits[2], "Penalty spin must not land as a matching trio");
    }
}
