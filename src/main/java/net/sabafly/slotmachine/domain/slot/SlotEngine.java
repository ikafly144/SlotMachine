package net.sabafly.slotmachine.domain.slot;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;

public class SlotEngine {

    public static final int BIG_BONUS_MAX_COINS = 280;
    public static final int REGULAR_BONUS_MAX_COINS = 98;

    private final WheelSet wheelSet;
    private final SettingSet settingSet;
    private final Reel[] reels;
    private final SlotRamData ram;
    private final SlotStats stats;

    private int settingId;
    private SlotStatus status = SlotStatus.IDLE;
    private boolean debug = false;
    private @Nullable SpinOutcome spinOutcome = null;
    private @Nullable PayLine highlightLine = null;
    private @Nullable Flag highlightFlag = null;

    public SlotEngine(WheelSet wheelSet, SettingSet settingSet, int settingId) {
        this(wheelSet, settingSet, settingId, new SlotRamData(), new SlotStats());
    }

    public SlotEngine(WheelSet wheelSet, SettingSet settingSet, int settingId, SlotRamData ram, SlotStats stats) {
        this.wheelSet = wheelSet;
        this.settingSet = settingSet;
        this.settingId = Math.max(1, Math.min(settingSet.size(), settingId));
        this.ram = ram;
        this.stats = stats;
        this.reels = new Reel[]{
                new Reel(wheelSet.getPatterns(ReelPosition.LEFT), ReelPosition.LEFT),
                new Reel(wheelSet.getPatterns(ReelPosition.CENTER), ReelPosition.CENTER),
                new Reel(wheelSet.getPatterns(ReelPosition.RIGHT), ReelPosition.RIGHT)
        };
    }

    public synchronized boolean stepReels(long tick) {
        boolean moved = false;
        for (Reel reel : reels) {
            if (reel.isRunning() && (tick + reel.getPos().getIndex()) % 2 == 1) {
                reel.step();
                moved = true;
            }
        }
        return moved;
    }

    public synchronized boolean processPayoutTick(long tick) {
        if (tick % 3 != 0 || ram.payOut <= 0) {
            return false;
        }
        ram.payOut--;
        ram.coin++;
        if (isBonusNow()) {
            ram.bonusCoinCount++;
            int limit = ram.bonusFlag.isBigBonus() ? BIG_BONUS_MAX_COINS : REGULAR_BONUS_MAX_COINS;
            if (ram.bonusCoinCount >= limit) {
                ram.bonusFlag = null;
                ram.bonusCoinCount = 0;
                ram.bonusAnnounced = false;
            }
        }
        return true;
    }

    public synchronized StartResult start(RandomGenerator rng) {
        if (status != SlotStatus.IDLE || ram.payOut > 0) {
            return StartResult.BUSY;
        }
        int requiredCoin = isBonusNow() ? 1 : 3;
        if (!ram.replay && ram.coin < requiredCoin) {
            return StartResult.INSUFFICIENT_COINS;
        }
        if (!ram.replay) {
            ram.coin -= requiredCoin;
        }
        this.highlightLine = null;
        this.highlightFlag = null;
        ram.gameCount++;
        ram.replay = false;

        boolean bonusHeld = ram.estOutcome != null && ram.estOutcome.flag().isBonus();
        if (!bonusHeld) {
            Setting activeSetting = isBonusNow() ? Setting.BONUS : settingSet.get(settingId);
            ram.estOutcome = Flag.generate(rng, activeSetting);
            if (!ram.bonusAnnounced && ram.estOutcome != null && ram.estOutcome.flag().isBonus() && ram.estOutcome.earlyAnnounce()) {
                ram.bonusAnnounced = true;
                ram.estOutcome = ram.estOutcome.withoutCherry();
            }
            this.spinOutcome = ram.estOutcome;
        } else {
            // A bonus flag is already held (e.g. GOGO CHANCE); still draw small roles on this spin
            SpinOutcome drawn = Flag.generate(rng, settingSet.get(settingId));
            this.spinOutcome = (drawn != null && !drawn.flag().isBonus()) ? drawn : ram.estOutcome;
        }

        status = SlotStatus.PLAYING;
        for (Reel reel : reels) {
            reel.start();
        }
        return StartResult.STARTED;
    }

