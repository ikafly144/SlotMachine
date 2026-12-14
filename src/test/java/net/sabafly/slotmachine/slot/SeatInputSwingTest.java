// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.illusion.IllusionEngine;
import net.sabafly.slotmachine.slot.illusion.SettingSet;
import net.sabafly.slotmachine.slot.illusion.WheelSet;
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
    void illusionSwingsOnBetLeverAndReelStopsOnlyWhenActed() {
        IllusionEngine engine = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 1);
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
    void illusionAndPachinkoClickSwingsOnlyWhenButtonActs() {
        IllusionEngine illusion = new IllusionEngine(WheelSet.ILLUSION, SettingSet.ILLUSION, 1);
        illusion.addPayout(10);
        for (int i = 0; i < 30; i++) {
            illusion.processPayoutTick(i * 3L);
        }

        AtomicInteger swings = new AtomicInteger(0);
        MachineContext ctx = countingSwingContext(swings);

        // Clicking blank area or attack click does not swing
        illusion.handleClick(64, 30, false, 1_000L, ctx);
        illusion.handleClick(106, 70, true, 1_050L, ctx);
        assertEquals(0, swings.get());

        // Clicking BET_1 -> 1 swing
        illusion.handleClick(106, 70, false, 1_100L, ctx);
        assertEquals(1, swings.get());

        // Clicking MAX_BET -> 2 swings
        illusion.handleClick(118, 70, false, 1_200L, ctx);
        assertEquals(2, swings.get());

        // Clicking MAX_BET again at max bet -> no swing
        illusion.handleClick(118, 70, false, 1_250L, ctx);
        assertEquals(2, swings.get());

        // Clicking START_LEVER -> 3 swings
        illusion.handleClick(20, 70, false, 2_000L, ctx);
        assertEquals(3, swings.get());

        // Clicking STOP_LEFT -> 4 swings; clicking STOP_LEFT again when already stopped -> no swing
        illusion.handleClick(35, 70, false, 2_100L, ctx);
        assertEquals(4, swings.get());
        illusion.handleClick(35, 70, false, 2_150L, ctx);
        assertEquals(4, swings.get());

        // Clicking LEND_COINS -> 5 swings
        illusion.handleClick(115, 55, false, 2_200L, ctx);
        assertEquals(5, swings.get());

        // Pachinko: clicking LEND_COINS swings, clicking PUSH_BUTTON outside PUSH_CHANCE does not swing
        PachinkoState st = new PachinkoState();
        st.coin = 100;
        PachinkoEngine pachinko = new PachinkoEngine(PachinkoMachineType.ID, 1, st, new SlotStats(), () -> 5);
        pachinko.handleClick(50, 65, false, 3_000L, ctx); // PUSH_BUTTON while IDLE
        assertEquals(5, swings.get());
        pachinko.handleClick(118, 20, false, 3_100L, ctx); // LEND_COINS
        assertEquals(6, swings.get());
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
