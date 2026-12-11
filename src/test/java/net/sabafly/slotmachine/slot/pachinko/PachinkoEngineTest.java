package net.sabafly.slotmachine.slot.pachinko;

import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.SlotStats;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PachinkoEngineTest {

    @Test
    void lendAndCashoutConvertMedalsAndBallsWhilePreservingRemainder() {
        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 2, new PachinkoState(), new SlotStats(), () -> 5
        );

        // 10 medals -> 50 balls paid out
        engine.addMedals(10);
        assertEquals(50, engine.getPayOut());
        for (int t = 0; t < 20; t++) {
            engine.tickWithRandom(t, new Random(1), MachineContext.NOOP);
        }
        assertEquals(50, engine.getCredit());
        assertEquals(0, engine.getPayOut());

        // Set 127 balls total (100 upper + 27 tray) -> cashout 25 medals (125 balls), 2 balls remain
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

        // Restore on delivery failure returns exact balls
        cashEngine.restoreCashedOutCoins(result.creditCoins(), result.trayCoins());
        assertEquals(100, cashEngine.getCredit());
        assertEquals(27, cashEngine.getTray());
    }

    @Test
    void forcedJackpotRunsFullModernStagingWithInteractivePushButtonAndEntersSt() {
        Random rng = new Random(99);
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves.add(PachinkoStaging.createForcedJackpot(rng, PachinkoSpec.SMALL_ROUNDS, true));
        st.handlePower = 5;
        st.shooting = true;

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );

        Set<PachinkoState.Phase> visited = EnumSet.noneOf(PachinkoState.Phase.class);
        boolean clickedPush = false;
        boolean enteredSt = false;

        for (int t = 0; t < 1500; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            visited.add(cur.phase);

            if (cur.phase == PachinkoState.Phase.PUSH_CHANCE && !clickedPush) {
                // Click inside PUSH_BUTTON (34..78, 58..80) for immediate reveal
                engine.handleClick(50, 68, false, t * 50L, MachineContext.NOOP);
                clickedPush = true;
                PachinkoState afterPush = engine.getStateSnapshot();
                assertEquals(PachinkoState.Phase.JACKPOT_INTRO, afterPush.phase,
                        "Clicking PUSH! during PUSH_CHANCE must reveal jackpot immediately");
            }

            if (visited.contains(PachinkoState.Phase.JACKPOT_ROUND)
                    && cur.mode == PachinkoState.Mode.ST
                    && cur.stRemaining > 0) {
                enteredSt = true;
                break;
            }
        }

        assertTrue(visited.contains(PachinkoState.Phase.PSEUDO_NEXT), "Should play pseudo-continuous phase");
        assertTrue(visited.contains(PachinkoState.Phase.REACH_PREVIEW), "Should play fish school/bubble preview");
        assertTrue(visited.contains(PachinkoState.Phase.SP_REACH), "Should play SP reach");
        assertTrue(clickedPush, "Should reach PUSH_CHANCE and accept click");
        assertTrue(visited.contains(PachinkoState.Phase.JACKPOT_ROUND), "Should enter JACKPOT_ROUND");
        assertTrue(enteredSt, "Jackpot completion should enter ST mode");
        assertEquals(1, engine.getStatsSnapshot().totalBonusCount);
    }

    @Test
    void snapshotAndStateJsonRoundTripPreserveReserveColorsAndBallsInFlight() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        Random rng = new Random(7);
        PachinkoState st = new PachinkoState();
        st.coin = 120;
        st.tray = 300;
        st.gameCount = 44;
        st.shooting = true;
        st.handlePower = 4;
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 19;
        st.hesoReserves.add(new PachinkoStaging.ReserveEntry(
                false, true, 0, false, PachinkoStaging.ReserveColor.RED, 2, PachinkoStaging.PreviewType.BUBBLES, true));
        st.hesoReserves.add(new PachinkoStaging.ReserveEntry(
                false, false, 0, false, PachinkoStaging.ReserveColor.BLUE, 1, PachinkoStaging.PreviewType.NONE, false));
        st.denchuReserves.add(PachinkoStaging.createForcedJackpot(rng, 10, true));
        st.denchuReserves.add(new PachinkoStaging.ReserveEntry(
                false, true, 0, false, PachinkoStaging.ReserveColor.GREEN, 1, PachinkoStaging.PreviewType.FISH_SCHOOL, true));

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 6, st, new SlotStats(), () -> 5
        );
        // Tick 0 launches 1 ball and consumes 1 denchu reserve to start spin
        engine.tickWithRandom(0, rng, MachineContext.NOOP);

        MachineSnapshot snap = engine.snapshot();
        assertEquals(120, snap.coin());
        assertEquals(300, snap.tray());
        assertEquals(6, snap.settingId());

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
        assertEquals(PachinkoMachineType.ID, restored.typeId());
        assertEquals(6, restored.getSettingId());
        assertEquals(120, restored.getCredit());
        assertEquals(300, restored.getTray());
        assertEquals(4, r.handlePower);
        assertEquals(PachinkoState.Mode.ST, r.mode);
        assertEquals(19, r.stRemaining);
        assertEquals(2, r.hesoReserves.size());
        assertEquals(PachinkoStaging.ReserveColor.RED, r.hesoReserves.get(0).color());
        assertEquals(PachinkoStaging.ReserveColor.BLUE, r.hesoReserves.get(1).color());
        assertEquals(1, r.denchuReserves.size());
        assertEquals(PachinkoStaging.ReserveColor.GREEN, r.denchuReserves.get(0).color());
    }

    @Test
    void rendererProducesFull128x128MapBytesAcrossAllStagingPhases() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        for (PachinkoState.Phase phase : PachinkoState.Phase.values()) {
            PachinkoState st = new PachinkoState();
            st.phase = phase;
            st.phaseTicks = 8;
            st.pseudoStep = 3;
            st.previewType = PachinkoStaging.PreviewType.FISH_SCHOOL;
            st.hesoReserves.add(new PachinkoStaging.ReserveEntry(
                    true, true, 10, true, PachinkoStaging.ReserveColor.RAINBOW, 3,
                    PachinkoStaging.PreviewType.FISH_SCHOOL, true));
            PachinkoEngine engine = new PachinkoEngine(
                    PachinkoMachineType.ID, 1, st, new SlotStats(), () -> 5
            );
            byte[] bytes = type.renderer().render(engine, 12L, 50, 68);
            assertEquals(128 * 128, bytes.length, "Render failed for phase " + phase);
        }
    }
}