    public synchronized StopResult stopReel(@NotNull ReelPosition pos) {
        Reel target = getReel(pos);
        if (!status.isPlaying() || !target.isRunning()) {
            return StopResult.IGNORED;
        }
        SpinOutcome activeOutcome = this.spinOutcome != null ? this.spinOutcome : ram.estOutcome;
        int stepCount = calculateStepCount(activeOutcome, pos);
        target.stop(stepCount);

        if (!areAllReelsStopped()) {
            return new StopResult(true, false, null, false, false, false);
        }

        this.highlightLine = null;
        this.highlightFlag = null;
        this.status = SlotStatus.IDLE;
        this.spinOutcome = null;

        Flag matchedFlag = findMatchedFlag();
        SpinOutcome heldOutcome = ram.estOutcome;
        boolean bonusAnnouncedNow = false;

        if (!ram.bonusAnnounced && heldOutcome != null && heldOutcome.flag().isBonus()) {
            ram.bonusAnnounced = true;
            ram.estOutcome = heldOutcome.withoutCherry();
            bonusAnnouncedNow = true;
        }

        if (matchedFlag == null) {
            return new StopResult(true, true, null, bonusAnnouncedNow, false, true);
        }

        if (matchedFlag == Flag.F_REPLAY) {
            ram.replay = true;
        }
        if (matchedFlag.isBonus() || ram.estOutcome == null || !ram.estOutcome.flag().isBonus()) {
            ram.estOutcome = null;
        }
        ram.payOut += matchedFlag.getCoin();
        stats.totalPayIn += matchedFlag.getCoin();
        stats.totalGameCount++;
        this.highlightFlag = matchedFlag;
        this.highlightLine = findFlagLine(matchedFlag);

        boolean bonusStarted = false;
        if (matchedFlag.isBonus()) {
            if (matchedFlag.isBigBonus()) {
                stats.totalBigBonusCount++;
            }
            stats.totalBonusCount++;
            ram.bonusAnnounced = false;
            ram.bonusFlag = matchedFlag;
            ram.bonusCoinCount = 0;
            stats.totalBonusPayOut += matchedFlag.getCoin();
            bonusStarted = true;
        }
        return new StopResult(true, true, matchedFlag, bonusAnnouncedNow, bonusStarted, false);
    }

    public synchronized void cancelPlay() {
        ram.bonusFlag = null;
        endPlay();
    }

    public synchronized @Nullable CashoutResult tryCashOut() {
        if (status != SlotStatus.IDLE || ram.payOut > 0) {
            return null;
        }
        long games = ram.gameCount;
        long payout = ram.coin;
        if (payout > 0) {
            stats.totalPayOut += payout;
            ram.coin = 0;
        }
        endPlay();
        return new CashoutResult(payout, games);
    }

    public synchronized long cashOutCoins() {
        CashoutResult result = tryCashOut();
        return result != null ? result.coins() : -1L;
    }

    public synchronized void restoreCashedOutCoins(long amount) {
        if (amount > 0) {
            ram.coin += amount;
            stats.totalPayOut = Math.max(0L, stats.totalPayOut - amount);
        }
    }

    private void endPlay() {
        for (Reel reel : reels) {
            reel.stop(0);
        }
        this.spinOutcome = null;
        this.status = SlotStatus.IDLE;
    }

    public synchronized void addPayout(long amount) {
        if (amount > 0) {
            ram.payOut += amount;
        }
    }

    public synchronized void addPayInStat(long amount) {
        if (amount > 0) {
            stats.totalPayIn += amount;
        }
    }

    public synchronized void nextSetting() {
        this.settingId++;
        if (this.settingId > settingSet.size()) {
            this.settingId = 1;
        }
    }

    public synchronized void nextDebugFlag() {
        Flag[] flags = Flag.values();
        int nextIdx = ram.estOutcome == null ? 0 : (ram.estOutcome.flag().ordinal() + 1) % flags.length;
        ram.estOutcome = new SpinOutcome(flags[nextIdx], false, false);
    }

