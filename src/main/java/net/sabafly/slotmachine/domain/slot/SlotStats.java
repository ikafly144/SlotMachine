package net.sabafly.slotmachine.domain.slot;

public class SlotStats {
    public long totalPayIn = 0L;
    public long totalPayOut = 0L;
    public long totalGameCount = 0L;
    public int totalBonusCount = 0;
    public int totalBonusPayOut = 0;
    public int totalBigBonusCount = 0;

    public SlotStats copy() {
        SlotStats copy = new SlotStats();
        copy.totalPayIn = this.totalPayIn;
        copy.totalPayOut = this.totalPayOut;
        copy.totalGameCount = this.totalGameCount;
        copy.totalBonusCount = this.totalBonusCount;
        copy.totalBonusPayOut = this.totalBonusPayOut;
        copy.totalBigBonusCount = this.totalBigBonusCount;
        return copy;
    }
}
