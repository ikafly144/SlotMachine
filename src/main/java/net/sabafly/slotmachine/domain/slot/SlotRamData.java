package net.sabafly.slotmachine.domain.slot;

import org.jetbrains.annotations.Nullable;

public class SlotRamData {
    public long coin = 0L;
    public long tray = 0L;
    public long payOut = 0L;
    public @Nullable SpinOutcome estOutcome = null;
    public long gameCount = 0L;
    public int bonusCoinCount = 0;
    public @Nullable Flag bonusFlag = null;
    public boolean bonusAnnounced = false;
    public boolean replay = false;

    public SlotRamData copy() {
        SlotRamData copy = new SlotRamData();
        copy.coin = this.coin;
        copy.tray = this.tray;
        copy.payOut = this.payOut;
        copy.estOutcome = this.estOutcome;
        copy.gameCount = this.gameCount;
        copy.bonusCoinCount = this.bonusCoinCount;
        copy.bonusFlag = this.bonusFlag;
        copy.bonusAnnounced = this.bonusAnnounced;
        copy.replay = this.replay;
        return copy;
    }
}
