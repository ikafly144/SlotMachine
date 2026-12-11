package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.Nullable;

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

    void cancelPlay();

    void resetRam();

    default @Nullable String getDebugFlagName() {
        return null;
    }

    default void nextDebugFlag() {
    }

    void tick(long tick, long nowMs, MachineContext context);

    void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context);

    default void onLoad(MachineContext context) {
    }

    String serializeState();

    MachineSnapshot snapshot();
}