    public synchronized void resetRam() {
        ram.coin = 0;
        ram.payOut = 0;
        ram.estOutcome = null;
        ram.gameCount = 0;
        ram.bonusCoinCount = 0;
        ram.bonusFlag = null;
        ram.bonusAnnounced = false;
        ram.replay = false;
        this.highlightFlag = null;
        this.highlightLine = null;
        endPlay();
    }

    public synchronized void toggleDebug() {
        this.debug = !this.debug;
    }

    public synchronized void setDebug(boolean debug) {
        this.debug = debug;
    }

    public synchronized boolean isDebug() {
        return debug;
    }

    public synchronized SlotStatus getStatus() {
        return status;
    }

    public synchronized void setStatus(SlotStatus status) {
        this.status = status;
    }

    public synchronized boolean isBonusNow() {
        return ram.bonusFlag != null;
    }

    public synchronized boolean isBonusAnnounced() {
        return ram.bonusAnnounced;
    }

    public synchronized int getSettingId() {
        return settingId;
    }

    public synchronized Setting getSetting() {
        return settingSet.get(settingId);
    }

    public synchronized WheelSet getWheelSet() {
        return wheelSet;
    }

    public synchronized SettingSet getSettingSet() {
        return settingSet;
    }

    public synchronized Reel getReel(ReelPosition pos) {
        return reels[pos.getIndex()];
    }

    public synchronized SlotRamData getRamSnapshot() {
        return ram.copy();
    }

    public synchronized SlotStats getStatsSnapshot() {
        return stats.copy();
    }

    public synchronized @Nullable PayLine getHighlightLine() {
        return highlightLine;
    }

    public synchronized @Nullable Flag getHighlightFlag() {
        return highlightFlag;
    }

    private boolean areAllReelsStopped() {
        return Arrays.stream(reels).allMatch(Reel::isStopped);
    }

    private int stoppedReelCount() {
        int count = 0;
        for (Reel reel : reels) {
            if (reel.isStopped()) count++;
        }
        return count;
    }

    private List<Reel> getStoppedReels() {
        List<Reel> list = new ArrayList<>();
        for (ReelPosition pos : ReelPosition.values()) {
            Reel reel = getReel(pos);
            if (reel.isStopped()) list.add(reel);
        }
        return list;
    }

    public synchronized @Nullable Flag findMatchedFlag() {
        return findMatchedFlag(0, 0, 0);
    }

    private @Nullable Flag findMatchedFlag(int leftShift, int centerShift, int rightShift) {
        for (PayLine line : PayLine.values()) {
            Flag matched = Flag.matchLine(
                    getReel(ReelPosition.LEFT).getPattern(line.get(ReelPosition.LEFT) + leftShift),
                    getReel(ReelPosition.CENTER).getPattern(line.get(ReelPosition.CENTER) + centerShift),
                    getReel(ReelPosition.RIGHT).getPattern(line.get(ReelPosition.RIGHT) + rightShift)
            );
            if (matched != null) {
                return matched;
            }
        }
        return null;
    }

    private @Nullable Flag findFlagShifted(ReelPosition pos, int shift) {
        int left = getReel(ReelPosition.LEFT).getLength() + (pos == ReelPosition.LEFT ? shift : 0);
        int center = getReel(ReelPosition.CENTER).getLength() + (pos == ReelPosition.CENTER ? shift : 0);
        int right = getReel(ReelPosition.RIGHT).getLength() + (pos == ReelPosition.RIGHT ? shift : 0);
        return findMatchedFlag(left, center, right);
    }

    private @Nullable PayLine findFlagLine(Flag flag) {
        for (PayLine line : PayLine.values()) {
            Flag matched = Flag.matchLine(
                    getReel(ReelPosition.LEFT).getPattern(line.get(ReelPosition.LEFT)),
                    getReel(ReelPosition.CENTER).getPattern(line.get(ReelPosition.CENTER)),
                    getReel(ReelPosition.RIGHT).getPattern(line.get(ReelPosition.RIGHT))
            );
            if (matched == flag) {
                return line;
            }
        }
        return null;
    }

