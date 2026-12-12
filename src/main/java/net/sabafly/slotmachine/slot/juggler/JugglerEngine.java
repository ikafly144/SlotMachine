package net.sabafly.slotmachine.slot.juggler;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

public class JugglerEngine implements SlotMachineEngine {

    public static final int BIG_BONUS_MAX_COINS = 252;
    public static final int REGULAR_BONUS_MAX_COINS = 96;
    public static final long MAX_CREDIT = 50L;
    public static final long WAIT_MILLIS = 4100L;
    public static final double REEL_RPM = 80.0;
    private static final long MAX_REEL_DELTA_MS = 200L;

    private final Key typeId;
    private final WheelSet wheelSet;
    private final SettingSet settingSet;
    private final Reel[] reels;
    private final JugglerRamData ram;
    private final SlotStats stats;

    private int settingId;
    private SlotStatus status = SlotStatus.IDLE;
    private boolean debug = false;
    private @Nullable SpinOutcome spinOutcome = null;
    private long lastSpinStartMs = 0L;
    private long lastReelUpdateMs = 0L;
    private StartEffect lastStartEffect = StartEffect.NORMAL;
    private @Nullable PayLine highlightLine = null;
    private @Nullable Flag highlightFlag = null;

    private boolean seated = false;
    private boolean prevInputForward = false;
    private boolean prevInputBackward = false;
    private boolean prevInputLeft = false;
    private boolean prevInputRight = false;
    private boolean prevInputJump = false;

    public JugglerEngine(WheelSet wheelSet, SettingSet settingSet, int settingId) {
        this(JugglerMachineType.ID, wheelSet, settingSet, settingId, new JugglerRamData(), new SlotStats());
    }

    public JugglerEngine(
            Key typeId,
            WheelSet wheelSet,
            SettingSet settingSet,
            int settingId,
            JugglerRamData ram,
            SlotStats stats
    ) {
        this.typeId = typeId;
        this.wheelSet = wheelSet;
        this.settingSet = settingSet;
        this.settingId = Math.max(1, Math.min(settingSet.size(), settingId));
        this.ram = ram;
        this.stats = stats;
        if (ram.savedReelIndices != null && ram.savedReelIndices.length == 3) {
            this.reels = new Reel[]{
                    new Reel(wheelSet.getPatterns(ReelPosition.LEFT), ReelPosition.LEFT, ram.savedReelIndices[0]),
                    new Reel(wheelSet.getPatterns(ReelPosition.CENTER), ReelPosition.CENTER, ram.savedReelIndices[1]),
                    new Reel(wheelSet.getPatterns(ReelPosition.RIGHT), ReelPosition.RIGHT, ram.savedReelIndices[2])
            };
        } else {
            this.reels = new Reel[]{
                    new Reel(wheelSet.getPatterns(ReelPosition.LEFT), ReelPosition.LEFT),
                    new Reel(wheelSet.getPatterns(ReelPosition.CENTER), ReelPosition.CENTER),
                    new Reel(wheelSet.getPatterns(ReelPosition.RIGHT), ReelPosition.RIGHT)
            };
        }
        if (ram.savedStatus == SlotStatus.PLAYING && ram.savedReelRunning != null && ram.savedReelRunning.length == 3) {
            boolean anyRunning = false;
            for (int i = 0; i < 3; i++) {
                if (ram.savedReelRunning[i]) {
                    this.reels[i].start();
                    anyRunning = true;
                }
            }
            if (anyRunning) {
                this.status = SlotStatus.PLAYING;
                this.spinOutcome = ram.savedSpinOutcome != null ? ram.savedSpinOutcome : ram.estOutcome;
            }
        } else if (ram.savedStatus == SlotStatus.WAITING) {
            this.status = SlotStatus.WAITING;
        } else if (ram.savedStatus == SlotStatus.MAINTENANCE) {
            this.status = SlotStatus.MAINTENANCE;
        }
    }

    @Override
    public Key typeId() {
        return typeId;
    }

    @Override
    public void onLoad(MachineContext context) {
        if (isBonusNow()) {
            context.startBgmLoop(SlotSound.BIG_BGM, 6, this::isBonusNow, SlotSound.BIG_END);
        }
    }

    @Override
    public synchronized boolean needsHighFrameRate() {
        return status.isPlaying() && !areAllReelsStopped();
    }

    @Override
    public synchronized void subTick(long nowMs) {
        advanceReels(nowMs);
    }

