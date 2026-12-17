// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.counter;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.packet.VirtualScreen;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class CounterMachineTest {

    @Test
    void prizeCounterOpensPrizeMenuHidesTrayAndRenders128x128() {
        PrizeCounterMachineType type = new PrizeCounterMachineType();
        assertEquals(Key.key("slotmachine", "prize_counter"), type.id());
        SlotMachineEngine engine = type.createNewEngine();

        assertFalse(engine.showTray(), "Prize counter must not render a coin tray");
        assertTrue(engine.requiresPurchasePermissionOnly(), "Prize counter should only require purchase permission");
        assertFalse(engine.supportsSeating());
        assertFalse(engine.canAcceptMedals());

        AtomicBoolean openedPrize = new AtomicBoolean(false);
        AtomicBoolean openedExchange = new AtomicBoolean(false);
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) {}
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {}
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
            @Override public void requestOpenPrizeMenu() { openedPrize.set(true); }
            @Override public void requestOpenExchangeMenu() { openedExchange.set(true); }
        };

        byte[] idleMap = type.renderer().render(engine, 10L, -1, -1);
        engine.handleClick(64, 100, false, 1000L, ctx);
        assertTrue(openedPrize.get());
        assertFalse(openedExchange.get());

        CounterMachineEngine ce = (CounterMachineEngine) engine;
        assertTrue(ce.getClickFlashTicks() > 0);
        byte[] flashMap = type.renderer().render(engine, 10L, 64, 100);
        assertNotNull(VirtualScreen.computeDirtyRect(idleMap, flashMap), "Click should visibly highlight the window");

        for (int t = 0; t < 15; t++) {
            engine.tick(t, 1000L + t * 50L, ctx);
        }
        assertEquals(0, ce.getClickFlashTicks());

        byte[] map = type.renderer().render(engine, 10L, 64, 100);
        assertEquals(128 * 128, map.length);
        assertFalse(engine.getOverlayLines(10L).isEmpty());
        assertFalse(engine.getOverlayItems(10L).isEmpty());
    }

    @Test
    void exchangeBoothOpensExchangeMenuHidesTrayAndRenders128x128() {
        ExchangeBoothMachineType type = new ExchangeBoothMachineType();
        assertEquals(Key.key("slotmachine", "exchange_booth"), type.id());
        SlotMachineEngine engine = type.createNewEngine();

        assertFalse(engine.showTray(), "Exchange booth must not render a coin tray");
        assertTrue(engine.requiresPurchasePermissionOnly(), "Exchange booth should only require purchase permission");

        AtomicBoolean openedPrize = new AtomicBoolean(false);
        AtomicBoolean openedExchange = new AtomicBoolean(false);
        MachineContext ctx = new MachineContext() {
            @Override public void playSound(SlotSound sound) {}
            @Override public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {}
            @Override public void playPlayerSound(Key soundKey, float volume, float pitch) {}
            @Override public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {}
            @Override public void requestLend() {}
            @Override public void requestCashout() {}
            @Override public void requestWithdraw() {}
            @Override public void requestOpenPrizeMenu() { openedPrize.set(true); }
            @Override public void requestOpenExchangeMenu() { openedExchange.set(true); }
        };

        byte[] idleMap = type.renderer().render(engine, 12L, -1, -1);
        engine.handleClick(64, 100, false, 1000L, ctx);
        assertFalse(openedPrize.get());
        assertTrue(openedExchange.get());

        byte[] flashMap = type.renderer().render(engine, 12L, 64, 100);
        assertNotNull(VirtualScreen.computeDirtyRect(idleMap, flashMap), "Click should visibly highlight the window");

        byte[] map = type.renderer().render(engine, 12L, 64, 100);
        assertEquals(128 * 128, map.length);
        assertFalse(engine.getOverlayLines(12L).isEmpty());
        assertFalse(engine.getOverlayItems(12L).isEmpty());
    }

    @Test
    void idleCountersKeepStaticOverlayPropsAndCompactLowFrequencyAmbientMapDiffs() {
        for (CounterMachineEngine.CounterKind kind : CounterMachineEngine.CounterKind.values()) {
            CounterMachineEngine engine = new CounterMachineEngine(
                    kind == CounterMachineEngine.CounterKind.PRIZE_COUNTER
                            ? PrizeCounterMachineType.ID
                            : ExchangeBoothMachineType.ID,
                    kind,
                    new SlotStats()
            );
            CounterScreenRenderer renderer = new CounterScreenRenderer(kind);

            // Overlay props and signage are completely static across arbitrary ticks (0 idle entity packets)
            assertEquals(engine.getOverlayItems(0L), engine.getOverlayItems(17L), kind + " props must be static");
            assertEquals(engine.getOverlayItems(0L), engine.getOverlayItems(500L), kind + " props must be static");
            assertEquals(engine.getOverlayLines(0L), engine.getOverlayLines(500L), kind + " signage must be static");

            // Map screen stays identical within the 30-tick ambient window
            byte[] frame0 = renderer.render(engine, 0L, -1, -1);
            byte[] frame29 = renderer.render(engine, CounterScreenRenderer.AMBIENT_STEP_TICKS - 1, -1, -1);
            assertArrayEquals(frame0, frame29, kind + " screen must stay identical across 30-tick ambient window");

            // Ambient toggle at tick 30 must touch only a compact region (low bandwidth)
            byte[] frame30 = renderer.render(engine, CounterScreenRenderer.AMBIENT_STEP_TICKS, -1, -1);
            VirtualScreen.DirtyRect dirty = VirtualScreen.computeDirtyRect(frame0, frame30);
            assertNotNull(dirty, kind + " should have subtle ambient lamp animation");
            int area = dirty.width() * dirty.height();
            assertTrue(area <= 2500, kind + " ambient dirty rect too large: " + dirty.width() + "x" + dirty.height() + " (" + area + " px)");
        }
    }
}
