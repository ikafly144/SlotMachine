package net.sabafly.slotmachine.slot.counter;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
 * Lightweight interactive kiosk/counter machine engine used for
 * the Prize Counter (景品交換所) and Exchange Booth (換金所).
 */
public class CounterMachineEngine implements SlotMachineEngine {

    public enum CounterKind {
        PRIZE_COUNTER,
        EXCHANGE_BOOTH
    }

    private final Key typeId;
    private final CounterKind kind;
    private final SlotStats stats;
    private boolean debug = false;
    private int clickFlashTicks = 0;

    public CounterMachineEngine(Key typeId, CounterKind kind, SlotStats stats) {
        this.typeId = typeId;
        this.kind = kind;
        this.stats = stats != null ? stats : new SlotStats();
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
        if (kind == CounterKind.PRIZE_COUNTER) {
            Component title = Component.text("★ 景品交換所 ★", NamedTextColor.GOLD, TextDecoration.BOLD);
            Component sub = Component.text("クリックで景品交換", NamedTextColor.YELLOW);
            return List.of(
                    new OverlayLine("header", 0.0, 0.43, 0.04, 0.23f, 0xCC1E1B4B, true, title),
                    new OverlayLine("hint", 0.0, -0.34, 0.04, 0.16f, 0xAA0F172A, true, sub)
            );
        }
        Component title = Component.text("★ 換金所 ★", NamedTextColor.GREEN, TextDecoration.BOLD);
        Component sub = Component.text("クリックで特殊景品を換金", NamedTextColor.AQUA);
        return List.of(
                new OverlayLine("header", 0.0, 0.43, 0.04, 0.23f, 0xCC064E3B, true, title),
                new OverlayLine("hint", 0.0, -0.34, 0.04, 0.16f, 0xAA022C22, true, sub)
        );
    }

    @Override
    public List<OverlayItem> getOverlayItems(long tick) {
        long animTick = (tick / 5L) * 5L;
        float spin = (float) ((animTick % 80) * (Math.PI * 2.0 / 80.0));
        double bob = Math.sin(animTick * 0.12) * 0.025;
        if (kind == CounterKind.PRIZE_COUNTER) {
            return List.of(
                    new OverlayItem("showcase_main", 0.0, 0.04 + bob, 0.11, 0.30f, spin, "nether_star", true),
                    new OverlayItem("showcase_left", -0.26, -0.04 - bob * 0.6, 0.08, 0.18f, -spin * 0.8f, "gold_ingot", true),
                    new OverlayItem("showcase_right", 0.26, -0.04 - bob * 0.6, 0.08, 0.18f, spin * 0.8f, "diamond", true)
            );
        }
        return List.of(
                new OverlayItem("showcase_main", 0.0, 0.04 + bob, 0.11, 0.30f, spin, "emerald", true),
                new OverlayItem("showcase_left", -0.26, -0.04 - bob * 0.6, 0.08, 0.18f, -spin * 0.8f, "gold_block", false),
                new OverlayItem("showcase_right", 0.26, -0.04 - bob * 0.6, 0.08, 0.18f, spin * 0.8f, "emerald_block", false)
        );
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
        context.playPlayerSound(Key.key("minecraft:ui.button.click"), 1.0f, 1.15f);
        if (kind == CounterKind.PRIZE_COUNTER) {
            context.spawnParticle("end_rod", 0.0, 0.04, 0.14, 10, 0.20, 0.04);
            context.requestOpenPrizeMenu();
        } else {
            context.spawnParticle("happy_villager", 0.0, 0.04, 0.14, 10, 0.20, 0.04);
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
