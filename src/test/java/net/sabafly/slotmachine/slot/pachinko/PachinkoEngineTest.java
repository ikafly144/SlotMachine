package net.sabafly.slotmachine.slot.pachinko;

import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.OverlayItem;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.SlotStats;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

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
    void seatControlsSwitchThreeLanesAndHoldSpaceToShoot() {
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
        assertEquals(PachinkoState.ShootLane.CENTER, engine.getStateSnapshot().shootLane);
        engine.handleSeatInput(false, true, false, MachineContext.NOOP);
        assertEquals(PachinkoState.ShootLane.CENTER, engine.getStateSnapshot().shootLane);
        engine.handleSeatInput(false, false, false, MachineContext.NOOP);
        engine.handleSeatInput(false, true, false, MachineContext.NOOP);
        assertEquals(PachinkoState.ShootLane.RIGHT, engine.getStateSnapshot().shootLane);
        engine.handleSeatInput(true, false, false, MachineContext.NOOP);
        assertEquals(PachinkoState.ShootLane.CENTER, engine.getStateSnapshot().shootLane);

        engine.handleSeatInput(false, false, true, MachineContext.NOOP);
        assertTrue(engine.getStateSnapshot().shooting);
        engine.tickWithRandom(0, new Random(1), MachineContext.NOOP);
        assertEquals(49, engine.getCredit(), "Holding Space should launch a ball");

        engine.handleSeatInput(false, false, false, MachineContext.NOOP);
        assertFalse(engine.getStateSnapshot().shooting);

        engine.handleSeatInput(false, false, true, MachineContext.NOOP);
        assertTrue(engine.getStateSnapshot().shooting);
        engine.onSeatChanged(false);
        assertFalse(engine.getStateSnapshot().shooting);
        assertFalse(engine.getStateSnapshot().seated);
    }

    @Test
    void threeLineEvaluationSupportsCenterAndBothDiagonalsAndDoubleReach() {
        Random rng = new Random(123);
        for (PachinkoStaging.PayLine line : PachinkoStaging.PayLine.values()) {
            int[] winIdx = PachinkoStaging.computeTargetIndices(rng, true, true, 7, line);
            List<PachinkoStaging.PayLine> wins = PachinkoStaging.evaluateWinningLines(winIdx[0], winIdx[1], winIdx[2]);
            assertTrue(wins.contains(line), "Expected winning line " + line + " to align on digit 7");

            int[] missIdx = PachinkoStaging.computeTargetIndices(rng, false, true, 7, line);
            assertTrue(PachinkoStaging.evaluateReachLines(missIdx[0], missIdx[2]).contains(line));
            assertTrue(PachinkoStaging.evaluateWinningLines(missIdx[0], missIdx[1], missIdx[2]).isEmpty());
        }

        // Verify double reach with digit 7 on CENTER + digit 8 on DIAG_UP (col0=6 [6,7,8], col2=7 [8,7,9])
        List<PachinkoStaging.PayLine> doubleLines = PachinkoStaging.evaluateReachLines(6, 7);
        assertEquals(2, doubleLines.size(), "Expected double reach lines, got " + doubleLines);

        // Verify reach digit reliability hierarchy: 7 > 3 > odd > even
        assertTrue(PachinkoStaging.digitTier(7) > PachinkoStaging.digitTier(3));
        assertTrue(PachinkoStaging.digitTier(3) > PachinkoStaging.digitTier(5));
        assertTrue(PachinkoStaging.digitTier(5) > PachinkoStaging.digitTier(4));
    }

    @Test
    void forcedWitherVictoryRunsFullStoryWithHpChangesRightHandWeaponAndFinisher() {
        Random rng = new Random(99);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedJackpot(PachinkoSpec.SMALL_ROUNDS, true, false, false));
        st.shootLane = PachinkoState.ShootLane.RIGHT;
        st.shooting = true;

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );

        Set<PachinkoState.Phase> visited = EnumSet.noneOf(PachinkoState.Phase.class);
        boolean sawScrollingOffset = false;
        boolean sawChestThenWeapon = false;
        boolean sawChest = false;
        boolean sawRightHandSmallWeapon = false;
        boolean sawPlayerTakeDamage = false;
        boolean sawWitherDefeatedHpZero = false;
        boolean triggeredPushViaSpace = false;
        boolean enteredSt = false;

        for (int t = 0; t < 2400; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            visited.add(cur.phase);

            if (cur.phase == PachinkoState.Phase.SPINNING && !cur.reelStopped[1]) {
                double frac = cur.reelOffset[1] - Math.floor(cur.reelOffset[1]);
                if (frac > 0.01) {
                    sawScrollingOffset = true;
                }
            }

            if (cur.phase == PachinkoState.Phase.EQUIP_ACQUIRE) {
                List<OverlayItem> items = engine.getOverlayItems(t);
                if (items.stream().anyMatch(i -> i.itemKey().equals("chest"))) {
                    sawChest = true;
                }
                if (sawChest && items.stream().anyMatch(i -> i.id().equals("weapon_acquire") && i.itemKey().equals("netherite_sword"))) {
                    sawChestThenWeapon = true;
                }
            }

            if (cur.phase == PachinkoState.Phase.BATTLE_CLASH) {
                if (cur.playerHp < PachinkoState.MAX_PLAYER_HP) {
                    sawPlayerTakeDamage = true;
                }
                List<OverlayItem> items = engine.getOverlayItems(t);
                if (items.stream().anyMatch(i -> i.id().equals("weapon_hand") && i.rightOffset() > 0.25 && i.scale() <= 0.25f)) {
                    sawRightHandSmallWeapon = true;
                }
            }

            if (cur.phase == PachinkoState.Phase.PUSH_CHANCE && !triggeredPushViaSpace) {
                List<OverlayLine> overlays = engine.getOverlayLines(t);
                assertTrue(overlays.stream().anyMatch(l -> l.id().equals("callout") && l.text() != null));

                engine.handleSeatInput(false, false, true, MachineContext.NOOP);
                triggeredPushViaSpace = true;
                assertEquals(PachinkoState.Phase.BATTLE_FINISHER, engine.getStateSnapshot().phase);
            }

            if (cur.phase == PachinkoState.Phase.BATTLE_FINISHER && cur.witherHp == 0) {
                sawWitherDefeatedHpZero = true;
            }

            if (visited.contains(PachinkoState.Phase.JACKPOT_ROUND)
                    && cur.mode == PachinkoState.Mode.ST
                    && cur.stRemaining > 0) {
                enteredSt = true;
                break;
            }
        }

        assertTrue(sawScrollingOffset, "Reels should scroll smoothly with fractional reelOffset");
        assertTrue(visited.contains(PachinkoState.Phase.SKULL_COLLECT));
        assertTrue(visited.contains(PachinkoState.Phase.EQUIP_ACQUIRE));
        assertTrue(sawChestThenWeapon, "EQUIP_ACQUIRE should show chest then acquired weapon");
        assertTrue(visited.contains(PachinkoState.Phase.WITHER_SUMMON));
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_CLASH));
        assertTrue(sawPlayerTakeDamage, "Wither attack should reduce player HP");
        assertTrue(sawRightHandSmallWeapon, "Battle weapon ItemDisplay should stay small in bottom-right hand");
        assertTrue(triggeredPushViaSpace);
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_FINISHER));
        assertTrue(sawWitherDefeatedHpZero, "Winning finisher should drain Wither HP to 0");
        assertTrue(visited.contains(PachinkoState.Phase.JACKPOT_ROUND));
        assertTrue(enteredSt);
        assertEquals(1, engine.getStatsSnapshot().totalBonusCount);
    }

    @Test
    void totemOfUndyingRevivalShowsDefeatThenRestoresHpAndRevivesIntoJackpot() {
        Random rng = new Random(77);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, true, false));
        st.shootLane = PachinkoState.ShootLane.RIGHT;
        st.shooting = true;

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 5, st, new SlotStats(), () -> 5
        );

        Set<PachinkoState.Phase> visited = EnumSet.noneOf(PachinkoState.Phase.class);
        boolean sawTotemItem = false;
        boolean sawHpRestored = false;

        for (int t = 0; t < 2400; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            visited.add(cur.phase);

            if (cur.phase == PachinkoState.Phase.REVIVAL) {
                if (cur.playerHp == PachinkoState.MAX_PLAYER_HP) {
                    sawHpRestored = true;
                }
                List<OverlayItem> items = engine.getOverlayItems(t);
                if (items.stream().anyMatch(i -> i.itemKey().equals("totem_of_undying") && i.glint())) {
                    sawTotemItem = true;
                }
            }
            if (visited.contains(PachinkoState.Phase.JACKPOT_INTRO) && cur.phase == PachinkoState.Phase.JACKPOT_ROUND) {
                break;
            }
        }

        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_FINISHER));
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_DEFEAT), "Revival must first show fake YOU DIED defeat");
        assertTrue(visited.contains(PachinkoState.Phase.REVIVAL), "Revival must transition into REVIVAL phase");
        assertTrue(sawHpRestored, "Totem revival must restore player HP to full");
        assertTrue(sawTotemItem, "REVIVAL phase must display glowing Totem of Undying ItemDisplay");
        assertTrue(visited.contains(PachinkoState.Phase.JACKPOT_INTRO));
    }

    @Test
    void normalNonReachMissPausesInResultDwellAndBattleDefeatReturnsToIdle() {
        Random rng = new Random(55);
        PachinkoState st = new PachinkoState();
        st.coin = 50;
        st.hesoReserves.add(new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.WHITE, 1,
                PachinkoStaging.WeaponTier.IRON_SWORD, PachinkoStaging.WitherAttack.BLACK_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 2, PachinkoStaging.PayLine.CENTER));

        PachinkoEngine missEngine = new PachinkoEngine(
                PachinkoMachineType.ID, 2, st, new SlotStats(), () -> 5
        );
        Set<PachinkoState.Phase> missPhases = EnumSet.noneOf(PachinkoState.Phase.class);
        for (int t = 0; t < 200; t++) {
            missEngine.tickWithRandom(t, rng, MachineContext.NOOP);
            missPhases.add(missEngine.getStateSnapshot().phase);
        }
        assertTrue(missPhases.contains(PachinkoState.Phase.RESULT_DWELL), "Non-reach miss should dwell after stopping");
        assertEquals(PachinkoState.Phase.IDLE, missEngine.getStateSnapshot().phase);

        PachinkoState defeatState = new PachinkoState();
        defeatState.coin = 50;
        defeatState.hesoReserves.add(PachinkoStaging.createForcedMissReach());
        PachinkoEngine defeatEngine = new PachinkoEngine(
                PachinkoMachineType.ID, 2, defeatState, new SlotStats(), () -> 5
        );
        Set<PachinkoState.Phase> visited = EnumSet.noneOf(PachinkoState.Phase.class);
        boolean returnedIdleAfterDefeat = false;
        for (int t = 0; t < 1200; t++) {
            defeatEngine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = defeatEngine.getStateSnapshot();
            visited.add(cur.phase);
            if (visited.contains(PachinkoState.Phase.BATTLE_DEFEAT) && cur.phase == PachinkoState.Phase.IDLE) {
                returnedIdleAfterDefeat = true;
                break;
            }
        }
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_FINISHER));
        assertTrue(visited.contains(PachinkoState.Phase.BATTLE_DEFEAT));
        assertFalse(visited.contains(PachinkoState.Phase.REVIVAL));
        assertTrue(returnedIdleAfterDefeat);
        assertEquals(0, defeatEngine.getStatsSnapshot().totalBonusCount);
    }

    @Test
    void ruleBreakWoodenHoeWithPlayerAllyAwardsTenRoundsAndSt() {
        Random rng = new Random(33);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, true));

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 3, st, new SlotStats(), () -> 5
        );

        boolean reachedIntro = false;
        for (int t = 0; t < 1200; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == PachinkoState.Phase.JACKPOT_INTRO) {
                assertEquals(PachinkoStaging.WeaponTier.WOOD_HOE, cur.currentWeapon);
                assertEquals(PachinkoStaging.AllyType.PLAYER, cur.currentAlly);
                assertTrue(cur.currentSpinRuleBreak);
                assertEquals(PachinkoSpec.BIG_ROUNDS, cur.jackpotTotalRounds);
                assertTrue(cur.jackpotEnterSt);
                reachedIntro = true;
                break;
            }
        }
        assertTrue(reachedIntro);
    }

    @Test
    void snapshotAndStateJsonRoundTripPreserveLaneRushStreakAndBattleReserves() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        Random rng = new Random(7);
        PachinkoState st = new PachinkoState();
        st.coin = 120;
        st.tray = 300;
        st.gameCount = 44;
        st.shooting = true;
        st.shootLane = PachinkoState.ShootLane.RIGHT;
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 19;
        st.rushStreak = 4;
        st.hesoReserves.add(new PachinkoStaging.ReserveEntry(
                false, true, 0, false, PachinkoStaging.ReserveColor.RED, 2,
                PachinkoStaging.WeaponTier.CROSSBOW, PachinkoStaging.WitherAttack.BLUE_SKULL,
                PachinkoStaging.AllyType.WOLF, true, false, false, 3, PachinkoStaging.PayLine.DIAG_DOWN));
        st.hesoReserves.add(new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.BLUE, 1,
                PachinkoStaging.WeaponTier.BOW, PachinkoStaging.WitherAttack.BLACK_SKULL,
                PachinkoStaging.AllyType.NONE, false, false, false, 2, PachinkoStaging.PayLine.CENTER));
        st.denchuReserves.add(PachinkoStaging.createForcedJackpot(10, true, true, false));
        st.denchuReserves.add(new PachinkoStaging.ReserveEntry(
                false, true, 0, false, PachinkoStaging.ReserveColor.GREEN, 1,
                PachinkoStaging.WeaponTier.ENCHANTED_BOW, PachinkoStaging.WitherAttack.CHARGE,
                PachinkoStaging.AllyType.BEES, true, false, false, 7, PachinkoStaging.PayLine.DIAG_UP));

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 6, st, new SlotStats(), () -> 5
        );
        engine.tickWithRandom(0, rng, MachineContext.NOOP);

        MachineSnapshot snap = engine.snapshot();
        PachinkoEngine restored = (PachinkoEngine) type.createEngine(
                snap.settingId(),
                snap.coin(),
                snap.tray(),
                snap.payOut(),
                snap.gameCount(),
                snap.stateJson(),
                snap.stats()
        );
        PachinkoState r = restored.getStateSnapshot();
        assertEquals(6, restored.getSettingId());
        assertEquals(4, r.rushStreak);
        assertEquals(2, r.hesoReserves.size());
        assertEquals(PachinkoStaging.WeaponTier.CROSSBOW, r.hesoReserves.get(0).weapon());
        assertEquals(PachinkoStaging.PayLine.DIAG_DOWN, r.hesoReserves.get(0).payLine());
        assertEquals(1, r.denchuReserves.size());
        assertEquals(PachinkoStaging.WeaponTier.ENCHANTED_BOW, r.denchuReserves.get(0).weapon());
    }

    @Test
    void rendererProducesFull128x128MapBytesAndOverlaysAcrossAllPhases() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        for (PachinkoState.Phase phase : PachinkoState.Phase.values()) {
            PachinkoState st = new PachinkoState();
            st.phase = phase;
            st.phaseTicks = 10;
            st.skullStep = 3;
            st.digestingReserveColor = PachinkoStaging.ReserveColor.RED;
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
        }
    }
}
