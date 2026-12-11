package net.sabafly.slotmachine.slot.pachinko;

import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.SlotStats;
import org.junit.jupiter.api.Test;

import java.util.Random;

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
    void debugForcedJackpotProgressesThroughRoundsAndEntersSt() {
        PachinkoState st = new PachinkoState();
        st.coin = 200;
        st.hesoReserves = 1;
        st.handlePower = 5;
        st.shooting = true;
        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 4, st, new SlotStats(), () -> 5
        );
        engine.nextDebugFlag(); // JACKPOT_4R
        assertEquals("JACKPOT_4R", engine.getDebugFlagName());

        Random rng = new Random(99);
        boolean sawJackpotRound = false;
        boolean enteredSt = false;
        for (int t = 0; t < 1200; t++) {
            engine.tickWithRandom(t, rng, MachineContext.NOOP);
            PachinkoState cur = engine.getStateSnapshot();
            if (cur.phase == PachinkoState.Phase.JACKPOT_ROUND) {
                sawJackpotRound = true;
            }
            if (sawJackpotRound && cur.mode == PachinkoState.Mode.ST && cur.stRemaining > 0) {
                enteredSt = true;
                break;
            }
        }
        assertTrue(sawJackpotRound, "Forced jackpot should enter JACKPOT_ROUND");
        assertTrue(enteredSt, "Jackpot completion should enter ST mode");
        assertEquals(1, engine.getStatsSnapshot().totalBonusCount);
    }

    @Test
    void snapshotAndStateJsonRoundTripPreserveModeReservesAndBallsInFlight() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        PachinkoState st = new PachinkoState();
        st.coin = 120;
        st.tray = 300;
        st.gameCount = 44;
        st.shooting = true;
        st.handlePower = 4;
        st.mode = PachinkoState.Mode.ST;
        st.stRemaining = 19;
        st.hesoReserves = 2;
        st.denchuReserves = 3;

        PachinkoEngine engine = new PachinkoEngine(
                PachinkoMachineType.ID, 6, st, new SlotStats(), () -> 5
        );
        // Launch 1 ball in flight
        engine.tickWithRandom(0, new Random(7), MachineContext.NOOP);

        MachineSnapshot snap = engine.snapshot();
        // Launched ball is accounted for in persisted coin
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
        assertEquals(2, r.hesoReserves);
        assertEquals(2, r.denchuReserves); // 1 denchu reserve consumed to start spin on tick 0
    }

    @Test
    void rendererProducesFull128x128MapBytes() {
        PachinkoMachineType type = new PachinkoMachineType(() -> 5);
        PachinkoEngine engine = (PachinkoEngine) type.createNewEngine();
        byte[] bytes = type.renderer().render(engine, 10L, 20, 110);
        assertEquals(128 * 128, bytes.length);
    }
}
