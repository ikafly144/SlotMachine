// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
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

    private static class RecordingContext implements MachineContext {
        final List<SlotSound> sounds = new ArrayList<>();
        final List<SlotSound> bgms = new ArrayList<>();
        final AtomicInteger swings = new AtomicInteger(0);

        @Override public void playSound(SlotSound sound) { sounds.add(sound); }
        @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) { sounds.add(sound); }
        @Override public void playPlayerSound(net.kyori.adventure.key.Key soundKey, float volume, float pitch) {}
        @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, java.util.function.BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {
            bgms.add(loopSound);
        }
        @Override public void requestLend() {}
        @Override public void requestCashout() {}
        @Override public void requestWithdraw() {}
        @Override public void swingHand() { swings.incrementAndGet(); }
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

        engine.setDebugForcedFlag(GodFlag.BLUE7_UPPER);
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
        GodEngine.StopResult r1 = engine.stopReel(2, constantRng(1));
        assertTrue(r1.penaltyTriggered());
        engine.stopReel(1, constantRng(1));
        engine.stopReel(0, constantRng(1));

        GodState snap = engine.getStateSnapshot();
        assertEquals(GodSpec.PENALTY_GAMES, snap.penaltyRemaining);
        assertEquals(100, snap.gamesSinceLastGg, "Ceiling counter must not advance on penalty spin");
    }

    @Test
    void gaiaBellRightNaviRecordsWhite7WildcardAndTriggersGaiaStage() {
        GodState state = new GodState();
        state.coin = 30;
        state.gaiaBellQuota = 1; // trigger Gaia check on 1st Gaia Bell
        state.gaiaMode = GodSpec.GaiaMode.GAIA_HEAVEN;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());
        RecordingContext ctx = new RecordingContext();

        engine.setDebugForcedFlag(GodFlag.GAIA_BELL);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 10_000L, ctx));
        int[] navi = engine.getVisibleNaviOrder();
        assertNotNull(navi);
        assertEquals(2, navi[0], "Gaia Navi must always be Right 1st");

        // Following right-1st Gaia Navi must NOT trigger penalty
        GodEngine.StopResult s1 = engine.stopReel(navi[0], constantRng(0), ctx);
        assertFalse(s1.penaltyTriggered());
        engine.stopReel(navi[1], constantRng(0), ctx);
        GodEngine.StopResult s3 = engine.stopReel(navi[2], constantRng(0), ctx);

        assertTrue(s3.naviMatched());
        assertEquals(3, s3.payoutCoins());
        GodState after = engine.getStateSnapshot();
        assertTrue(after.history.endsWith("W"));
        assertEquals(1, after.countTrailingHistory('Y'), "White 7 must count as Yellow 7 wildcard");
        assertEquals(1, after.countTrailingHistory('B'), "White 7 must count as Blue 7 wildcard");
        assertEquals(GodState.Phase.GAIA, after.phase);
        assertEquals(GodStage.GAIA_STAGE, after.stage);
        assertEquals(GodSpec.GAIA_GUARANTEE_GAMES, after.gaiaRemainingGames);
    }

    @Test
    void ceilingAt1480GamesTriggersZZoneOrGodGame() {
        // rng=0 -> drawCeilingReward returns -1 (Z-ZONE with 0-0-0)
        GodState state = new GodState();
        state.coin = 10;
        state.gamesSinceLastGg = GodSpec.CEILING_GAMES - 1;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 10_000L));
        assertArrayEquals(new int[]{0, 0, 0}, engine.getStateSnapshot().lcdDigits);
        engine.stopReel(0, constantRng(0));
        engine.stopReel(1, constantRng(0));
        GodEngine.StopResult zRes = engine.stopReel(2, constantRng(0));
        assertTrue(zRes.zZoneTriggered());
        assertEquals(GodState.Phase.Z_ZONE, engine.getStateSnapshot().phase);

        // rng=400 -> drawCeilingReward returns 80% loop GG
        GodState state2 = new GodState();
        state2.coin = 10;
        state2.gamesSinceLastGg = GodSpec.CEILING_GAMES - 1;
        GodEngine engine2 = new GodEngine(GodMachineType.ID, 1, state2, new SlotStats());
        engine2.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine2.start(constantRng(400), 10_000L));
        engine2.stopReel(0, constantRng(400));
        engine2.stopReel(1, constantRng(400));
        GodEngine.StopResult ggRes = engine2.stopReel(2, constantRng(400));
        assertTrue(ggRes.ggTriggered());
        assertEquals(GodState.Phase.GG, engine2.getStateSnapshot().phase);
        assertEquals(GodSpec.GG_GAMES, engine2.getStateSnapshot().ggRemainingGames);
        assertEquals(80, engine2.getStateSnapshot().ggLoopRate);
    }

    @Test
    void zZoneYellow7PausesDecrementAndAdvancesToZGameStockChain() {
        GodState state = new GodState();
        state.coin = 50;
        state.phase = GodState.Phase.Z_ZONE;
        state.stage = GodStage.Z_ZONE_STAGE;
        state.zZoneRemaining = GodSpec.Z_ZONE_GAMES;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());
        RecordingContext ctx = new RecordingContext();

        // Yellow 7 lower pauses Z-ZONE remaining decrement and increments streak
        engine.setDebugForcedFlag(GodFlag.YELLOW7_LOWER);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L, ctx));
        engine.stopReel(0, constantRng(1), ctx);
        engine.stopReel(1, constantRng(1), ctx);
        engine.stopReel(2, constantRng(1), ctx);
        assertEquals(GodSpec.Z_ZONE_GAMES, engine.getStateSnapshot().zZoneRemaining);
        assertEquals(1, engine.getStateSnapshot().zZoneYellowStreak);
        for (int t = 0; t < 10; t += 2) engine.processPayoutTick(t);

        // YELLOW7_DIAG immediately breaks through into Z-GAME (+1 GG stock)
        engine.setDebugForcedFlag(GodFlag.YELLOW7_DIAG);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 20_000L, ctx));
        engine.stopReel(0, constantRng(1), ctx);
        engine.stopReel(1, constantRng(1), ctx);
        engine.stopReel(2, constantRng(1), ctx);
        assertEquals(GodState.Phase.Z_GAME, engine.getStateSnapshot().phase);
        assertEquals(1, engine.getStateSnapshot().ggStockCount);
        assertTrue(ctx.bgms.contains(SlotSound.GOD_Z_BGM));
        for (int t = 0; t < 40; t += 2) engine.processPayoutTick(t);

        // Z-GAME Yellow 7 awards +1 stock and keeps Z-GAME going
        engine.setDebugForcedFlag(GodFlag.YELLOW7_LOWER);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 30_000L, ctx));
        engine.stopReel(0, constantRng(1), ctx);
        engine.stopReel(1, constantRng(1), ctx);
        engine.stopReel(2, constantRng(1), ctx);
        assertEquals(GodState.Phase.Z_GAME, engine.getStateSnapshot().phase);
        assertEquals(2, engine.getStateSnapshot().ggStockCount);
        assertTrue(ctx.sounds.contains(SlotSound.GOD_ZGAME_STOCK));
        for (int t = 0; t < 10; t += 2) engine.processPayoutTick(t);

        // MISS ends Z-GAME and starts GG with remaining stocks
        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 40_000L, ctx));
        engine.stopReel(0, constantRng(1), ctx);
        engine.stopReel(1, constantRng(1), ctx);
        GodEngine.StopResult endZ = engine.stopReel(2, constantRng(1), ctx);
        assertTrue(endZ.ggTriggered());
        assertEquals(GodState.Phase.GG, engine.getStateSnapshot().phase);
        assertEquals(1, engine.getStateSnapshot().ggStockCount);
    }

    @Test
    void godFlagTriggersBlackoutFreezeAndAwardsGodStage50GPlusThreeSets() {
        GodState state = new GodState();
        state.coin = 10;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());
        RecordingContext ctx = new RecordingContext();

        engine.setDebugForcedFlag(GodFlag.GOD);
        assertEquals(GodEngine.StartResult.FREEZING, engine.start(constantRng(0), 10_000L, ctx));
        assertTrue(engine.isFreezeActive());
        assertTrue(engine.needsHighFrameRate());

        for (int t = 0; t < GodSpec.FREEZE_DURATION_TICKS; t++) {
            engine.tick(t, 10_000L + t * 50L, ctx);
        }
        assertFalse(engine.isFreezeActive());
        assertTrue(engine.getReel(0).isRunning());

        engine.stopReel(0, constantRng(1), ctx);
        engine.stopReel(1, constantRng(1), ctx);
        GodEngine.StopResult result = engine.stopReel(2, constantRng(1), ctx);

        assertTrue(result.godAligned());
        assertTrue(result.ggTriggered());
        GodState snap = engine.getStateSnapshot();
        assertEquals(GodState.Phase.GG, snap.phase);
        assertEquals(GodStage.GG_GOD, snap.stage);
        assertEquals(GodSpec.GG_GAMES, snap.ggRemainingGames);
        assertEquals(3, snap.ggStockCount); // GOD Stage 50G + 3 sets = 4 sets total
        assertTrue(snap.ggLoopRate >= 50);
        assertTrue(ctx.bgms.contains(SlotSound.GOD_STAGE_BGM));
    }

    @Test
    void red7EntersPlanetarySggAndLoopsThrough3GRetryZone() {
        GodState state = new GodState();
        state.coin = 40;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());
        RecordingContext ctx = new RecordingContext();

        engine.setDebugForcedFlag(GodFlag.RED7);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L, ctx));
        assertArrayEquals(new int[]{9, 9, 9}, engine.getStateSnapshot().lcdDigits, "RED7 shows S-S-S on LCD");
        engine.stopReel(0, constantRng(1), ctx);
        engine.stopReel(1, constantRng(1), ctx);
        GodEngine.StopResult res = engine.stopReel(2, constantRng(1), ctx);

        assertTrue(res.sggTriggered());
        GodState sggState = engine.getStateSnapshot();
        assertEquals(GodState.Phase.SGG, sggState.phase);
        assertEquals(1, sggState.sggSetCount);
        assertTrue(sggState.sggRemaining >= 10);
        assertTrue(ctx.bgms.contains(SlotSound.GOD_SGG_BGM));
        for (int t = 0; t < 10; t += 2) engine.processPayoutTick(t);

        // Drain SGG down to 0 -> enters SGG_RETRY (3G)
        while (engine.getStateSnapshot().phase == GodState.Phase.SGG) {
            engine.setDebugForcedFlag(GodFlag.MISS);
            engine.start(constantRng(1), 20_000L + engine.getGameCount() * 5_000L, ctx);
            engine.stopReel(0, constantRng(1), ctx);
            engine.stopReel(1, constantRng(1), ctx);
            engine.stopReel(2, constantRng(1), ctx);
        }
        assertEquals(GodState.Phase.SGG_RETRY, engine.getStateSnapshot().phase);
        assertEquals(GodSpec.SGG_RETRY_GAMES, engine.getStateSnapshot().sggRetryRemaining);

        // SGG_RETRY with rng=0 (< 40%) locks S-S-S and loops into SGG set 2
        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 999_000L, ctx));
        assertArrayEquals(new int[]{9, 9, 9}, engine.getStateSnapshot().lcdDigits);
        engine.stopReel(0, constantRng(0), ctx);
        engine.stopReel(1, constantRng(0), ctx);
        GodEngine.StopResult retryWin = engine.stopReel(2, constantRng(0), ctx);
        assertTrue(retryWin.sggTriggered());
        assertEquals(GodState.Phase.SGG, engine.getStateSnapshot().phase);
        assertEquals(2, engine.getStateSnapshot().sggSetCount);
    }

    @Test
    void ggPushOrderNaviPays15WhenFollowedAndZeroWhenIgnored() {
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.GG;
        state.ggRemainingGames = 50;
        GodEngine engine = new GodEngine(GodMachineType.ID, 6, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.YELLOW7_NAVI);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(4), 10_000L));
        int[] navi = engine.getVisibleNaviOrder();
        assertNotNull(navi);

        for (int i = 0; i < 3; i++) {
            engine.handleSeatInput(false, false, false, false, true, 10_100L + i * 100L, MachineContext.NOOP);
            engine.handleSeatInput(false, false, false, false, false, 10_150L + i * 100L, MachineContext.NOOP);
        }
        assertEquals(SlotStatus.IDLE, engine.getStatus());
        assertEquals(15, engine.getPayOut());

        for (int t = 0; t < 40; t += 2) engine.processPayoutTick(t);
        assertEquals(0, engine.getPayOut());

        engine.setDebugForcedFlag(GodFlag.YELLOW7_NAVI);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(4), 20_000L));
        int[] navi2 = engine.getVisibleNaviOrder();
        assertNotNull(navi2);
        engine.stopReel(navi2[2], constantRng(1));
        engine.stopReel(navi2[1], constantRng(1));
        GodEngine.StopResult missNavi = engine.stopReel(navi2[0], constantRng(1));
        assertFalse(missNavi.naviMatched());
        assertEquals(0, missNavi.payoutCoins());
    }

    @Test
    void lcdDigitsLockPerStopAndNeverChangeOnThirdStop() {
        GodState state = new GodState();
        state.coin = 30;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(new Random(42L), 10_000L));
        engine.stopReel(0, new Random(1L));
        int d0 = engine.getStateSnapshot().lcdDigits[0];

        engine.stopReel(1, new Random(2L));
        assertEquals(d0, engine.getStateSnapshot().lcdDigits[0]);
        int d1 = engine.getStateSnapshot().lcdDigits[1];

        engine.stopReel(2, new Random(3L));
        int[] fin = engine.getStateSnapshot().lcdDigits;
        assertEquals(d0, fin[0]);
        assertEquals(d1, fin[1]);
        assertFalse(fin[0] == fin[1] && fin[1] == fin[2]);

        // G-ZONE continuation with 3 stock -> pre-locks V-V-V (8-8-8)
        GodState gzState = new GodState();
        gzState.coin = 20;
        gzState.phase = GodState.Phase.G_ZONE;
        gzState.gZoneRemaining = 1;
        gzState.ggStockCount = 3;
        GodEngine gzEngine = new GodEngine(GodMachineType.ID, 1, gzState, new SlotStats());

        gzEngine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, gzEngine.start(constantRng(0), 10_000L));
        gzEngine.stopReel(0, constantRng(1));
        assertEquals(8, gzEngine.getStateSnapshot().lcdDigits[0]);
        gzEngine.stopReel(1, constantRng(1));
        assertEquals(8, gzEngine.getStateSnapshot().lcdDigits[1]);
        GodEngine.StopResult gzRes = gzEngine.stopReel(2, constantRng(1));
        assertTrue(gzRes.ggTriggered());
        assertArrayEquals(new int[]{8, 8, 8}, gzEngine.getStateSnapshot().lcdDigits);
    }

    @Test
    void penaltyOnPlannedWinCancelsWinWithoutChangingFirstStoppedDigit() {
        GodState state = new GodState();
        state.coin = 20;
        state.prequelRemainingGames = 1;
        state.prequelToZZone = false;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 10_000L));
        int plannedDigit = engine.getStateSnapshot().lcdDigits[2];

        GodEngine.StopResult r1 = engine.stopReel(2, constantRng(1));
        assertTrue(r1.penaltyTriggered());
        assertEquals(plannedDigit, engine.getStateSnapshot().lcdDigits[2]);

        engine.stopReel(1, constantRng(1));
        GodEngine.StopResult r3 = engine.stopReel(0, constantRng(1));
        assertFalse(r3.ggTriggered());
        int[] digits = engine.getStateSnapshot().lcdDigits;
        assertEquals(plannedDigit, digits[2]);
        assertFalse(digits[0] == digits[1] && digits[1] == digits[2]);
    }

    @Test
    void midSpinAndFreezePersistenceAndLegacyJsonCompatWork() {
        GodMachineType type = new GodMachineType();
        // Legacy JSON with old ARGOS / LOW / G_STOP values must load cleanly
        String legacyJson = "{\"gamesSinceLastGg\":300,\"phase\":\"G_STOP\",\"mode\":\"LOW\",\"stage\":\"ARGOS\"}";
        GodState legacy = GodState.fromState(20, 0, 0, 50, legacyJson);
        assertEquals(GodState.Phase.Z_ZONE, legacy.phase);
        assertEquals(GodMode.LOW_A, legacy.mode);
        assertEquals(GodStage.APOLLO, legacy.stage);

        // Mid-spin reload
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.GG;
        state.ggRemainingGames = 40;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.YELLOW7_NAVI);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 10_000L));
        int[] order = engine.getVisibleNaviOrder();
        assertNotNull(order);
        assertTrue(engine.stopReel(order[0], constantRng(1)).accepted());

        MachineSnapshot snap = engine.snapshot();
        GodEngine restored = (GodEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(), snap.gameCount(), snap.stateJson(), snap.stats());
        assertEquals(SlotStatus.PLAYING, restored.getStatus());
        assertTrue(restored.getReel(order[0]).isStopped());
        assertFalse(restored.getReel(order[1]).isStopped());
        assertArrayEquals(order, restored.getVisibleNaviOrder());

        assertTrue(restored.stopReel(order[1], constantRng(1)).accepted());
        GodEngine.StopResult stop3 = restored.stopReel(order[2], constantRng(1));
        assertTrue(stop3.allStopped());
        assertEquals(15, stop3.payoutCoins());
    }

    @Test
    void processWaitTickWaitsWhilePayoutRemains() {
        GodState state = new GodState();
        state.coin = 20;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        engine.stopReel(2, constantRng(1));

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.WAITING, engine.start(constantRng(1), 11_000L));
        engine.addPayout(4);
        assertEquals(GodEngine.StartResult.WAITING, engine.processWaitTick(constantRng(1), 20_000L, MachineContext.NOOP));
        for (int t = 0; t < 10; t += 2) engine.processPayoutTick(t);
        assertEquals(GodEngine.StartResult.STARTED, engine.processWaitTick(constantRng(1), 20_500L, MachineContext.NOOP));
    }

    @Test
    void godUsesDedicatedSeAndBgmInsteadOfJugglerSharedSounds() {
        GodEngine engine = new GodEngine(1);
        engine.addPayout(10);
        RecordingContext ctx = new RecordingContext();
        for (int t = 0; t < 20; t += 2) {
            engine.tick(t, 1_000L + t * 50L, ctx);
        }
        assertTrue(ctx.sounds.contains(SlotSound.GOD_PAYOUT_TICK));
        assertFalse(ctx.sounds.contains(SlotSound.PAYOUT_TICK));

        engine.setDebugForcedFlag(GodFlag.MISS);
        engine.handleClick(20, 110, false, 10_000L, ctx); // START_LEVER
        engine.handleClick(40, 110, false, 10_100L, ctx); // STOP_LEFT
        engine.handleClick(64, 110, false, 10_200L, ctx); // STOP_CENTER
        engine.handleClick(88, 110, false, 10_300L, ctx); // STOP_RIGHT

        assertEquals(4, ctx.swings.get());
        assertTrue(ctx.sounds.contains(SlotSound.GOD_LEVER) || ctx.sounds.contains(SlotSound.GOD_LEVER_DELAYED));
        assertTrue(ctx.sounds.contains(SlotSound.GOD_STOP_1));
        assertTrue(ctx.sounds.contains(SlotSound.GOD_STOP_2));
        assertTrue(ctx.sounds.contains(SlotSound.GOD_STOP_3));
        assertFalse(ctx.sounds.contains(SlotSound.START));
        assertFalse(ctx.sounds.contains(SlotSound.CLICK_CHORD));
    }

    @Test
    void rendererSupportsAllStagesZeroDigitAndNonOverlappingButtons() {
        GodMachineType type = new GodMachineType();
        assertEquals(GodMachineType.ID, type.id());
        assertTrue(type.glowingFrame());

        for (GodStage stage : GodStage.values()) {
            GodState st = new GodState();
            st.stage = stage;
            st.lcdDigits = new int[]{0, 7, 9};
            st.history = "YBWGR";
            GodEngine eng = new GodEngine(GodMachineType.ID, 6, st, new SlotStats());
            byte[] bytes = type.renderer().render(eng, 12L, -1, -1);
            assertEquals(128 * 128, bytes.length);
        }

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
    void specProbabilitiesMatchKamigamiNoKisekiOrderOfMagnitude() {
        Random rng = new Random(2026L);
        int trials = 163_840; // 10 x 16384
        int gods = 0;
        int red7s = 0;
        int gaiaBells = 0;
        for (int i = 0; i < trials; i++) {
            GodFlag f = GodSpec.drawFlag(rng, 1);
            if (f == GodFlag.GOD) gods++;
            else if (f == GodFlag.RED7) red7s++;
            else if (f == GodFlag.GAIA_BELL) gaiaBells++;
        }
        assertTrue(gods >= 2 && gods <= 30, "GOD hits expected ~10, got " + gods);
        assertTrue(red7s >= 8 && red7s <= 60, "RED7 hits expected ~25, got " + red7s);
        assertTrue(gaiaBells >= 3500 && gaiaBells <= 5200, "GAIA_BELL hits expected ~4357, got " + gaiaBells);
    }

    @Test
    void ceilingLoopRateIsNotRerolledOnStopAndSurvivesReload() {
        GodMachineType type = new GodMachineType();
        GodState state = new GodState();
        state.coin = 20;
        state.gamesSinceLastGg = GodSpec.CEILING_GAMES - 1;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        // rng=400 -> drawCeilingReward returns 80% loop
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(400), 10_000L));
        int[] plannedDigits = engine.getStateSnapshot().lcdDigits;
        assertEquals(plannedDigits[0], plannedDigits[1]);
        assertEquals(plannedDigits[1], plannedDigits[2]);

        // Reload mid-spin and stop with rng=0 (which would return -1 / Z-ZONE if re-rolled!)
        MachineSnapshot snap = engine.snapshot();
        GodEngine restored = (GodEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(), snap.gameCount(), snap.stateJson(), snap.stats());
        restored.stopReel(0, constantRng(0));
        restored.stopReel(1, constantRng(0));
        GodEngine.StopResult r3 = restored.stopReel(2, constantRng(0));
        assertTrue(r3.ggTriggered());
        assertEquals(80, restored.getStateSnapshot().ggLoopRate);
    }

    @Test
    void ceilingTakesPrecedenceOverPrequelForBothLcdAndSettlement() {
        GodState state = new GodState();
        state.coin = 20;
        state.gamesSinceLastGg = GodSpec.CEILING_GAMES - 1;
        state.prequelRemainingGames = 2; // prequel would not trigger yet, but ceiling is reached now
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(400), 10_000L));
        int[] digits = engine.getStateSnapshot().lcdDigits;
        assertTrue(digits[0] == digits[1] && digits[1] == digits[2], "LCD must pre-align on ceiling even during prequel");

        engine.stopReel(0, constantRng(0));
        engine.stopReel(1, constantRng(0));
        GodEngine.StopResult r3 = engine.stopReel(2, constantRng(0));
        assertTrue(r3.ggTriggered());
        assertEquals(80, engine.getStateSnapshot().ggLoopRate);
    }

    @Test
    void gZoneZeusFreeContinueDisplays7For4StocksWithoutConsuming() {
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.G_ZONE;
        state.gZoneRemaining = 1;
        state.ggStockCount = 4;
        state.zeusMode = true;
        state.ggStockAddedThisSet = true; // free continuation without consuming stock
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(0), 10_000L));
        assertArrayEquals(new int[]{7, 7, 7}, engine.getStateSnapshot().lcdDigits);

        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        GodEngine.StopResult r3 = engine.stopReel(2, constantRng(1));
        assertTrue(r3.ggTriggered());
        assertEquals(4, engine.getStateSnapshot().ggStockCount);
    }

    @Test
    void gaiaHistoryWinRequiresMatchingGaiaNaviAndPreservesStoppedDigitsOnMiss() {
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.GAIA;
        state.stage = GodStage.GAIA_STAGE;
        state.gaiaRemainingGames = 5;
        state.history = "BBBB"; // + 'W' (Gaia Bell) => 5-streak => 100% history win if navi matched
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.GAIA_BELL);
        // rng=9999 avoids direct win (directProb=500), hits histProb=10000
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(9999), 10_000L));
        int[] navi = engine.getVisibleNaviOrder();
        assertNotNull(navi);
        assertEquals(2, navi[0]); // Right 1st

        // Player intentionally stops left reel (0) first -> misses Gaia navi!
        engine.stopReel(0, constantRng(9999));
        int lockedFirst = engine.getStateSnapshot().lcdDigits[0];
        engine.stopReel(1, constantRng(9999));
        GodEngine.StopResult r3 = engine.stopReel(2, constantRng(9999));

        assertFalse(r3.naviMatched());
        assertFalse(r3.ggTriggered());
        assertFalse(r3.zZoneTriggered());
        assertEquals(GodState.Phase.GAIA, engine.getStateSnapshot().phase);
        int[] fin = engine.getStateSnapshot().lcdDigits;
        assertEquals(lockedFirst, fin[0]);
        assertFalse(fin[0] == fin[1] && fin[1] == fin[2]);
    }

    @Test
    void waitingDeadlinePersistsAcrossReload() {
        GodMachineType type = new GodMachineType();
        GodState state = new GodState();
        state.coin = 20;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.MISS);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        engine.stopReel(2, constantRng(1));

        // Request next spin 1s later -> enters WAITING until 14_100ms
        assertEquals(GodEngine.StartResult.WAITING, engine.start(constantRng(1), 11_000L));
        MachineSnapshot snap = engine.snapshot();
        GodEngine restored = (GodEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(), snap.gameCount(), snap.stateJson(), snap.stats());

        assertEquals(SlotStatus.WAITING, restored.getStatus());
        // Still before deadline -> must keep waiting
        assertEquals(GodEngine.StartResult.WAITING, restored.processWaitTick(constantRng(1), 12_000L, MachineContext.NOOP));
        // Past deadline -> starts queued spin
        assertEquals(GodEngine.StartResult.STARTED, restored.processWaitTick(constantRng(1), 14_500L, MachineContext.NOOP));
    }

    @Test
    void legacyGStopRemainingMigratesOnlyForGStopPhase() {
        String legacyGStop = "{\"phase\":\"G_STOP\",\"gStopRemaining\":3}";
        GodState migrated = GodState.fromState(20, 0, 0, 10, legacyGStop);
        assertEquals(GodState.Phase.Z_ZONE, migrated.phase);
        assertEquals(3, migrated.zZoneRemaining);

        String currentZZoneZero = "{\"phase\":\"Z_ZONE\",\"zZoneRemaining\":0,\"gStopRemaining\":3}";
        GodState current = GodState.fromState(20, 0, 0, 10, currentZZoneZero);
        assertEquals(GodState.Phase.Z_ZONE, current.phase);
        assertEquals(0, current.zZoneRemaining);
    }

    @Test
    void reelStopOffsetsMatchLowerUpperAndRisingDiagonal() {
        GodState state = new GodState();
        state.coin = 30;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        // YELLOW7_LOWER -> bottom row (offset 0)
        engine.setDebugForcedFlag(GodFlag.YELLOW7_LOWER);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        engine.stopReel(2, constantRng(1));
        for (int i = 0; i < 3; i++) {
            assertEquals(GodSymbol.YELLOW7, engine.getReel(i).getPattern(0));
        }

        for (int t = 0; t < 40; t += 2) engine.processPayoutTick(t);
        // BLUE7_UPPER -> top row (offset 2)
        engine.setDebugForcedFlag(GodFlag.BLUE7_UPPER);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 20_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        engine.stopReel(2, constantRng(1));
        for (int i = 0; i < 3; i++) {
            assertEquals(GodSymbol.BLUE7, engine.getReel(i).getPattern(2));
        }

        for (int t = 0; t < 40; t += 2) engine.processPayoutTick(t);
        // YELLOW7_DIAG -> rising diagonal (left=0 bottom, center=1 mid, right=2 top)
        engine.setDebugForcedFlag(GodFlag.YELLOW7_DIAG);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 30_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        engine.stopReel(2, constantRng(1));
        assertEquals(GodSymbol.YELLOW7, engine.getReel(0).getPattern(0));
        assertEquals(GodSymbol.YELLOW7, engine.getReel(1).getPattern(1));
        assertEquals(GodSymbol.YELLOW7, engine.getReel(2).getPattern(2));
    }

    @Test
    void sggGodShowsStockBannerInsteadOfGodStage() {
        GodState state = new GodState();
        state.coin = 20;
        state.phase = GodState.Phase.SGG;
        state.stage = GodStage.SGG_MOON;
        state.sggRemaining = 10;
        state.ggStockCount = 1;
        GodEngine engine = new GodEngine(GodMachineType.ID, 1, state, new SlotStats());

        engine.setDebugForcedFlag(GodFlag.GOD);
        assertEquals(GodEngine.StartResult.STARTED, engine.start(constantRng(1), 10_000L));
        engine.stopReel(0, constantRng(1));
        engine.stopReel(1, constantRng(1));
        GodEngine.StopResult r3 = engine.stopReel(2, constantRng(1));

        assertTrue(r3.godAligned());
        assertEquals(GodState.Phase.SGG, engine.getStateSnapshot().phase);
        assertEquals(5, engine.getStateSnapshot().ggStockCount);
        assertTrue(engine.getBannerText().contains("+4 STOCK"));
        assertFalse(engine.getBannerText().contains("GOD STAGE"));
    }

    @Test
    void rendererDrawsJupiterJGlyphWithoutBlanking() {
        GodState st = new GodState();
        st.phase = GodState.Phase.SGG;
        st.stage = GodStage.SGG_JUPITER;
        st.sggRemaining = 100;
        GodEngine jupiter = new GodEngine(GodMachineType.ID, 6, st, new SlotStats());

        GodState st2 = new GodState();
        st2.phase = GodState.Phase.SGG;
        st2.stage = GodStage.SGG_MOON;
        st2.sggRemaining = 100;
        GodEngine moon = new GodEngine(GodMachineType.ID, 6, st2, new SlotStats());

        GodScreenRenderer renderer = new GodScreenRenderer();
        byte[] jupBytes = renderer.render(jupiter, 1L, -1, -1);
        byte[] moonBytes = renderer.render(moon, 1L, -1, -1);
        assertEquals(128 * 128, jupBytes.length);
        assertFalse(java.util.Arrays.equals(jupBytes, moonBytes));
    }
}