    private int calculateStepCount(@Nullable SpinOutcome outcome, ReelPosition pos) {
        Reel wheel = getReel(pos);
        WheelPattern[] window = wheel.getWindowPatterns();

        if (outcome != null) {
            Flag flag = outcome.flag();
            for (int i = 0; i < window.length - 2; i++) {
                if (outcome.isCherry() && pos == ReelPosition.LEFT) {
                    if (Arrays.stream(window).skip(i).limit(3).anyMatch(p -> p == WheelPattern.CHERRY)) {
                        return i;
                    }
                } else if (flag.getWheelPatterns().size() == 3) {
                    if (!Arrays.stream(window).allMatch(p -> pos != ReelPosition.LEFT || p != WheelPattern.CHERRY)) {
                        continue;
                    }
                    WheelPattern targetPattern = flag.getWheelPatterns().get(pos.getIndex());
                    switch (stoppedReelCount()) {
                        case 0 -> {
                            if (Arrays.stream(window).skip(i).limit(3).anyMatch(p -> p == targetPattern)) {
                                return i;
                            }
                        }
                        case 1 -> {
                            List<Reel> stopped = getStoppedReels();
                            WheelPattern[] stoppedPatterns = stopped.getFirst().getWindowPatterns();
                            if (Arrays.stream(window).skip(i).limit(3).noneMatch(p -> p == targetPattern)) {
                                continue;
                            }
                            if (stopped.getFirst().getPos() == ReelPosition.CENTER) {
                                if (stoppedPatterns[1] == targetPattern && (wheel.getPattern(i) == targetPattern || wheel.getPattern(i + 2) == targetPattern))
                                    return i;
                                else if (stoppedPatterns[0] == targetPattern && wheel.getPattern(i) == targetPattern)
                                    return i;
                                else if (stoppedPatterns[2] == targetPattern && wheel.getPattern(i + 2) == targetPattern)
                                    return i;
                            } else if (pos == ReelPosition.CENTER) {
                                if (stoppedPatterns[1] == targetPattern && wheel.getPattern(i + 1) == targetPattern)
                                    return i;
                                else if (stoppedPatterns[0] == targetPattern && (wheel.getPattern(i) == targetPattern || wheel.getPattern(i + 1) == targetPattern))
                                    return i;
                                else if (stoppedPatterns[2] == targetPattern && (wheel.getPattern(i + 2) == targetPattern || wheel.getPattern(i + 1) == targetPattern))
                                    return i;
                            } else {
                                if (stoppedPatterns[1] == targetPattern && wheel.getPattern(i + 1) == targetPattern)
                                    return i;
                                else if ((stoppedPatterns[0] == targetPattern || stoppedPatterns[2] == targetPattern)
                                        && (wheel.getPattern(i) == targetPattern || wheel.getPattern(i + 2) == targetPattern))
                                    return i;
                            }
                        }
                        case 2 -> {
                            if (pos == ReelPosition.LEFT && Arrays.stream(window).skip(i).limit(3).anyMatch(p -> p == WheelPattern.CHERRY)) {
                                continue;
                            }
                            Flag f = findFlagShifted(pos, i);
                            if (f == flag) return i;
                        }
                    }
                }
            }
        }

        // Miss fallback
        if (stoppedReelCount() == 2) {
            for (int i = 0; i < wheel.getLength() - 2; i++) {
                if (findFlagShifted(pos, i) == null) return i;
            }
        } else {
            for (int i = 0; i < wheel.getLength() - 2; i++) {
                if (pos != ReelPosition.LEFT) return i;
                if (Arrays.stream(window).skip(i).limit(3).noneMatch(p -> p == WheelPattern.CHERRY)) {
                    return i;
                }
            }
        }
        return 0;
    }

    public enum StartResult {
        STARTED,
        BUSY,
        INSUFFICIENT_COINS
    }

    public record CashoutResult(long coins, long games) {}

    public record StopResult(
            boolean accepted,
            boolean allStopped,
            @Nullable Flag matchedFlag,
            boolean bonusAnnouncedNow,
            boolean bonusStarted,
            boolean lost
    ) {
        public static final StopResult IGNORED = new StopResult(false, false, null, false, false, false);
    }
}
