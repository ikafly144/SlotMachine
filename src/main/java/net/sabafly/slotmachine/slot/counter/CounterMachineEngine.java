// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.counter;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.sabafly.slotmachine.config.MessageService;
import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.OverlayItem;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Lightweight interactive service-window / teller counter engine used for
 * the Prize Counter and Exchange Booth.
 */
public class CounterMachineEngine implements SlotMachineEngine {

    public enum CounterKind {
        PRIZE_COUNTER,
        EXCHANGE_BOOTH
    }

    private static final List<OverlayLine> DEFAULT_PRIZE_OVERLAY_LINES = List.of(
            new OverlayLine(
                    "sign",
                    0.0, 0.44, 0.03, 0.18f, 0x882A1B12, true,
                    Component.text("Prize Counter", NamedTextColor.GOLD, TextDecoration.BOLD)
            ),
            new OverlayLine(
                    "hint",
                    0.0, -0.39, 0.03, 0.12f, 0x661C120C, false,
                    Component.text("Click to redeem", NamedTextColor.GRAY)
            )
    );

    private static final List<OverlayLine> DEFAULT_EXCHANGE_OVERLAY_LINES = List.of(
            new OverlayLine(
                    "sign",
                    0.0, 0.44, 0.03, 0.18f, 0x880B2E22, true,
                    Component.text("Exchange Booth", NamedTextColor.GREEN, TextDecoration.BOLD)
            ),
            new OverlayLine(
                    "hint",
                    0.0, -0.39, 0.03, 0.12f, 0x6614191F, false,
                    Component.text("Click to cash out", NamedTextColor.GRAY)
            )
    );

    // Static resting props on the showcase shelves and pass-through trays (0 idle entity packets/sec)
    private static final List<OverlayItem> PRIZE_OVERLAY_ITEMS = List.of(
            new OverlayItem("tray_sample", 0.0, -0.17, 0.06, 0.16f, 0.35f, "gold_ingot", false),
            new OverlayItem("shelf_left", -0.22, 0.02, 0.05, 0.14f, -0.25f, "diamond", false),
            new OverlayItem("shelf_right", 0.22, 0.02, 0.05, 0.14f, 0.25f, "nether_star", true)
    );

    private static final List<OverlayItem> EXCHANGE_OVERLAY_ITEMS = List.of(
            new OverlayItem("tray_cash", 0.0, -0.17, 0.06, 0.16f, 0.30f, "emerald", false)
    );

    private final Key typeId;
    private final CounterKind kind;
    private final SlotStats stats;
    private final @Nullable MessageService messages;
    private boolean debug = false;
    private int clickFlashTicks = 0;

    private volatile long cachedGeneration = -1L;
    private volatile @Nullable List<OverlayLine> cachedOverlayLines;

    public CounterMachineEngine(Key typeId, CounterKind kind, SlotStats stats) {
        this(typeId, kind, stats, null);
    }

    public CounterMachineEngine(Key typeId, CounterKind kind, SlotStats stats, @Nullable MessageService messages) {
        this.typeId = typeId;
        this.kind = kind;
        this.stats = stats != null ? stats : new SlotStats();
        this.messages = messages;
    }

    public CounterKind getKind() {
        return kind;
    }

    public synchronized int getClickFlashTicks() {
        return clickFlashTicks;
    }

    @Override
    public Key typeId() {
        return typeId;
    }

    @Override
    public SlotStatus getStatus() {
        return SlotStatus.IDLE;
    }

    @Override
    public int getSettingId() {
        return 1;
    }

    @Override
    public int setSettingId(int settingId) {
        return 1;
    }

    @Override
    public void nextSetting() {
    }

    @Override
    public int getMaxSetting() {
        return 1;
    }

    @Override
    public synchronized boolean isDebug() {
        return debug;
    }

    @Override
    public synchronized void setDebug(boolean debug) {
        this.debug = debug;
    }

    @Override
    public long getCredit() {
        return 0L;
    }

    @Override
    public long getTray() {
        return 0L;
    }

    @Override
    public long getPayOut() {
        return 0L;
    }

    @Override
    public long getGameCount() {
        return 0L;
    }

