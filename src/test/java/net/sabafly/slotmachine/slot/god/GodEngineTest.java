package net.sabafly.slotmachine.slot.god;

import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import org.junit.jupiter.api.Test;

import java.util.Random;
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

        // Next spin inside SGG with rng=0 hits 1/14 red7 -> stock+1 & resets remaining to 16
        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 20_000L));
        engine.stopReel(0, constantRng(0));
        engine.stopReel(1, constantRng(0));
        engine.stopReel(2, constantRng(0));
        assertEquals(2, engine.getStateSnapshot().ggStockCount);
        assertEquals(GodSpec.SGG_GAMES, engine.getStateSnapshot().sggRemaining);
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
}
