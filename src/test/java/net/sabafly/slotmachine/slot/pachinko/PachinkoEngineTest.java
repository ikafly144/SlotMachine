// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.OverlayMob;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class PachinkoEngineTest {

    @Test
    void lendAndCashoutConvertMedalsAndBallsWhilePreservingRemainder() {
        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 2, new PachinkoState(), new SlotStats(), () -> 5
        );

        engine.addMedals(10);
        assertEquals(50, engine.getPayOut());
        for (int t = 0; t < 20; t++) {
            engine.tickWithRandom(t, new Random(1), MachineContext.NOOP);
        }
        assertEquals(50, engine.getCredit());
        assertEquals(0, engine.getPayOut());

        PachinkoState st = new PachinkoState();
        st.coin = 100;
        st.tray = 27;
        PachinkoEngine cashEngine = new PachinkoEngine(
                PachinkoMachineType.ID, 2, st, new SlotStats(), () -> 5
        );

        CashoutResult result = cashEngine.tryCashOut();
        assertNotNull(result);
        assertEquals(127, result.coins());
        assertEquals(100, result.creditCoins());
        assertEquals(27, result.trayCoins());
        assertEquals(0, cashEngine.getCredit());
        assertEquals(0, cashEngine.getTray());

        cashEngine.restoreCashedOutCoins(result.creditCoins(), result.trayCoins());
        assertEquals(100, cashEngine.getCredit());
        assertEquals(27, cashEngine.getTray());
    }

    @Test
    void seatControlsSwitchTwoLanesAndTriggerLeftShootWarningInNormalMode() {
        assertEquals(2, PachinkoState.ShootLane.values().length, "Only LEFT and RIGHT lanes should exist");

        PachinkoState st = new PachinkoState();
        st.coin = 50;
        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 2, st, new SlotStats(), () -> 5
        );
        assertTrue(engine.supportsSeating());
        assertTrue(engine.useCompactTray());

        engine.onSeatChanged(true);
        assertEquals(PachinkoState.ShootLane.LEFT, engine.getStateSnapshot().shootLane);

        engine.handleSeatInput(false, true, false, MachineContext.NOOP);
        assertEquals(PachinkoState.ShootLane.RIGHT, engine.getStateSnapshot().shootLane);
        engine.handleSeatInput(false, false, false, MachineContext.NOOP);
        engine.handleSeatInput(true, false, false, MachineContext.NOOP);
        assertEquals(PachinkoState.ShootLane.LEFT, engine.getStateSnapshot().shootLane);
        engine.handleSeatInput(false, false, false, MachineContext.NOOP);
        engine.handleSeatInput(false, true, false, MachineContext.NOOP);
        assertEquals(PachinkoState.ShootLane.RIGHT, engine.getStateSnapshot().shootLane);

        // Shooting RIGHT during NORMAL mode triggers Left-Shoot Warning
        engine.handleSeatInput(false, false, true, MachineContext.NOOP);
        engine.tickWithRandom(0, new Random(1), MachineContext.NOOP);
        assertTrue(engine.getStateSnapshot().leftShootWarningTicks > 0, "Right-shoot in NORMAL mode must trigger left-shoot warning");
        assertTrue(engine.getOverlayLines(0).stream()
                .anyMatch(l -> l.id().equals("callout") && l.text() != null));

        engine.onSeatChanged(false);
        assertFalse(engine.getStateSnapshot().shooting);
        assertFalse(engine.getStateSnapshot().seated);
    }

    @Test
    void fiveLineMissValidationPreventsFalseReachAndFalseAlignments() {
        Random rng = new Random(2026);
        for (int i = 0; i < 200; i++) {
            int[] idx = PachinkoStaging.computeTargetIndices(rng, false, false, 1 + (i % 9), PachinkoStaging.PayLine.CENTER);
            assertFalse(PachinkoStaging.hasAnyFiveLineReach(idx[0], idx[2]),
                    "Non-reach miss must never match col0 & col2 on any of the 5 visual lines");
            assertFalse(PachinkoStaging.hasAnyFiveLineWin(idx[0], idx[1], idx[2]),
                    "Non-reach miss must never align 3-in-a-row on any of the 5 visual lines");
        }

        for (int i = 0; i < 200; i++) {
            PachinkoStaging.PayLine line = PachinkoStaging.PayLine.values()[i % 3];
            int digit = 1 + (i % 9);
            int[] idx = PachinkoStaging.computeTargetIndices(rng, false, true, digit, line);
            assertTrue(PachinkoStaging.evaluateReachLines(idx[0], idx[2]).contains(line));
            assertFalse(PachinkoStaging.hasAnyFiveLineWin(idx[0], idx[1], idx[2]),
                    "Reach miss must never complete 3-in-a-row on any of the 5 visual lines");
        }

        assertEquals(2, PachinkoStaging.evaluateReachLines(6, 7).size());
        assertTrue(PachinkoStaging.digitTier(7) > PachinkoStaging.digitTier(3));
        assertTrue(PachinkoStaging.digitTier(3) > PachinkoStaging.digitTier(5));
        assertTrue(PachinkoStaging.digitTier(5) > PachinkoStaging.digitTier(4));
    }

    @Test
    void forcedWitherVictoryRunsSmoothStopReachAnnounceSkullCombatVirtualMobsAndCutIn() {
        Random rng = new Random(99);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedJackpot(PachinkoSpec.SMALL_ROUNDS, true, false, false, false));
        st.shootLane = PachinkoState.ShootLane.RIGHT;
        st.shooting = true;

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );

        List<String> spawnedParticles = new ArrayList<>();
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) {}
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {}
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
            @Override public void spawnParticle(String particleKey, double r, double u, double f, int c, double s, double sp) {
                spawnedParticles.add(particleKey);
            }
        };

        Set<PachinkoState.Phase> visited = EnumSet.noneOf(PachinkoState.Phase.class);
        boolean sawSmoothStopping = false;
        boolean sawWskelMob = false;
        boolean sawMannequinAllyMob = false;
        boolean triggeredPushViaSpace = false;
        boolean enteredSt = false;

        for (int t = 0; t < 3000; t++) {
            engine.tickWithRandom(t, rng, ctx);
            PachinkoState cur = engine.getStateSnapshot();
            visited.add(cur.phase);

            if (cur.reelStopping[0] || cur.reelStopping[1] || cur.reelStopping[2]) {
                sawSmoothStopping = true;
            }

            List<OverlayMob> mobs = engine.getOverlayMobs(t);
            for (OverlayMob mob : mobs) {
                assertTrue(mob.scale() < 0.5f, "All virtual mobs must be scaled small, got " + mob.scale());
                if ("wither_skeleton".equals(mob.entityKey())) {
                    sawWskelMob = true;
                }
                if ("mannequin".equals(mob.entityKey())) {
                    sawMannequinAllyMob = true;
                }
            }

            if ((cur.phase == PachinkoState.Phase.EQUIP_ACQUIRE
                    || cur.phase == PachinkoState.Phase.WITHER_SUMMON
                    || cur.phase == PachinkoState.Phase.BATTLE_CLASH
                    || cur.phase == PachinkoState.Phase.CUT_IN)
                    && cur.leftShootWarningTicks == 0) {
                assertTrue(engine.getOverlayLines(t).stream()
                        .filter(l -> l.id().equals("callout"))
                        .allMatch(l -> l.text() == null),
                        "Explanatory callout prose should be absent in phase " + cur.phase);
            }

            if (cur.phase == PachinkoState.Phase.PUSH_CHANCE && !triggeredPushViaSpace) {
                engine.handleSeatInput(false, false, true, ctx);
                triggeredPushViaSpace = true;
                assertEquals(PachinkoState.Phase.BATTLE_FINISHER, engine.getStateSnapshot().phase);
            }

            if (visited.contains(PachinkoState.Phase.JACKPOT_ROUND)
                    && cur.mode == PachinkoState.Mode.ST
                    && cur.stRemaining > 0) {
                enteredSt = true;
                break;
            }
        }

        assertTrue(sawSmoothStopping, "Reels must decelerate smoothly via reelStopping");
        assertTrue(visited.contains(PachinkoState.Phase.SKULL_COLLECT), "Multi-skull jackpot must visit SKULL_COLLECT");
        assertTrue(sawWskelMob, "SKULL_COLLECT must spawn scaled Wither Skeleton virtual mob");
        assertTrue(visited.contains(PachinkoState.Phase.REACH_ANNOUNCE), "Reach must pause in REACH_ANNOUNCE before EQUIP_ACQUIRE");
        assertTrue(visited.contains(PachinkoState.Phase.EQUIP_ACQUIRE));
        assertTrue(visited.contains(PachinkoState.Phase.WITHER_SUMMON));
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_CLASH));
        assertTrue(sawMannequinAllyMob, "AllyType.PLAYER must render via scaled MANNEQUIN virtual mob");
        assertTrue(visited.contains(PachinkoState.Phase.CUT_IN));
        assertTrue(triggeredPushViaSpace);
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_FINISHER));
        assertTrue(enteredSt);
        assertTrue(spawnedParticles.contains("soul_fire_flame"));
        assertTrue(spawnedParticles.contains("firework"));
    }

    @Test
    void roundPromotionUpgradesFourRoundsToTenRounds() {
        Random rng = new Random(55);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, false, true));

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );

        boolean sawInitial4R = false;
        boolean sawPromotePhase = false;
        boolean sawPromoted10R = false;

        for (int t = 0; t < 1600; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == PachinkoState.Phase.JACKPOT_INTRO && cur.jackpotTotalRounds == PachinkoSpec.SMALL_ROUNDS) {
                sawInitial4R = true;
            }
            if (cur.phase == PachinkoState.Phase.ROUND_PROMOTE) {
                sawPromotePhase = true;
            }
            if (cur.phase == PachinkoState.Phase.JACKPOT_ROUND && cur.jackpotTotalRounds == PachinkoSpec.BIG_ROUNDS) {
                sawPromoted10R = true;
                break;
            }
        }

        assertTrue(sawInitial4R, "Promoted 10R should initially display 4R BONUS");
        assertTrue(sawPromotePhase, "Promoted 10R must visit ROUND_PROMOTE");
        assertTrue(sawPromoted10R, "Promoted 10R must enter JACKPOT_ROUND with 10 rounds");
    }

    @Test
    void missReachVisitsDefeatCooldownBeforeReturningToIdle() {
        Random rng = new Random(33);
        PachinkoState st = new PachinkoState();
        st.coin = 100;
        st.hesoReserves.add(PachinkoStaging.createForcedMissReach());

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
        );

        boolean sawDefeat = false;
        boolean sawCooldown = false;
        boolean returnedToIdle = false;

        for (int t = 0; t < 1500; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == PachinkoState.Phase.BATTLE_DEFEAT) sawDefeat = true;
            if (cur.phase == PachinkoState.Phase.DEFEAT_COOLDOWN) sawCooldown = true;
            if (sawCooldown && cur.phase == PachinkoState.Phase.IDLE) {
                returnedToIdle = true;
                break;
            }
        }

        assertTrue(sawDefeat);
        assertTrue(sawCooldown, "Miss defeat must pause in DEFEAT_COOLDOWN before IDLE");
        assertTrue(returnedToIdle);
    }

    @Test
    void cutInKeepsEntitiesStationaryAndEmitsClimaxAuraParticles() {
        PachinkoState st = new PachinkoState();
        st.phase = PachinkoState.Phase.CUT_IN;
        st.phaseTicks = 0;
        st.allyJoined = true;
        st.currentAlly = PachinkoStaging.AllyType.IRON_GOLEM;
        st.currentCutIn = PachinkoStaging.CutInColor.GOLD;

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
        );

        List<String> auraParticles = new ArrayList<>();
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) {}
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {}
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
            @Override public void spawnParticle(String particleKey, double r, double u, double f, int c, double s, double sp) {
                if (Math.abs(r - (-0.34)) < 0.05) {
                    auraParticles.add(particleKey);
                }
            }
        };

        Random rng = new Random(11);
        for (int t = 0; t < 16; t++) {
            engine.tickWithRandom(t, rng, ctx);
            assertTrue(engine.getOverlayItems(t).stream()
                    .noneMatch(i -> "player_head".equals(i.itemKey())),
                    "CUT_IN must use map-drawn face and not spawn a moving player_head item");
            List<OverlayMob> mobs = engine.getOverlayMobs(t);
            assertEquals(1, mobs.size());
            assertEquals(-0.34, mobs.get(0).rightOffset(), 0.001,
                    "Virtual ally mob must stay stationary at front-left corner during CUT_IN");
        }
        assertTrue(auraParticles.contains("electric_spark"), "GOLD CUT_IN must emit electric_spark aura on virtual ally");
        assertTrue(auraParticles.contains("end_rod"), "GOLD CUT_IN must emit end_rod aura on virtual ally");
    }

    @Test
    void pseudoContinuousStartsFromZeroSkullsAndNeverStopsReels() {
        Random rng = new Random(71);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, false, false));

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );

        List<Integer> skullStepsSeenInCollect = new ArrayList<>();
        boolean sawZeroSkullsBeforeFirstDrop = false;
        boolean enteredReachAfterThirdSkull = false;

        for (int t = 0; t < 800; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == PachinkoState.Phase.SKULL_COLLECT) {
                assertFalse(cur.reelStopped[0], "Left reel must keep spinning during SKULL_COLLECT");
                assertFalse(cur.reelStopped[1], "Center reel must keep spinning during SKULL_COLLECT");
                assertFalse(cur.reelStopped[2], "Right reel must keep spinning during SKULL_COLLECT");
                if (cur.phaseTicks == 1 && cur.skullStep == 0) {
                    sawZeroSkullsBeforeFirstDrop = true;
                    assertTrue(engine.getOverlayItems(t).isEmpty(), "Before 1st skull drop, 0 skull items should show");
                }
                if (skullStepsSeenInCollect.isEmpty() || skullStepsSeenInCollect.get(skullStepsSeenInCollect.size() - 1) != cur.skullStep) {
                    skullStepsSeenInCollect.add(cur.skullStep);
                }
            } else if (cur.phase == PachinkoState.Phase.REACH_ANNOUNCE) {
                assertEquals(3, cur.skullStep);
                enteredReachAfterThirdSkull = true;
                break;
            }
        }

        assertTrue(sawZeroSkullsBeforeFirstDrop, "Pseudo-continuous must start from 0 skulls");
        assertEquals(List.of(0, 1, 2, 3), skullStepsSeenInCollect,
                "Skulls must progress 0 -> 1 -> 2 -> 3 across 3 Wither Skeleton battles");
        assertTrue(enteredReachAfterThirdSkull, "Must proceed to REACH_ANNOUNCE after collecting 3rd skull");
    }

    @Test
    void blackoutFreezeAwardsTenRoundsAndStWithParticles() {
        Random rng = new Random(17);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedBlackout());

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
        );

        Set<PachinkoState.Phase> visited = EnumSet.noneOf(PachinkoState.Phase.class);
        for (int t = 0; t < 400; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            visited.add(cur.phase);
            if (cur.phase == PachinkoState.Phase.JACKPOT_INTRO) {
                assertEquals(PachinkoSpec.BIG_ROUNDS, cur.jackpotTotalRounds);
                assertTrue(cur.jackpotEnterSt);
                break;
            }
        }
        assertTrue(visited.contains(PachinkoState.Phase.BLACKOUT));
        assertTrue(visited.contains(PachinkoState.Phase.JACKPOT_INTRO));
    }

    @Test
    void totemOfUndyingRevivalSpawnsTotemParticlesAndRestoresHp() {
        Random rng = new Random(77);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, true, false));

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 5, st, new SlotStats(), () -> 5
        );

        List<String> spawnedParticles = new ArrayList<>();
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) {}
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {}
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
            @Override public void spawnParticle(String particleKey, double r, double u, double f, int c, double s, double sp) {
                spawnedParticles.add(particleKey);
            }
        };

        Set<PachinkoState.Phase> visited = EnumSet.noneOf(PachinkoState.Phase.class);
        int hpOnRevivalEntry = -1;
        for (int t = 0; t < 3000; t++) {
            engine.tickWithRandom(t, rng, ctx);
            PachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == PachinkoState.Phase.REVIVAL && hpOnRevivalEntry < 0) {
                hpOnRevivalEntry = cur.playerHp;
            }
            visited.add(cur.phase);
            if (cur.phase == PachinkoState.Phase.JACKPOT_INTRO) {
                break;
            }
        }
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_DEFEAT));
        assertTrue(visited.contains(PachinkoState.Phase.REVIVAL));
        assertEquals(PachinkoState.MAX_PLAYER_HP, hpOnRevivalEntry,
                "Entering REVIVAL must immediately restore playerHp to MAX_PLAYER_HP");
        assertTrue(spawnedParticles.contains("totem_of_undying"));
    }

    @Test
    void snapshotAndStateJsonRoundTripPreserveReservesAndCutInFields() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        Random rng = new Random(7);
        PachinkoState st = new PachinkoState();
        st.coin = 120;
        st.tray = 300;
        st.gameCount = 44;
        st.shootLane = PachinkoState.ShootLane.RIGHT;
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 19;
        st.rushStreak = 4;
        st.hesoReserves.add(new PachinkoStaging.ReserveEntry(
                false, true, 0, false, PachinkoStaging.ReserveColor.RED, 2,
                PachinkoStaging.WeaponTier.CROSSBOW, PachinkoStaging.WitherAttack.BLUE_SKULL,
                PachinkoStaging.AllyType.WOLF, true, false, false, 3,
                PachinkoStaging.PayLine.DIAG_DOWN, PachinkoStaging.CutInColor.GOLD, false, false));
        st.denchuReserves.add(PachinkoStaging.createForcedBlackout());

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 6, st, new SlotStats(), () -> 5
        );
        engine.tickWithRandom(0, rng, MachineContext.NOOP);

        MachineSnapshot snap = engine.snapshot();
        PachinkoEngine restored = (PachinkoEngine) type.createEngine(
                snap.settingId(), snap.coin(), snap.tray(), snap.payOut(),
                snap.gameCount(), snap.stateJson(), snap.stats()
        );
        PachinkoState r = restored.getStateSnapshot();
        assertEquals(6, restored.getSettingId());
        assertEquals(4, r.rushStreak);
        assertEquals(PachinkoStaging.CutInColor.GOLD, r.hesoReserves.get(0).cutIn());
    }

    @Test
    void rendererProducesFull128x128MapBytesAndOverlaysAcrossAllPhases() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        for (PachinkoState.Phase phase : PachinkoState.Phase.values()) {
            PachinkoState st = new PachinkoState();
            st.phase = phase;
            st.phaseTicks = 12;
            st.skullStep = 3;
            st.digestingReserveColor = PachinkoStaging.ReserveColor.RED;
            st.currentCutIn = PachinkoStaging.CutInColor.RAINBOW;
            st.playerHp = 12;
            st.witherHp = 45;
            st.witherEffectTicks = 15;
            st.reelOffset = new double[]{1.35, 4.72, 7.85};
            st.reelStopped = new boolean[]{false, false, false};
            st.currentWeapon = PachinkoStaging.WeaponTier.FIREWORK_CROSSBOW;
            st.currentWitherAttack = PachinkoStaging.WitherAttack.WITHER_ARMOR;
            st.currentAlly = PachinkoStaging.AllyType.IRON_GOLEM;
            st.allyJoined = true;
            st.hesoReserves.add(PachinkoStaging.createForcedJackpot(10, true, false, false));
            PachinkoEngine engine = new PachinkoEngine(
                    PachinkoMachineType.ID, 6, st, new SlotStats(), () -> 5
            );
            byte[] bytes = type.renderer().render(engine, 12L, 50, 70);
            assertEquals(128 * 128, bytes.length, "Render failed for phase " + phase);
            assertFalse(engine.getOverlayLines(12L).isEmpty());
            assertNotNull(engine.getOverlayItems(12L));
            assertNotNull(engine.getOverlayMobs(12L));
        }
    }

    @Test
    void stRunoutDisplaysResultScreenThenResetsToNormalMode() {
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 1;
        st.rushStreak = 1;
        st.rushTotalPayout = 416;
        st.denchuReserves.add(new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.BLUE, 0,
                PachinkoStaging.WeaponTier.IRON_SWORD, PachinkoStaging.WitherAttack.BLACK_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 0,
                PachinkoStaging.PayLine.CENTER, PachinkoStaging.CutInColor.BLUE, false, false));

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );

        List<SlotSound> playedSounds = new ArrayList<>();
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) { playedSounds.add(sound); }
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) { playedSounds.add(sound); }
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
        };

        Random noRevivalRng = new Random(42) {
            @Override
            public int nextInt(int bound) {
                if (bound == 100) return 50;
                return super.nextInt(bound);
            }
        };

        boolean sawStResult = false;
        boolean returnedToNormal = false;
        for (int t = 0; t < 400; t++) {
            engine.tickWithRandom(t, noRevivalRng, ctx);
            PachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == PachinkoState.Phase.ST_RESULT) {
                if (!sawStResult) {
                    sawStResult = true;
                    assertEquals(1, cur.rushStreak);
                    assertEquals(416, cur.rushTotalPayout);
                    assertFalse(engine.isRushOrJackpot(), "RUSH BGM must stop during ST_RESULT");
                    assertFalse(engine.isDenchuOpen(), "Denchu must close during ST_RESULT");
                    assertTrue(engine.getOverlayItems(t).stream().noneMatch(i -> "nether_star".equals(i.itemKey())),
                            "Single-hit runout should not display nether_star trophy");
                }
            } else if (sawStResult && cur.phase == PachinkoState.Phase.IDLE) {
                returnedToNormal = true;
                assertEquals(PachinkoState.Mode.NORMAL, cur.mode);
                assertEquals(0, cur.rushStreak);
                assertEquals(0, cur.rushTotalPayout);
                assertEquals(0, cur.stRemaining);
                break;
            }
        }

        assertTrue(sawStResult, "Final ST miss must enter ST_RESULT");
        assertTrue(returnedToNormal, "ST_RESULT must reset to NORMAL/IDLE after duration");
        assertTrue(playedSounds.contains(SlotSound.PACHINKO_RUSH_END_RUNOUT));
    }

    @Test
    void consecutiveJackpotShowsStreakCutInAndCelebratoryStResult() {
        Random rng = new Random(17);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 10;
        st.rushStreak = 1;
        st.rushTotalPayout = 416;
        st.denchuReserves.add(PachinkoStaging.createForcedBlackout());

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 5, st, new SlotStats(), () -> 5
        );

        List<SlotSound> playedSounds = new ArrayList<>();
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) { playedSounds.add(sound); }
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) { playedSounds.add(sound); }
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
        };

        boolean sawStreakCutIn = false;
        boolean sawJackpotIntroAfterCutIn = false;
        for (int t = 0; t < 400; t++) {
            engine.tickWithRandom(t, rng, ctx);
            PachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == PachinkoState.Phase.STREAK_CUTIN) {
                sawStreakCutIn = true;
                assertEquals(2, cur.rushStreak);
                assertTrue(engine.getOverlayLines(t).stream()
                        .anyMatch(l -> l.id().equals("callout") && l.text() != null));
            }
            if (sawStreakCutIn && cur.phase == PachinkoState.Phase.JACKPOT_INTRO) {
                sawJackpotIntroAfterCutIn = true;
                break;
            }
        }
        assertTrue(sawStreakCutIn, "2+ streak jackpot must visit STREAK_CUTIN");
        assertTrue(sawJackpotIntroAfterCutIn, "STREAK_CUTIN must flow into JACKPOT_INTRO");
        assertTrue(playedSounds.contains(SlotSound.PACHINKO_CUT_IN));

        // Multi-streak ST_RESULT displays celebratory nether_star and CLEAR SE
        PachinkoState st2 = new PachinkoState();
        st2.coin = 200;
        st2.mode = PachinkoState.Mode.ST;
        st2.stRemaining = 1;
        st2.rushStreak = 3;
        st2.rushTotalPayout = 2496;
        st2.denchuReserves.add(new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.BLUE, 0,
                PachinkoStaging.WeaponTier.IRON_SWORD, PachinkoStaging.WitherAttack.BLACK_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 0,
                PachinkoStaging.PayLine.CENTER, PachinkoStaging.CutInColor.BLUE, false, false));

        PachinkoEngine engine2 = new PachinkoEngine(
                PachinkoMachineType.ID, 5, st2, new SlotStats(), () -> 5
        );
        List<SlotSound> endSounds = new ArrayList<>();
        MachineContext ctx2 = new MachineContext() {
            @Override public void playSound(SlotSound sound) { endSounds.add(sound); }
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) { endSounds.add(sound); }
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
        };
        Random noRevivalRng = new Random(99) {
            @Override
            public int nextInt(int bound) {
                if (bound == 100) return 80;
                return super.nextInt(bound);
            }
        };
        boolean sawClearResult = false;
        for (int t = 0; t < 250; t++) {
            engine2.tickWithRandom(t, noRevivalRng, ctx2);
            if (engine2.getStateSnapshot().phase == PachinkoState.Phase.ST_RESULT) {
                sawClearResult = true;
                assertTrue(engine2.getOverlayItems(t).stream().anyMatch(i -> "nether_star".equals(i.itemKey())),
                        "2+ streak ST_RESULT must display nether_star trophy");
                break;
            }
        }
        assertTrue(sawClearResult);
        assertTrue(endSounds.contains(SlotSound.PACHINKO_RUSH_END_CLEAR));
    }

    @Test
    void stResultScreenTotemRevivalAwardsTenRoundBigAndContinuesSt() {
        Random rng = new Random(123);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 1;
        st.rushStreak = 1;
        st.rushTotalPayout = 416;
        st.denchuReserves.add(new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.BLUE, 0,
                PachinkoStaging.WeaponTier.IRON_SWORD, PachinkoStaging.WitherAttack.BLACK_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 0,
                PachinkoStaging.PayLine.CENTER, PachinkoStaging.CutInColor.BLUE, false, false));

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );
        while (!"ST_RESULT_REVIVAL".equals(engine.getDebugFlagName())) {
            engine.nextDebugFlag();
        }

        List<SlotSound> playedSounds = new ArrayList<>();
        List<String> spawnedParticles = new ArrayList<>();
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) { playedSounds.add(sound); }
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) { playedSounds.add(sound); }
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
            @Override public void spawnParticle(String particleKey, double r, double u, double f, int c, double s, double sp) {
                spawnedParticles.add(particleKey);
            }
        };

        Set<PachinkoState.Phase> visited = EnumSet.noneOf(PachinkoState.Phase.class);
        boolean reachedJackpotIntro = false;
        for (int t = 0; t < 400; t++) {
            engine.tickWithRandom(t, rng, ctx);
            PachinkoState cur = engine.getStateSnapshot();
            visited.add(cur.phase);
            if (cur.phase == PachinkoState.Phase.JACKPOT_INTRO) {
                assertEquals(PachinkoSpec.BIG_ROUNDS, cur.jackpotTotalRounds);
                assertTrue(cur.jackpotEnterSt);
                assertEquals(2, cur.rushStreak);
                reachedJackpotIntro = true;
                break;
            }
        }

        assertTrue(visited.contains(PachinkoState.Phase.ST_RESULT), "Must enter ST_RESULT before revival");
        assertTrue(visited.contains(PachinkoState.Phase.REVIVAL), "ST_RESULT revival must transition to REVIVAL");
        assertTrue(visited.contains(PachinkoState.Phase.STREAK_CUTIN), "Revival to 2nd streak must show STREAK_CUTIN");
        assertTrue(reachedJackpotIntro, "Revival must reach 10R BIG JACKPOT_INTRO");
        assertTrue(playedSounds.contains(SlotSound.PACHINKO_TOTEM_REVIVE));
        assertTrue(spawnedParticles.contains("totem_of_undying"));
    }

    @Test
    void shortStSpecIsTenSpinsAtOneInEightPointFive() {
        assertEquals(10, PachinkoSpec.ST_SPINS);
        assertEquals(3, PachinkoSpec.ST_LAST_TENSION_SPINS);
        Random rng = new Random(20261212L);
        int hits = 0;
        int trials = 17_000;
        for (int i = 0; i < trials; i++) {
            if (PachinkoSpec.drawSpin(rng, true).jackpot()) {
                hits++;
            }
        }
        // Expected 2000 hits (2/17 = 1/8.5 = 11.76%)
        assertTrue(hits >= 1820 && hits <= 2180,
                "ST hit count out of expected 1/8.5 range: " + hits + " / " + trials);
    }

    @Test
    void stLastThreeSpinsPlayHeartbeatAndSlowDownTempo() {
        PachinkoStaging.ReserveEntry miss = new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.BLUE, 0,
                PachinkoStaging.WeaponTier.IRON_SWORD, PachinkoStaging.WitherAttack.BLACK_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 0,
                PachinkoStaging.PayLine.CENTER, PachinkoStaging.CutInColor.BLUE, false, false);

        // Fast zone (stRemaining = 8)
        PachinkoState fastState = new PachinkoState();
        fastState.mode = PachinkoState.Mode.ST;
        fastState.stRemaining = 8;
        fastState.denchuReserves.add(miss);
        PachinkoEngine fastEngine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, fastState, new SlotStats(), () -> 5
        );
        List<SlotSound> fastSounds = new ArrayList<>();
        MachineContext fastCtx = new MachineContext() {
            @Override public void playSound(SlotSound sound) { fastSounds.add(sound); }
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) { fastSounds.add(sound); }
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
        };
        int fastTicks = 0;
        Random rng1 = new Random(5);
        for (int t = 0; t < 200; t++) {
            fastEngine.tickWithRandom(t, rng1, fastCtx);
            fastTicks = t + 1;
            if (fastEngine.getStateSnapshot().stRemaining == 7) break;
        }
        assertEquals(7, fastEngine.getStateSnapshot().stRemaining,
                "Fast ST spin must finish and decrement stRemaining from 8 to 7");
        assertFalse(fastSounds.contains(SlotSound.PACHINKO_ST_HEARTBEAT),
                "Fast ST zone (>3 remaining) must not play heartbeat SE");

        // LAST 3 tension zone (stRemaining = 2)
        PachinkoState lastState = new PachinkoState();
        lastState.mode = PachinkoState.Mode.ST;
        lastState.stRemaining = 2;
        lastState.denchuReserves.add(miss);
        PachinkoEngine lastEngine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, lastState, new SlotStats(), () -> 5
        );
        List<SlotSound> lastSounds = new ArrayList<>();
        MachineContext lastCtx = new MachineContext() {
            @Override public void playSound(SlotSound sound) { lastSounds.add(sound); }
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) { lastSounds.add(sound); }
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
        };
        int lastTicks = 0;
        Random rng2 = new Random(5);
        for (int t = 0; t < 200; t++) {
            lastEngine.tickWithRandom(t, rng2, lastCtx);
            lastTicks = t + 1;
            if (lastEngine.getStateSnapshot().stRemaining == 1) break;
        }
        assertEquals(1, lastEngine.getStateSnapshot().stRemaining,
                "LAST 3 ST spin must finish and decrement stRemaining from 2 to 1");
        assertTrue(lastSounds.contains(SlotSound.PACHINKO_ST_HEARTBEAT),
                "LAST 3 ST tension zone must play PACHINKO_ST_HEARTBEAT");
        assertTrue(lastTicks > fastTicks + 15,
                "LAST 3 ST spin (" + lastTicks + "t) must be slower & more suspenseful than fast ST (" + fastTicks + "t)");
    }

    @Test
    void realMachineStagingBalanceAllowsNonDeterministicHotCuesAndPreservesPremiers() {
        Random rng = new Random(20261213L);
        int normalSkull3Hits = 0, normalSkull3Misses = 0;
        int normalGoldCiHits = 0, normalGoldCiMisses = 0;
        int normalNoPushHits = 0;
        int stEvenHits = 0, stEvenMisses = 0;

        for (int i = 0; i < 40_000; i++) {
            PachinkoStaging.ReserveEntry n = PachinkoStaging.createReserve(rng, false);
            if (n.color() == PachinkoStaging.ReserveColor.RAINBOW) {
                assertTrue(n.jackpot(), "Rainbow reserve must guarantee jackpot");
            }
            if (n.reach() && !n.blackout()) {
                if (n.cutIn() == PachinkoStaging.CutInColor.RAINBOW) {
                    assertTrue(n.jackpot(), "Rainbow cut-in must guarantee jackpot");
                }
                if (n.skullCount() == 3) {
                    if (n.jackpot()) normalSkull3Hits++; else normalSkull3Misses++;
                }
                if (n.cutIn() == PachinkoStaging.CutInColor.GOLD) {
                    if (n.jackpot()) normalGoldCiHits++; else normalGoldCiMisses++;
                }
                if (!n.hasPushChance() && n.jackpot()) {
                    normalNoPushHits++;
                }
            }
        }

        for (int i = 0; i < 10_000; i++) {
            PachinkoStaging.ReserveEntry s = PachinkoStaging.createReserve(rng, true);
            if (s.reach() && !s.blackout() && s.reachDigit() % 2 == 0) {
                if (s.jackpot()) stEvenHits++; else stEvenMisses++;
            }
        }

        assertTrue(normalSkull3Hits > 0 && normalSkull3Misses > 0,
                "Normal skull x3 should have both hits and misses (hot, not guaranteed)");
        assertTrue(normalGoldCiHits > 0 && normalGoldCiMisses > 0,
                "Gold cut-in should have both hits and misses (hot, not guaranteed)");
        assertTrue(normalNoPushHits > 0,
                "Non-PUSH reaches should still be able to win (no 0% dead cue)");
        assertTrue(stEvenHits > 0 && stEvenMisses > 0,
                "ST even-digit reaches should be able to win (no 0% dead cue)");
    }

    @Test
    void normalDrawnHesoReserveDoesNotDecrementStRemaining() {
        PachinkoState st = new PachinkoState();
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 5;
        PachinkoStaging.ReserveEntry normalMiss = new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.WHITE, 0,
                PachinkoStaging.WeaponTier.IRON_SWORD, PachinkoStaging.WitherAttack.BLUE_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 2,
                PachinkoStaging.PayLine.CENTER, PachinkoStaging.CutInColor.BLUE, false, false, false
        );
        st.hesoReserves.add(normalMiss);

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );
        Random rng = new Random(11);
        for (int t = 0; t < 250; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState snap = engine.getStateSnapshot();
            if (snap.hesoReserves.isEmpty() && snap.phase == PachinkoState.Phase.IDLE) {
                break;
            }
        }
        assertEquals(5, engine.getStateSnapshot().stRemaining,
                "Normal-drawn heso reserve must not consume an ST spin");

        // Now enqueue a denchu ST reserve and verify stRemaining decrements to 4
        PachinkoStaging.ReserveEntry stMiss = new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.WHITE, 0,
                PachinkoStaging.WeaponTier.IRON_SWORD, PachinkoStaging.WitherAttack.BLUE_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 2,
                PachinkoStaging.PayLine.CENTER, PachinkoStaging.CutInColor.BLUE, false, false, true
        );
        st.denchuReserves.add(stMiss);
        for (int t = 250; t < 500; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            if (engine.getStateSnapshot().stRemaining == 4) {
                break;
            }
        }
        assertEquals(4, engine.getStateSnapshot().stRemaining,
                "Denchu ST reserve must decrement stRemaining");
    }

    @Test
    void cancelPlayPausesReserveConsumptionUntilResumed() {
        PachinkoState st = new PachinkoState();
        st.hesoReserves.add(new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.WHITE, 0,
                PachinkoStaging.WeaponTier.IRON_SWORD, PachinkoStaging.WitherAttack.BLUE_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 2,
                PachinkoStaging.PayLine.CENTER, PachinkoStaging.CutInColor.BLUE, false, false, false
        ));
        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );

        engine.cancelPlay();
        Random rng = new Random(21);
        for (int t = 0; t < 30; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
        }
        PachinkoState paused = engine.getStateSnapshot();
        assertEquals(PachinkoState.Phase.IDLE, paused.phase,
                "Reserves must stay paused after cancelPlay()");
        assertEquals(1, paused.hesoReserves.size(),
                "Queued reserve must not be consumed while pausedByCancel is active");

        engine.onSeatChanged(true);
        for (int t = 30; t < 40; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
        }
        assertNotEquals(PachinkoState.Phase.IDLE, engine.getStateSnapshot().phase,
                "Reseating should resume reserve consumption");
    }

    @Test
    void conversionRateLocksWhileBalanceHeldAndRestoresExactStatsOnRollback() {
        AtomicInteger configuredRate = new AtomicInteger(5);
        SlotStats stats = new SlotStats();
        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, new PachinkoState(), stats, configuredRate::get
        );

        engine.addMedals(10); // 50 balls at rate 5
        for (int t = 0; t < 20; t++) {
            engine.tickWithRandom(t, new Random(1), MachineContext.NOOP);
        }
        assertEquals(50, engine.getCredit());

        // Simulate config reload changing rate to 10 while balance is still held
        configuredRate.set(10);
        assertEquals(5, engine.getBallsPerMedal(),
                "Rate must stay locked at 5 while ball balance is non-zero");

        CashoutResult res = engine.tryCashOut();
        assertNotNull(res);
        assertEquals(50, res.coins(), "Cashout must return exact ball count (50 balls)");
        assertEquals(50, stats.totalPayOut);

        // Simulate cashout failure rollback with exact cashed-out balls
        engine.restoreCashedOutCoins(res.creditCoins(), res.trayCoins(), res.coins());
        assertEquals(50, engine.getCredit());
        assertEquals(0, stats.totalPayOut,
                "Rollback must subtract exact cashedOutBalls from totalPayOut");
        assertEquals(10, engine.getBallsPerMedal(),
                "Ball-based cashout does not depend on locked medal conversion rate");

        // Complete cashout to 0 balls -> rate unlocks to new configured value (10)
        CashoutResult finalCashout = engine.tryCashOut();
        assertNotNull(finalCashout);
        assertEquals(0, engine.getCredit());
        assertEquals(0, engine.getTray());
        assertEquals(10, engine.getBallsPerMedal(),
                "Once balance reaches 0, new configured rate (10) must take effect");
    }

    @Test
    void machineTypeRestoreClearsTransientSeatedAndShootingFlags() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        PachinkoState st = new PachinkoState();
        st.seated = true;
        st.shooting = true;
        PachinkoEngine original = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );
        MachineSnapshot snapshot = original.snapshot();

        PachinkoEngine restored = (PachinkoEngine) type.createEngine(
                snapshot.settingId(), snapshot.coin(), snapshot.tray(), snapshot.payOut(),
                snapshot.gameCount(), snapshot.stateJson(), snapshot.stats()
        );
        PachinkoState restoredState = restored.getStateSnapshot();
        assertFalse(restoredState.seated, "Restored machine must not retain stale seated=true");
        assertFalse(restoredState.shooting, "Restored machine must not retain stale shooting=true");
    }

    @Test
    void stResultRevivalUpdatesTargetIndicesToWinningSevenLine() {
        PachinkoState st = new PachinkoState();
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 0;
        st.phase = PachinkoState.Phase.ST_RESULT;
        st.phaseTicks = 50;
        st.stResultRevival = true;
        st.targetIndices = new int[]{0, 1, 2}; // non-winning miss indices

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );
        Random rng = new Random(99);
        for (int t = 0; t < 10; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            if (engine.getStateSnapshot().phase == PachinkoState.Phase.REVIVAL) {
                break;
            }
        }
        PachinkoState after = engine.getStateSnapshot();
        assertEquals(PachinkoState.Phase.REVIVAL, after.phase);
        assertEquals(7, after.currentReachDigit);
        assertEquals(PachinkoStaging.PayLine.CENTER, after.currentPayLine);
        assertEquals(7, PachinkoStaging.digitAt(0, after.targetIndices[0]));
        assertEquals(7, PachinkoStaging.digitAt(1, after.targetIndices[1]));
        assertEquals(7, PachinkoStaging.digitAt(2, after.targetIndices[2]));
    }
}