    @Override
    public void tick(long tick, long nowMs, MachineContext context) {
        if (getStatus() == SlotStatus.WAITING) {
            StartResult waitResult = processWaitTick(ThreadLocalRandom.current(), nowMs);
            if (waitResult == StartResult.STARTED) {
                playStartSound(context);
            }
        }
        advanceReels(nowMs);
        if (processPayoutTick(tick)) {
            context.playSound(SlotSound.PAYOUT_TICK);
        }
    }

    @Override
    public boolean supportsSeating() {
        return true;
    }

    @Override
    public boolean isSeatedClickButton(int px, int py) {
        JugglerScreenRenderer.ButtonAction action = JugglerScreenRenderer.hitTest(px, py);
        return action == JugglerScreenRenderer.ButtonAction.LEND_COINS
                || action == JugglerScreenRenderer.ButtonAction.CASHOUT
                || action == JugglerScreenRenderer.ButtonAction.WITHDRAW_MEDAL;
    }

    @Override
    public synchronized void onSeatChanged(boolean seated) {
        this.seated = seated;
        if (!seated) {
            this.prevInputForward = false;
            this.prevInputBackward = false;
            this.prevInputLeft = false;
            this.prevInputRight = false;
            this.prevInputJump = false;
        }
    }

    @Override
    public synchronized void handleSeatInput(
            boolean forward,
            boolean backward,
            boolean left,
            boolean right,
            boolean jump,
            long nowMs,
            MachineContext context
    ) {
        boolean acted = false;
        if (forward && !prevInputForward) {
            acted |= handleStartLever(nowMs, context);
        }
        if (left && !prevInputLeft) {
            acted |= handleStop(ReelPosition.LEFT, nowMs, context);
        }
        if (backward && !prevInputBackward) {
            acted |= handleStop(ReelPosition.CENTER, nowMs, context);
        }
        if (right && !prevInputRight) {
            acted |= handleStop(ReelPosition.RIGHT, nowMs, context);
        }
        if (jump && !prevInputJump) {
            acted |= handleSequentialStop(nowMs, context);
        }
        if (acted) {
            context.swingHand();
        }

        prevInputForward = forward;
        prevInputBackward = backward;
        prevInputLeft = left;
        prevInputRight = right;
        prevInputJump = jump;
    }

    @Override
    public synchronized List<OverlayLine> getOverlayLines(long tick) {
        if (!seated) {
            return List.of(new OverlayLine("hud", 0.0, -0.45, 0.04, 0.16f, 0x00000000, false, null));
        }
        Component hint = Component.text("W:レバー  A/S/D・Space:停止  Shift:離席", NamedTextColor.GRAY);
        return List.of(new OverlayLine("hud", 0.0, -0.45, 0.04, 0.16f, 0x880F172A, true, hint));
    }

