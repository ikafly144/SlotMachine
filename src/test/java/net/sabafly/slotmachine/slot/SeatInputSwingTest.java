package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.juggler.JugglerEngine;
import net.sabafly.slotmachine.slot.juggler.SettingSet;
import net.sabafly.slotmachine.slot.juggler.WheelSet;
import net.sabafly.slotmachine.slot.pachinko.PachinkoEngine;
import net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType;
import net.sabafly.slotmachine.slot.pachinko.PachinkoState;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeatInputSwingTest {

    private static MachineContext countingSwingContext(AtomicInteger swings) {
        return new MachineContext() {
            @Override
            public void playSound(SlotSound sound) {
            }

            @Override
            public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {
            }

            @Override
            public void playPlayerSound(Key soundKey, float volume, float pitch) {
            }

            @Override
            public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {
            }

            @Override
            public void requestLend() {
            }

            @Override
            public void requestCashout() {
            }

            @Override
            public void requestWithdraw() {
            }

            @Override
            public void swingHand() {
                swings.incrementAndGet();
            }
        };
    }

    @Test
    void jugglerSwingsOnBetLeverAndReelStopsOnlyWhenActed() {
        JugglerEngine engine = new JugglerEngine(WheelSet.JUGGLER, SettingSet.JUGGLER, 1);
        engine.addPayout(10);
        for (int i = 0; i < 30; i++) {
            engine.processPayoutTick(i * 3L);
        }

        AtomicInteger swings = new AtomicInteger(0);
        MachineContext ctx = countingSwingContext(swings);

        // Pressing stop or lever without BET while idle should not swing
        engine.handleSeatInput(false, false, true, false, false, 1_000L, ctx);
        assertEquals(0, swings.get());
        engine.handleSeatInput(true, false, false, false, false, 1_050L, ctx);
        assertEquals(0, swings.get());
        engine.handleSeatInput(false, false, false, false, false, 1_100L, ctx);

        // Pressing Space while IDLE triggers MAX BET -> 1 swing
        engine.handleSeatInput(false, false, false, false, true, 1_500L, ctx);
        assertEquals(1, swings.get());
        engine.handleSeatInput(false, false, false, false, false, 1_550L, ctx);

        // Pressing Space again at max bet does not swing
        engine.handleSeatInput(false, false, false, false, true, 1_600L, ctx);
        assertEquals(1, swings.get());
        engine.handleSeatInput(false, false, false, false, false, 1_650L, ctx);

        // Pressing W starts the spin -> 2 swings
        engine.handleSeatInput(true, false, false, false, false, 2_000L, ctx);
        assertEquals(2, swings.get());
        // Holding W should not swing again
        engine.handleSeatInput(true, false, false, false, false, 2_050L, ctx);
        assertEquals(2, swings.get());

        // Stopping left, center, right via A / S / D -> 3 swings (total 5)
        engine.handleSeatInput(false, false, true, false, false, 2_100L, ctx);
        assertEquals(3, swings.get());
        engine.handleSeatInput(false, true, false, false, false, 2_200L, ctx);
        assertEquals(4, swings.get());
        engine.handleSeatInput(false, false, false, true, false, 2_300L, ctx);
        assertEquals(5, swings.get());
    }

    @Test
    void pachinkoSwingsOnLaneSwitchAndShootPressButNotWhileHolding() {
        PachinkoState st = new PachinkoState();
        st.coin = 100;
        PachinkoEngine engine = new PachinkoEngine(PachinkoMachineType.ID, 1, st, new SlotStats(), () -> 5);

        AtomicInteger swings = new AtomicInteger(0);
        MachineContext ctx = countingSwingContext(swings);

        // Switch shoot lane right -> 1 swing (assuming default is LEFT)
        engine.handleSeatInput(false, true, false, ctx);
        assertEquals(1, swings.get());
        // Pressing right again at boundary does not change lane -> no swing
        engine.handleSeatInput(false, false, false, ctx);
        engine.handleSeatInput(false, true, false, ctx);
        assertEquals(1, swings.get());

        // Start shooting with Space -> 1 swing
        engine.handleSeatInput(false, false, true, ctx);
        assertEquals(2, swings.get());
        // Holding Space -> no extra swing
        engine.handleSeatInput(false, false, true, ctx);
        assertEquals(2, swings.get());
    }
}
