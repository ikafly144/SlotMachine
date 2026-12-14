// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public interface SlotMachineEngine {
    Key typeId();

    SlotStatus getStatus();

    int getSettingId();

    int setSettingId(int settingId);

    void nextSetting();

    int getMaxSetting();

    boolean isDebug();

    void setDebug(boolean debug);

    default void toggleDebug() {
        setDebug(!isDebug());
    }

    long getCredit();

    long getTray();

    long getPayOut();

    long getGameCount();

    SlotStats getStatsSnapshot();

    default long getGamesSinceLastBonus() {
        return 0L;
    }

    default long getNetProfitMedals() {
        SlotStats s = getStatsSnapshot();
        return (s.totalPayOut + getCredit() + getTray() + getPayOut()) - s.totalPayIn - s.baselineMedals;
    }

    default boolean isBonusActiveForChart() {
        return false;
    }

    default boolean isBallCurrency() {
        return false;
    }

    default int getDataCounterPageCount() {
        return 2;
    }

    default void resetStats() {
    }

    void addPayout(long amount);

    default void addMedals(long medals) {
        addPayout(medals);
    }

    default boolean canAcceptMedals() {
        return getStatus() == SlotStatus.IDLE && getPayOut() == 0;
    }

    void addPayInStat(long amount);

    @Nullable CashoutResult tryCashOut();

    void restoreCashedOutCoins(long creditAmount, long trayAmount);

    default void restoreCashedOutCoins(long creditAmount, long trayAmount, long cashedOutMedals) {
        restoreCashedOutCoins(creditAmount, trayAmount);
    }

    void cancelPlay();

    void resetRam();

    default @Nullable String getDebugFlagName() {
        return null;
    }

    default void nextDebugFlag() {
    }

    default boolean supportsSeating() {
        return false;
    }

    default boolean useCompactTray() {
        return false;
    }

    default boolean showTray() {
        return true;
    }

    default String trayCountMessageKey() {
        return "display.tray-count";
    }

    default boolean requiresPurchasePermissionOnly() {
        return false;
    }

    default boolean isSeatedClickButton(int px, int py) {
        return false;
    }

    default void handleSeatInput(boolean left, boolean right, boolean jump, MachineContext context) {
    }

    default void handleSeatInput(
            boolean forward,
            boolean backward,
            boolean left,
            boolean right,
            boolean jump,
            long nowMs,
            MachineContext context
    ) {
        handleSeatInput(left, right, jump, context);
    }

    default void onSeatChanged(boolean seated) {
    }

    default List<OverlayLine> getOverlayLines(long tick) {
        return List.of();
    }

    default List<OverlayItem> getOverlayItems(long tick) {
        return List.of();
    }

    default List<OverlayMob> getOverlayMobs(long tick) {
        return List.of();
    }

    default boolean needsHighFrameRate() {
        return false;
    }

    default void subTick(long nowMs) {
    }

    void tick(long tick, long nowMs, MachineContext context);

    void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context);

    default void onLoad(MachineContext context) {
    }

    String serializeState();

    MachineSnapshot snapshot();
}
