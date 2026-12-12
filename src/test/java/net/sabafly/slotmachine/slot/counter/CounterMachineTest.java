package net.sabafly.slotmachine.slot.counter;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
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

        engine.handleClick(64, 100, false, 1000L, ctx);
        assertTrue(openedPrize.get());
        assertFalse(openedExchange.get());

        CounterMachineEngine ce = (CounterMachineEngine) engine;
        assertTrue(ce.getClickFlashTicks() > 0);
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

        engine.handleClick(64, 100, false, 1000L, ctx);
        assertFalse(openedPrize.get());
        assertTrue(openedExchange.get());

        byte[] map = type.renderer().render(engine, 12L, 64, 100);
        assertEquals(128 * 128, map.length);
        assertFalse(engine.getOverlayLines(12L).isEmpty());
        assertFalse(engine.getOverlayItems(12L).isEmpty());
    }

    @Test
    void idleCounterThrottlesMapAndOverlayUpdatesBetweenQuantizedSteps() {
        CounterMachineEngine prizeEngine = new CounterMachineEngine(
                PrizeCounterMachineType.ID, CounterMachineEngine.CounterKind.PRIZE_COUNTER, new SlotStats()
        );
        CounterScreenRenderer prizeRenderer = new CounterScreenRenderer(CounterMachineEngine.CounterKind.PRIZE_COUNTER);

        // Within ticks 0..4, overlay items and map frame must stay identical (0 bytes/packets sent)
        var items0 = prizeEngine.getOverlayItems(0L);
        var items4 = prizeEngine.getOverlayItems(4L);
        assertEquals(items0, items4, "Overlay items must stay quantized across 5-tick window");

        byte[] frame0 = prizeRenderer.render(prizeEngine, 0L, -1, -1);
        byte[] frame9 = prizeRenderer.render(prizeEngine, 9L, -1, -1);
        assertArrayEquals(frame0, frame9, "Idle counter screen must stay identical across 10-tick window");
    }
}