    @Override
    public void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context) {
        if (isAttack) return;

        JugglerScreenRenderer.ButtonAction action = JugglerScreenRenderer.hitTest(px, py);
        if (action == null) return;

        switch (action) {
            case STOP_LEFT -> handleStop(ReelPosition.LEFT, nowMs, context);
            case STOP_CENTER -> handleStop(ReelPosition.CENTER, nowMs, context);
            case STOP_RIGHT -> handleStop(ReelPosition.RIGHT, nowMs, context);
            case START_LEVER -> handleStartLever(nowMs, context);
            case LEND_COINS -> context.requestLend();
            case CASHOUT -> context.requestCashout();
            case WITHDRAW_MEDAL -> context.requestWithdraw();
        }
    }

    private boolean handleStartLever(long nowMs, MachineContext context) {
        StartResult result = start(ThreadLocalRandom.current(), nowMs);
        if (result == StartResult.STARTED) {
            playStartSound(context);
            return true;
        }
        if (result == StartResult.WAITING) {
            return true;
        }
        if (result == StartResult.INSUFFICIENT_COINS) {
            context.playPlayerSound(Key.key("block.note_block.didgeridoo"), 1f, 1f);
        }
        return false;
    }

    private boolean handleSequentialStop(long nowMs, MachineContext context) {
        if (!getStatus().isPlaying()) return false;
        for (ReelPosition pos : ReelPosition.values()) {
            if (getReel(pos).isRunning()) {
                return handleStop(pos, nowMs, context);
            }
        }
        return false;
    }

    private void playStartSound(MachineContext context) {
        switch (getLastStartEffect()) {
            case SILENT -> {
                // Silent start cue
            }
            case DELAYED -> context.playSound(SlotSound.START, 4, null);
            case NORMAL -> context.playSound(SlotSound.START);
        }
    }

    private boolean handleStop(ReelPosition pos, long nowMs, MachineContext context) {
        if (!getStatus().isPlaying() || !getReel(pos).isRunning()) return false;
        advanceReels(nowMs);
        context.playSound(SlotSound.CLICK_CHORD);
        StopResult result = stopReel(pos);
        if (!result.allStopped()) {
            if (result.bonusTenpai()) {
                context.playSound(SlotSound.TENPAI);
            }
            return true;
        }

        if (result.bonusAnnouncedNow()) {
            context.playSound(SlotSound.BONUS_ANNOUNCE);
        }
        if (result.lost()) {
            context.playSound(SlotSound.LOSE);
            return true;
        }
        if (result.matchedFlag() == Flag.F_REPLAY) {
            context.playSound(SlotSound.REPLAY);
        } else if (result.matchedFlag() == Flag.F_GRAPE) {
            context.playSound(SlotSound.GRAPE);
        }
        if (result.bonusStarted()) {
            if (result.matchedFlag() == Flag.F_BB) {
                context.playSound(SlotSound.BIG_WIN, 0, () ->
                        context.startBgmLoop(SlotSound.BIG_BGM, 6, this::isBonusNow, SlotSound.BIG_END));
            } else {
                context.startBgmLoop(SlotSound.BIG_BGM, 6, this::isBonusNow, SlotSound.BIG_END);
            }
        }
        return true;
    }

    private void syncTransientStateToRam() {
        ram.savedStatus = status;
        ram.savedSpinOutcome = (status == SlotStatus.PLAYING) ? spinOutcome : null;
        ram.savedReelIndices = new int[]{
                reels[0].getCount(),
                reels[1].getCount(),
                reels[2].getCount()
        };
        ram.savedReelRunning = new boolean[]{
                reels[0].isRunning(),
                reels[1].isRunning(),
                reels[2].isRunning()
        };
    }

    @Override
    public synchronized String serializeState() {
        syncTransientStateToRam();
        return ram.toStateJson();
    }

    @Override
    public synchronized MachineSnapshot snapshot() {
        syncTransientStateToRam();
        return new MachineSnapshot(
                settingId,
                ram.coin,
                ram.tray,
                ram.payOut,
                ram.gameCount,
                ram.toStateJson(),
                stats.copy()
        );
    }

    public synchronized boolean advanceReels(long nowMs) {
        if (areAllReelsStopped()) {
            lastReelUpdateMs = nowMs;
            return false;
        }
        if (lastReelUpdateMs <= 0L) {
            lastReelUpdateMs = nowMs;
            return false;
        }
        long deltaMs = nowMs - lastReelUpdateMs;
        if (deltaMs <= 0L) {
            return false;
        }
        lastReelUpdateMs = nowMs;
        long clampedDeltaMs = Math.min(deltaMs, MAX_REEL_DELTA_MS);
        boolean moved = false;
        for (Reel reel : reels) {
            if (reel.isRunning()) {
                double deltaSymbols = clampedDeltaMs * (REEL_RPM * reel.getLength()) / 60_000.0;
                reel.advance(deltaSymbols);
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
        if (ram.coin < MAX_CREDIT) {
            ram.coin++;
        } else {
            ram.tray++;
        }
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
        return start(rng, System.currentTimeMillis());
    }

    public synchronized StartResult start(RandomGenerator rng, long nowMs) {
        if (status == SlotStatus.PLAYING || status == SlotStatus.WAITING || status == SlotStatus.MAINTENANCE || ram.payOut > 0) {
            return StartResult.BUSY;
        }
        int requiredCoin = isBonusNow() ? 1 : 3;
        if (!ram.replay && (ram.coin + ram.tray) < requiredCoin) {
            return StartResult.INSUFFICIENT_COINS;
        }
        if (lastSpinStartMs > 0 && (nowMs - lastSpinStartMs) < WAIT_MILLIS) {
            status = SlotStatus.WAITING;
            return StartResult.WAITING;
        }
        return beginSpin(rng, nowMs, requiredCoin);
    }

    public synchronized StartResult processWaitTick(RandomGenerator rng, long nowMs) {
        if (status != SlotStatus.WAITING) {
            return StartResult.BUSY;
        }
        if (lastSpinStartMs > 0 && (nowMs - lastSpinStartMs) < WAIT_MILLIS) {
            return StartResult.WAITING;
        }
        int requiredCoin = isBonusNow() ? 1 : 3;
        if (!ram.replay && (ram.coin + ram.tray) < requiredCoin) {
            status = SlotStatus.IDLE;
            return StartResult.INSUFFICIENT_COINS;
        }
        return beginSpin(rng, nowMs, requiredCoin);
    }

    private StartResult beginSpin(RandomGenerator rng, long nowMs, int requiredCoin) {
        if (!ram.replay) {
            if (ram.coin < requiredCoin && ram.tray > 0) {
                long transfer = Math.min(ram.tray, MAX_CREDIT - ram.coin);
                ram.tray -= transfer;
                ram.coin += transfer;
            }
            ram.coin -= requiredCoin;
        }
        this.highlightLine = null;
        this.highlightFlag = null;
        ram.gameCount++;
        stats.totalGameCount++;
        ram.replay = false;
        this.lastSpinStartMs = nowMs;

        boolean bonusHeld = ram.estOutcome != null && ram.estOutcome.flag().isBonus();
        StartEffect effect = StartEffect.NORMAL;
        if (!bonusHeld) {
            Setting activeSetting = isBonusNow() ? Setting.BONUS : settingSet.get(settingId);
            ram.estOutcome = Flag.generate(rng, activeSetting);
            if (ram.estOutcome != null && ram.estOutcome.flag().isBonus()) {
                int effectRoll = rng.nextInt(10);
                if (effectRoll == 0) {
                    effect = StartEffect.SILENT;
                } else if (effectRoll <= 2) {
                    effect = StartEffect.DELAYED;
                }
                if (!ram.bonusAnnounced && ram.estOutcome.earlyAnnounce()) {
                    ram.bonusAnnounced = true;
                    ram.estOutcome = ram.estOutcome.withoutCherry();
                }
            }
            this.spinOutcome = ram.estOutcome;
        } else {
            // A bonus flag is already held (GOGO CHANCE); still draw small roles on this spin
            SpinOutcome drawn = Flag.generate(rng, settingSet.get(settingId));
            this.spinOutcome = (drawn != null && !drawn.flag().isBonus()) ? drawn : ram.estOutcome;
        }
        this.lastStartEffect = effect;

        status = SlotStatus.PLAYING;
        this.lastReelUpdateMs = nowMs;
        for (Reel reel : reels) {
            reel.start();
        }
        return StartResult.STARTED;
    }

    public synchronized StartEffect getLastStartEffect() {
        return lastStartEffect;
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
            boolean tenpai = stoppedReelCount() == 2 && isBonusTenpai();
            return new StopResult(true, false, null, false, false, false, tenpai);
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
            return new StopResult(true, true, null, bonusAnnouncedNow, false, true, false);
        }

        if (matchedFlag == Flag.F_REPLAY) {
            ram.replay = true;
        }
        if (matchedFlag.isBonus() || ram.estOutcome == null || !ram.estOutcome.flag().isBonus()) {
            ram.estOutcome = null;
        }
        int payoutCoins = (isBonusNow() && matchedFlag == Flag.F_GRAPE) ? 14 : matchedFlag.getCoin();
        ram.payOut += payoutCoins;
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
        return new StopResult(true, true, matchedFlag, bonusAnnouncedNow, bonusStarted, false, false);
    }

    private boolean isBonusTenpai() {
        if (!ram.bonusAnnounced && (ram.estOutcome == null || !ram.estOutcome.flag().isBonus())) {
            return false;
        }
        for (PayLine line : PayLine.values()) {
            int sevenCount = 0;
            int stoppedMatching = 0;
            for (ReelPosition p : ReelPosition.values()) {
                Reel r = getReel(p);
                if (r.isStopped()) {
                    stoppedMatching++;
                    if (r.getPattern(line.get(p)) == WheelPattern.SEVEN) {
                        sevenCount++;
                    }
                }
            }
            if (stoppedMatching == 2 && sevenCount == 2) {
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized void cancelPlay() {
        ram.bonusFlag = null;
        endPlay();
    }

    @Override
    public synchronized @Nullable CashoutResult tryCashOut() {
        if ((status != SlotStatus.IDLE && status != SlotStatus.WAITING) || ram.payOut > 0) {
            return null;
        }
        long games = ram.gameCount;
        long credit = ram.coin;
        long tray = ram.tray;
        long total = credit + tray;
        if (total > 0) {
            stats.totalPayOut += total;
            ram.coin = 0;
            ram.tray = 0;
        }
        endPlay();
        return new CashoutResult(total, credit, tray, games);
    }

    public synchronized long cashOutCoins() {
        CashoutResult result = tryCashOut();
        return result != null ? result.coins() : -1L;
    }

    public synchronized void restoreCashedOutCoins(long amount) {
        restoreCashedOutCoins(amount, 0L);
    }

    @Override
    public synchronized void restoreCashedOutCoins(long creditAmount, long trayAmount) {
        long total = Math.max(0L, creditAmount) + Math.max(0L, trayAmount);
        if (creditAmount > 0) {
            ram.coin += creditAmount;
        }
        if (trayAmount > 0) {
            ram.tray += trayAmount;
        }
        if (total > 0) {
            stats.totalPayOut = Math.max(0L, stats.totalPayOut - total);
        }
    }

    private void endPlay() {
        for (Reel reel : reels) {
            reel.stop(0);
        }
        this.spinOutcome = null;
        this.status = SlotStatus.IDLE;
    }

    @Override
    public synchronized void addPayout(long amount) {
        if (amount > 0) {
            ram.payOut += amount;
        }
    }

    @Override
    public synchronized void addPayInStat(long amount) {
        if (amount > 0) {
            stats.totalPayIn += amount;
        }
    }

    @Override
    public synchronized void nextSetting() {
        this.settingId++;
        if (this.settingId > settingSet.size()) {
            this.settingId = 1;
        }
    }

    @Override
    public synchronized int setSettingId(int settingId) {
        this.settingId = Math.max(1, Math.min(settingSet.size(), settingId));
        return this.settingId;
    }

    @Override
    public int getMaxSetting() {
        return settingSet.size();
    }

    @Override
    public synchronized @Nullable String getDebugFlagName() {
        return ram.estOutcome != null ? ram.estOutcome.flag().name() : null;
    }

    @Override
    public synchronized void nextDebugFlag() {
        Flag[] flags = Flag.values();
        int nextIdx = ram.estOutcome == null ? 0 : (ram.estOutcome.flag().ordinal() + 1) % flags.length;
        ram.estOutcome = new SpinOutcome(flags[nextIdx], false, false);
    }

    @Override
    public synchronized void resetRam() {
        ram.coin = 0;
        ram.tray = 0;
        ram.payOut = 0;
        ram.estOutcome = null;
        ram.gameCount = 0;
        ram.bonusCoinCount = 0;
        ram.bonusFlag = null;
        ram.bonusAnnounced = false;
        ram.replay = false;
        this.lastSpinStartMs = 0L;
        this.highlightFlag = null;
        this.highlightLine = null;
        endPlay();
    }

    @Override
    public synchronized void setDebug(boolean debug) {
        this.debug = debug;
    }

    @Override
    public synchronized boolean isDebug() {
        return debug;
    }

    @Override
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

    @Override
    public synchronized int getSettingId() {
        return settingId;
    }

    @Override
    public synchronized long getCredit() {
        return ram.coin;
    }

    @Override
    public synchronized long getTray() {
        return ram.tray;
    }

    @Override
    public synchronized long getPayOut() {
        return ram.payOut;
    }

    @Override
    public synchronized long getGameCount() {
        return ram.gameCount;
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

    public synchronized JugglerRamData getRamSnapshot() {
        return ram.copy();
    }

    @Override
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
                    if (pos == ReelPosition.LEFT && Arrays.stream(window).skip(i).limit(3).anyMatch(p -> p == WheelPattern.CHERRY)) {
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
                            Flag f = findFlagShifted(pos, i);
                            if (f == flag) return i;
                        }
                    }
                }
            }
        }

        // Miss fallback (limit to max 4-frame slip: i in 0..4)
        int maxSlip = Math.min(4, window.length - 3);
        if (stoppedReelCount() == 2) {
            for (int i = 0; i <= maxSlip; i++) {
                if (findFlagShifted(pos, i) == null) return i;
            }
        } else {
            for (int i = 0; i <= maxSlip; i++) {
                if (pos != ReelPosition.LEFT) {
                    if (Arrays.stream(window).skip(i).limit(3).noneMatch(p -> p == WheelPattern.SEVEN)) {
                        return i;
                    }
                } else if (Arrays.stream(window).skip(i).limit(3).noneMatch(p -> p == WheelPattern.CHERRY)) {
                    return i;
                }
            }
        }
        return 0;
    }

    public enum StartResult {
        STARTED,
        WAITING,
        BUSY,
        INSUFFICIENT_COINS
    }

    public enum StartEffect {
        NORMAL,
        DELAYED,
        SILENT
    }

    public record StopResult(
            boolean accepted,
            boolean allStopped,
            @Nullable Flag matchedFlag,
            boolean bonusAnnouncedNow,
            boolean bonusStarted,
            boolean lost,
            boolean bonusTenpai
    ) {
        public static final StopResult IGNORED = new StopResult(false, false, null, false, false, false, false);
    }
}
