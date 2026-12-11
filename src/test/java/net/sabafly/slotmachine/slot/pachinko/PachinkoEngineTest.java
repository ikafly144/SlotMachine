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
        assertEquals(25, result.coins());
        assertEquals(98, result.creditCoins());
        assertEquals(27, result.trayCoins());
        assertEquals(2, cashEngine.getCredit());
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
    void soloCutInShowsPlayerHeadOverlayItem() {
        PachinkoState st = new PachinkoState();
        st.phase = PachinkoState.Phase.CUT_IN;
        st.phaseTicks = 8;
        st.allyJoined = false;
        st.currentAlly = PachinkoStaging.AllyType.NONE;
        st.currentCutIn = PachinkoStaging.CutInColor.GOLD;

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
        );

        assertTrue(engine.getOverlayItems(8L).stream()
                .anyMatch(i -> "player_head".equals(i.itemKey()) && i.glint()),
                "Solo CUT_IN must display a gliding player_head ItemDisplay");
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
        for (int t = 0; t < 3000; t++) {
            engine.tickWithRandom(t, rng, ctx);
            PachinkoState cur = engine.getStateSnapshot();
            visited.add(cur.phase);
            if (cur.phase == PachinkoState.Phase.JACKPOT_INTRO) {
                break;
            }
        }
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_DEFEAT));
        assertTrue(visited.contains(PachinkoState.Phase.REVIVAL));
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
}