    @Override
    public SlotStats getStatsSnapshot() {
        return stats.copy();
    }

    @Override
    public long getStatsFingerprint() {
        return stats.visualFingerprint();
    }

    @Override
    public boolean supportsRenderFingerprint() {
        return true;
    }

    @Override
    public synchronized long computeRenderFingerprint(long tick, long nowMs, int lastClickX, int lastClickY) {
        long ambientPhase = (tick / CounterScreenRenderer.AMBIENT_STEP_TICKS) & 1L;
        long flashBit = clickFlashTicks > 0 ? 1L : 0L;
        return ((long) kind.ordinal() << 2) | (ambientPhase << 1) | flashBit;
    }

    @Override
    public void addPayout(long amount) {
    }

    @Override
    public boolean canAcceptMedals() {
        return false;
    }

    @Override
    public void addPayInStat(long amount) {
    }

    @Override
    public @Nullable CashoutResult tryCashOut() {
        return null;
    }

    @Override
    public void restoreCashedOutCoins(long creditAmount, long trayAmount) {
    }

    @Override
    public void cancelPlay() {
    }

    @Override
    public void resetRam() {
        synchronized (this) {
            clickFlashTicks = 0;
        }
    }

    @Override
    public boolean showTray() {
        return false;
    }

    @Override
    public boolean requiresPurchasePermissionOnly() {
        return true;
    }

    @Override
    public List<OverlayLine> getOverlayLines(long tick) {
        if (messages == null) {
            return kind == CounterKind.PRIZE_COUNTER ? DEFAULT_PRIZE_OVERLAY_LINES : DEFAULT_EXCHANGE_OVERLAY_LINES;
        }
        long generation = messages.getReloadGeneration();
        List<OverlayLine> cached = cachedOverlayLines;
        if (cached != null && cachedGeneration == generation) {
            return cached;
        }
        String signKey = kind == CounterKind.PRIZE_COUNTER ? "display.prize-counter-sign" : "display.exchange-booth-sign";
        String hintKey = kind == CounterKind.PRIZE_COUNTER ? "display.prize-counter-hint" : "display.exchange-booth-hint";
        int signBg = kind == CounterKind.PRIZE_COUNTER ? 0x882A1B12 : 0x880B2E22;
        int hintBg = kind == CounterKind.PRIZE_COUNTER ? 0x661C120C : 0x6614191F;
        List<OverlayLine> built = List.of(
                new OverlayLine("sign", 0.0, 0.44, 0.03, 0.18f, signBg, true, messages.get(signKey)),
                new OverlayLine("hint", 0.0, -0.39, 0.03, 0.12f, hintBg, false, messages.get(hintKey))
        );
        cachedOverlayLines = built;
        cachedGeneration = generation;
        return built;
    }

    @Override
    public List<OverlayItem> getOverlayItems(long tick) {
        return kind == CounterKind.PRIZE_COUNTER ? PRIZE_OVERLAY_ITEMS : EXCHANGE_OVERLAY_ITEMS;
    }

    @Override
    public synchronized void tick(long tick, long nowMs, MachineContext context) {
        if (clickFlashTicks > 0) {
            clickFlashTicks--;
        }
    }

    @Override
    public void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context) {
        synchronized (this) {
            clickFlashTicks = 10;
        }
        if (!isAttack) {
            context.swingHand();
        }
        if (kind == CounterKind.PRIZE_COUNTER) {
            context.playPlayerSound(Key.key("minecraft:block.note_block.bell"), 0.8f, 1.45f);
            context.spawnParticle("end_rod", 0.0, -0.16, 0.10, 5, 0.12, 0.02);
            context.requestOpenPrizeMenu();
        } else {
            context.playPlayerSound(Key.key("minecraft:entity.experience_orb.pickup"), 0.6f, 1.25f);
            context.spawnParticle("happy_villager", 0.0, -0.16, 0.10, 5, 0.12, 0.02);
            context.requestOpenExchangeMenu();
        }
    }

    @Override
    public String serializeState() {
        return "{}";
    }

    @Override
    public MachineSnapshot snapshot() {
        return new MachineSnapshot(1, 0L, 0L, 0L, 0L, "{}", stats.copy());
    }
}
