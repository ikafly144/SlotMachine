package net.sabafly.slotmachine.slot.god;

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
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

public class GodEngine implements SlotMachineEngine {

    private static final long MAX_REEL_DELTA_MS = 200L;

    public enum EffectType {
        NONE,
        DELAYED,
        THUNDER,
        GOD_THUNDER,
        DOOR_NORMAL,
        DOOR_RED,
        DOOR_GOLD
    }

    public enum PlannedOutcome {
        NONE,
        NORMAL_CEILING_GG,
        NORMAL_GG,
        NORMAL_G_STOP,
        G_ZONE_CONTINUE,
        G_STOP_SGG,
        G_STOP_GOD_5SET,
        G_STOP_V_3SET,
        G_STOP_ODD_1SET
    }

    public enum StartResult {
        STARTED,
        FREEZING,
        WAITING,
        BUSY,
        INSUFFICIENT_COINS
    }

    public record StopResult(
            boolean accepted,
            boolean allStopped,
            boolean penaltyTriggered,
            boolean naviMatched,
            int payoutCoins,
            boolean ggTriggered,
            boolean sggTriggered,
            boolean gStopTriggered,
            boolean godAligned
    ) {
        public static final StopResult IGNORED = new StopResult(false, false, false, false, 0, false, false, false, false);
    }

    private final Key typeId;
    private final GodReel[] reels;
    private final GodState state;
    private final SlotStats stats;

    private int settingId;
    private SlotStatus status = SlotStatus.IDLE;
    private boolean debug = false;
    private @Nullable GodFlag debugForcedFlag = null;

    private GodFlag currentFlag = GodFlag.MISS;
    private @Nullable int[] naviOrder = null;
    private boolean showNavi = false;
    private final int[] stopSequence = {-1, -1, -1};
    private int stopCount = 0;
    private boolean spinTriggeredPenalty = false;

    private EffectType activeEffect = EffectType.NONE;
    private boolean doorOpen = false;
    private PlannedOutcome plannedOutcome = PlannedOutcome.NONE;
    private int plannedWinDigit = 0;
    private int freezeTicks = 0;
    private int bannerTicks = 0;
    private String bannerText = "";
    private int bannerColorRgb = 0xFFD840;
    private int thunderFlashTicks = 0;

    private long lastSpinStartMs = 0L;
    private long lastReelUpdateMs = 0L;

    private boolean seated = false;
    private boolean prevInputForward = false;
    private boolean prevInputBackward = false;
    private boolean prevInputLeft = false;
    private boolean prevInputRight = false;
    private boolean prevInputJump = false;

    public GodEngine(int settingId) {
        this(GodMachineType.ID, settingId, new GodState(), new SlotStats());
    }

    public GodEngine(Key typeId, int settingId, GodState state, SlotStats stats) {
        this.typeId = typeId;
        this.settingId = Math.max(1, Math.min(GodSpec.maxSetting(), settingId));
        this.state = state;
        this.stats = stats;
        if (state.savedReelIndices != null && state.savedReelIndices.length == 3) {
            this.reels = new GodReel[]{
                    new GodReel(0, state.savedReelIndices[0]),
                    new GodReel(1, state.savedReelIndices[1]),
                    new GodReel(2, state.savedReelIndices[2])
            };
        } else {
            this.reels = new GodReel[]{
                    new GodReel(0),
                    new GodReel(1),
                    new GodReel(2)
            };
        }
        this.status = state.savedStatus != null ? state.savedStatus : SlotStatus.IDLE;
        this.currentFlag = state.savedCurrentFlag != null ? state.savedCurrentFlag : GodFlag.MISS;
        this.naviOrder = state.savedNaviOrder != null && state.savedNaviOrder.length == 3
                ? Arrays.copyOf(state.savedNaviOrder, 3) : null;
        this.showNavi = state.savedShowNavi;
        if (state.savedStopSequence != null && state.savedStopSequence.length == 3) {
            System.arraycopy(state.savedStopSequence, 0, this.stopSequence, 0, 3);
        }
        this.stopCount = Math.max(0, Math.min(3, state.savedStopCount));
        this.spinTriggeredPenalty = state.savedSpinTriggeredPenalty;
        this.freezeTicks = Math.max(0, state.savedFreezeTicks);
        this.activeEffect = state.savedActiveEffect != null ? state.savedActiveEffect : EffectType.NONE;
        this.doorOpen = state.savedDoorOpen;
        this.plannedOutcome = state.savedPlannedOutcome != null ? state.savedPlannedOutcome : PlannedOutcome.NONE;
        this.plannedWinDigit = state.savedPlannedWinDigit;
        if (this.status == SlotStatus.PLAYING && this.freezeTicks == 0) {
            boolean anyRunning = false;
            if (state.savedReelRunning != null && state.savedReelRunning.length == 3) {
                for (int i = 0; i < 3; i++) {
                    if (state.savedReelRunning[i]) {
                        this.reels[i].start();
                        anyRunning = true;
                    }
                }
            }
            if (!anyRunning) {
                this.status = SlotStatus.IDLE;
            }
        }
    }

    @Override
    public Key typeId() {
        return typeId;
    }

    @Override
    public void onLoad(MachineContext context) {
        if (isAtBgmActive()) {
            startAppropriateBgm(context);
        }
    }

    private boolean isAtBgmActive() {
        return state.phase == GodState.Phase.GG || state.phase == GodState.Phase.SGG;
    }

    private void startAppropriateBgm(MachineContext context) {
        if (state.stage == GodStage.GG_AMAZING) {
            context.startBgmLoop(SlotSound.GOD_AMAZING_BGM, 6, () -> state.phase == GodState.Phase.GG && state.stage == GodStage.GG_AMAZING, null);
        } else {
            context.startBgmLoop(SlotSound.GOD_GG_BGM, 6, () -> isAtBgmActive() && state.stage != GodStage.GG_AMAZING, null);
        }
    }

    @Override
    public synchronized boolean needsHighFrameRate() {
        return (status.isPlaying() && !areAllReelsStopped()) || freezeTicks > 0 || thunderFlashTicks > 0;
    }

    @Override
    public synchronized void subTick(long nowMs) {
        advanceReels(nowMs);
    }

    @Override
    public void tick(long tick, long nowMs, MachineContext context) {
        synchronized (this) {
            if (bannerTicks > 0) {
                bannerTicks--;
            }
            if (thunderFlashTicks > 0) {
                thunderFlashTicks--;
            }
            if (freezeTicks > 0) {
                freezeTicks--;
                if (freezeTicks == 0) {
                    finishFreezeAndStartReels(nowMs, context);
                }
                return;
            }
        }
        if (getStatus() == SlotStatus.WAITING) {
            StartResult waitResult = processWaitTick(ThreadLocalRandom.current(), nowMs, context);
            if (waitResult == StartResult.STARTED) {
                playSpinStartAudio(context);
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
        GodScreenRenderer.ButtonAction action = GodScreenRenderer.hitTest(px, py);
        return action == GodScreenRenderer.ButtonAction.LEND_COINS
                || action == GodScreenRenderer.ButtonAction.CASHOUT
                || action == GodScreenRenderer.ButtonAction.WITHDRAW_MEDAL;
    }

    @Override
    public synchronized void onSeatChanged(boolean seated) {
        this.seated = seated;
        if (!seated) {
            prevInputForward = false;
            prevInputBackward = false;
            prevInputLeft = false;
            prevInputRight = false;
            prevInputJump = false;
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
            acted |= handleStop(0, nowMs, context);
        }
        if (backward && !prevInputBackward) {
            acted |= handleStop(1, nowMs, context);
        }
        if (right && !prevInputRight) {
            acted |= handleStop(2, nowMs, context);
        }
        if (jump && !prevInputJump) {
            acted |= handleAutoStop(nowMs, context);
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
        Component hint = Component.text("W:レバー  Space:順押し/ナビ自動  A/S/D:停止  Shift:離席", NamedTextColor.GOLD);
        return List.of(new OverlayLine("hud", 0.0, -0.45, 0.04, 0.16f, 0x88141020, true, hint));
    }

    @Override
    public void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context) {
        if (isAttack) return;

        GodScreenRenderer.ButtonAction action = GodScreenRenderer.hitTest(px, py);
        if (action == null) return;

        boolean acted = switch (action) {
            case STOP_LEFT -> handleStop(0, nowMs, context);
            case STOP_CENTER -> handleStop(1, nowMs, context);
            case STOP_RIGHT -> handleStop(2, nowMs, context);
            case START_LEVER -> handleStartLever(nowMs, context);
            case LEND_COINS -> {
                context.requestLend();
                yield true;
            }
            case CASHOUT -> {
                context.requestCashout();
                yield true;
            }
            case WITHDRAW_MEDAL -> {
                context.requestWithdraw();
                yield true;
            }
        };
        if (acted) {
            context.swingHand();
        }
    }

    private boolean handleStartLever(long nowMs, MachineContext context) {
        StartResult res = start(ThreadLocalRandom.current(), nowMs, context);
        if (res == StartResult.STARTED) {
            playSpinStartAudio(context);
            return true;
        }
        if (res == StartResult.FREEZING || res == StartResult.WAITING) {
            return true;
        }
        if (res == StartResult.INSUFFICIENT_COINS) {
            context.playPlayerSound(Key.key("block.note_block.didgeridoo"), 1f, 1f);
        }
        return false;
    }

    private boolean handleAutoStop(long nowMs, MachineContext context) {
        if (!getStatus().isPlaying() || freezeTicks > 0) {
            return false;
        }
        if (showNavi && naviOrder != null) {
            for (int idx : naviOrder) {
                if (reels[idx].isRunning()) {
                    return handleStop(idx, nowMs, context);
                }
            }
        }
        for (int idx = 0; idx < 3; idx++) {
            if (reels[idx].isRunning()) {
                return handleStop(idx, nowMs, context);
            }
        }
        return false;
    }

    private boolean handleStop(int reelIdx, long nowMs, MachineContext context) {
        if (!getStatus().isPlaying() || freezeTicks > 0 || !reels[reelIdx].isRunning()) {
            return false;
        }
        advanceReels(nowMs);
        context.playSound(SlotSound.CLICK_CHORD);
        StopResult res = stopReel(reelIdx, ThreadLocalRandom.current(), context);
        return res.accepted();
    }

    private void playSpinStartAudio(MachineContext context) {
        switch (activeEffect) {
            case DELAYED -> context.playSound(SlotSound.START, 5, null);
            case THUNDER, GOD_THUNDER -> context.playSound(SlotSound.GOD_THUNDER);
            case DOOR_NORMAL, DOOR_RED, DOOR_GOLD -> context.playSound(SlotSound.GOD_DOOR);
            case NONE -> {
                if (showNavi) {
                    context.playSound(SlotSound.GOD_NAVI);
                } else {
                    context.playSound(SlotSound.START);
                }
            }
        }
    }

    public synchronized StartResult start(RandomGenerator rng, long nowMs) {
        return start(rng, nowMs, MachineContext.NOOP);
    }

    public synchronized StartResult start(RandomGenerator rng, long nowMs, MachineContext context) {
        if (status == SlotStatus.PLAYING || status == SlotStatus.WAITING || status == SlotStatus.MAINTENANCE
                || state.payOut > 0 || freezeTicks > 0) {
            return StartResult.BUSY;
        }
        if (!state.replay && (state.coin + state.tray) < GodSpec.BET_COINS) {
            return StartResult.INSUFFICIENT_COINS;
        }
        if (lastSpinStartMs > 0 && (nowMs - lastSpinStartMs) < GodSpec.WAIT_MILLIS) {
            status = SlotStatus.WAITING;
            return StartResult.WAITING;
        }
        return beginSpin(rng, nowMs, context);
    }

    public synchronized StartResult processWaitTick(RandomGenerator rng, long nowMs, MachineContext context) {
        if (status != SlotStatus.WAITING) {
            return StartResult.BUSY;
        }
        if (state.payOut > 0) {
            return StartResult.WAITING;
        }
        if (lastSpinStartMs > 0 && (nowMs - lastSpinStartMs) < GodSpec.WAIT_MILLIS) {
            return StartResult.WAITING;
        }
        if (!state.replay && (state.coin + state.tray) < GodSpec.BET_COINS) {
            status = SlotStatus.IDLE;
            return StartResult.INSUFFICIENT_COINS;
        }
        return beginSpin(rng, nowMs, context);
    }

    private StartResult beginSpin(RandomGenerator rng, long nowMs, MachineContext context) {
        if (!state.replay) {
            if (state.coin < GodSpec.BET_COINS && state.tray > 0) {
                long transfer = Math.min(state.tray, GodSpec.MAX_CREDIT - state.coin);
                state.tray -= transfer;
                state.coin += transfer;
            }
            state.coin -= GodSpec.BET_COINS;
        }
        state.replay = false;
        state.gameCount++;
        stats.totalGameCount++;
        this.lastSpinStartMs = nowMs;

        this.stopCount = 0;
        this.spinTriggeredPenalty = false;
        Arrays.fill(this.stopSequence, -1);
        this.doorOpen = false;

        if (debugForcedFlag != null) {
            this.currentFlag = debugForcedFlag;
            this.debugForcedFlag = null;
        } else {
            this.currentFlag = GodSpec.drawFlag(rng, settingId);
            if (state.phase == GodState.Phase.SGG
                    && this.currentFlag != GodFlag.GOD
                    && this.currentFlag != GodFlag.RED7) {
                int red7Denom = state.sggMedusa ? 7 : 14;
                if (Math.floorMod(rng.nextInt(red7Denom), red7Denom) == 0) {
                    this.currentFlag = GodFlag.RED7;
                }
            }
        }

        // Push-order navigation setup
        if (currentFlag == GodFlag.YELLOW7_NAVI) {
            this.naviOrder = GodSpec.PUSH_ORDERS[Math.floorMod(rng.nextInt(GodSpec.PUSH_ORDERS.length), GodSpec.PUSH_ORDERS.length)];
            this.showNavi = (state.phase == GodState.Phase.GG
                    || state.phase == GodState.Phase.SGG
                    || state.phase == GodState.Phase.G_ZONE);
        } else {
            this.naviOrder = null;
            this.showNavi = false;
        }

        planSpinOutcomeAndLcd(rng);

        // GOD blackout freeze (1/3 chance on GOD flag)
        if (currentFlag == GodFlag.GOD && Math.floorMod(rng.nextInt(3), 3) == 0) {
            this.activeEffect = EffectType.GOD_THUNDER;
            this.freezeTicks = GodSpec.FREEZE_DURATION_TICKS;
            this.status = SlotStatus.PLAYING;
            context.playSound(SlotSound.GOD_FREEZE_BLACKOUT);
            return StartResult.FREEZING;
        }

        selectStagingEffect(rng);
        startReelsNow(nowMs);
        return StartResult.STARTED;
    }

    private void selectStagingEffect(RandomGenerator rng) {
        int roll = Math.floorMod(rng.nextInt(100), 100);
        if (currentFlag == GodFlag.GOD) {
            if (roll < 35) activeEffect = EffectType.DOOR_GOLD;
            else if (roll < 70) activeEffect = EffectType.GOD_THUNDER;
            else activeEffect = EffectType.DELAYED;
            thunderFlashTicks = (activeEffect == EffectType.GOD_THUNDER) ? 20 : 0;
        } else if (currentFlag == GodFlag.RED7) {
            if (roll < 45) activeEffect = EffectType.DOOR_RED;
            else if (roll < 75) activeEffect = EffectType.DOOR_NORMAL;
            else activeEffect = EffectType.DELAYED;
        } else if (currentFlag == GodFlag.YELLOW7_MID || currentFlag == GodFlag.YELLOW7_DIAG || currentFlag == GodFlag.BLUE7_MID) {
            if (roll < 25) {
                activeEffect = EffectType.THUNDER;
                thunderFlashTicks = 12;
            } else if (roll < 40) {
                activeEffect = EffectType.DOOR_NORMAL;
            } else if (roll < 52) {
                activeEffect = EffectType.DELAYED;
            } else {
                activeEffect = EffectType.NONE;
            }
        } else if (currentFlag == GodFlag.MISS && roll < 4) {
            activeEffect = roll < 2 ? EffectType.THUNDER : EffectType.DOOR_NORMAL;
            thunderFlashTicks = (activeEffect == EffectType.THUNDER) ? 10 : 0;
        } else {
            activeEffect = EffectType.NONE;
        }
    }

    private void finishFreezeAndStartReels(long nowMs, MachineContext context) {
        this.thunderFlashTicks = 25;
        context.playSound(SlotSound.GOD_FANFARE);
        context.spawnParticle("electric_spark", 0.0, 0.2, 0.14, 18, 0.25, 0.08);
        context.spawnParticle("totem_of_undying", 0.0, 0.15, 0.14, 16, 0.25, 0.08);
        setBanner("GOD降臨!!", 0xFFD840, 80);
        startReelsNow(nowMs);
    }

    private void startReelsNow(long nowMs) {
        this.status = SlotStatus.PLAYING;
        this.lastReelUpdateMs = nowMs;
        for (GodReel reel : reels) {
            reel.start();
        }
    }

    public synchronized StopResult stopReel(int reelIdx, RandomGenerator rng) {
        return stopReel(reelIdx, rng, MachineContext.NOOP);
    }

    public synchronized StopResult stopReel(int reelIdx, RandomGenerator rng, MachineContext context) {
        if (!status.isPlaying() || freezeTicks > 0 || reelIdx < 0 || reelIdx > 2 || !reels[reelIdx].isRunning()) {
            return StopResult.IGNORED;
        }

        boolean penaltyTriggered = false;
        if (stopCount == 0 && state.phase == GodState.Phase.NORMAL && reelIdx != 0
                && currentFlag != GodFlag.GOD && currentFlag != GodFlag.RED7) {
            state.penaltyRemaining = GodSpec.PENALTY_GAMES;
            penaltyTriggered = true;
            spinTriggeredPenalty = true;
            setBanner("左から押して下さい!", 0xFF4040, 45);
            context.playSound(SlotSound.GOD_PENALTY);
            this.plannedOutcome = PlannedOutcome.NONE;
            this.plannedWinDigit = 0;
            if (state.lcdDigits[0] == state.lcdDigits[1] && state.lcdDigits[1] == state.lcdDigits[2]) {
                int breakIdx = (reelIdx == 0) ? 2 : 0;
                state.lcdDigits[breakIdx] = (state.lcdDigits[breakIdx] % 7) + 1;
            }
        }

        stopSequence[stopCount++] = reelIdx;
        alignReelForCurrentFlag(reelIdx);

        if (!areAllReelsStopped()) {
            return new StopResult(true, false, penaltyTriggered, false, 0, false, false, false, false);
        }

        this.status = SlotStatus.IDLE;
        return resolveCompletedSpin(rng, penaltyTriggered, context);
    }

    private void alignReelForCurrentFlag(int reelIdx) {
        GodReel reel = reels[reelIdx];
        switch (currentFlag) {
            case GOD -> reel.stopAtTargetRow(GodSymbol.GOD, 1);
            case RED7 -> reel.stopAtTargetRow(GodSymbol.RED7, 1);
            case YELLOW7_MID -> reel.stopAtTargetRow(GodSymbol.YELLOW7, 1);
            case YELLOW7_DIAG -> reel.stopAtTargetRow(GodSymbol.YELLOW7, reelIdx); // 0 -> 1 -> 2 diagonal up
            case YELLOW7_NAVI -> {
                boolean onTrack = naviOrder != null && stopSequence[stopCount - 1] == naviOrder[stopCount - 1];
                if (onTrack) {
                    reel.stopAtTargetRow(GodSymbol.YELLOW7, 1);
                } else {
                    reel.stopAtTargetRow(GodSymbol.BLANK, 1);
                }
            }
            case BLUE7_MID, BLUE7_COMMON -> reel.stopAtTargetRow(GodSymbol.BLUE7, 1);
            case ICE -> reel.stopAtTargetRow(GodSymbol.ICE, 1);
            case FEATHER -> reel.stopAtTargetRow(GodSymbol.FEATHER, 1);
            case MISS -> reel.stopAtTargetRow(GodSymbol.BLANK, 1);
        }
    }

    private StopResult resolveCompletedSpin(RandomGenerator rng, boolean penaltyTriggered, MachineContext context) {
        boolean naviMatched = false;
        int payout = 0;
        char historyCode = currentFlag.historyCode();

        if (currentFlag == GodFlag.YELLOW7_NAVI) {
            naviMatched = naviOrder != null && Arrays.equals(stopSequence, naviOrder);
            if (naviMatched) {
                payout = currentFlag.payoutCoins();
                historyCode = 'Y';
            } else {
                payout = 0;
                historyCode = 'N';
            }
        } else {
            payout = currentFlag.payoutCoins();
        }

        if (currentFlag.isReplay()) {
            state.replay = true;
            context.playSound(SlotSound.REPLAY);
        }

        if (payout > 0) {
            state.payOut += payout;
            if (state.phase == GodState.Phase.GG || state.phase == GodState.Phase.SGG) {
                state.ggTotalCoins += payout;
            }
        }

        state.pushHistory(historyCode);

        boolean ggTriggered = false;
        boolean sggTriggered = false;
        boolean gStopTriggered = false;
        boolean godAligned = (currentFlag == GodFlag.GOD);

        PlannedOutcome outcome = this.plannedOutcome;
        this.plannedOutcome = PlannedOutcome.NONE;
        this.plannedWinDigit = 0;

        // 1. GOD alignment (highest priority in any phase)
        if (godAligned) {
            doorOpen = true;
            state.ggLoopRate = Math.max(state.ggLoopRate, GodSpec.drawLoopRateForGod(rng));
            if (state.phase == GodState.Phase.GG) {
                state.ggStockCount += 5;
                state.ggRemainingGames = GodSpec.GG_GAMES;
                state.ggSetCount++;
                state.stage = pickGgStage(rng);
                startAppropriateBgm(context);
            } else if (state.phase == GodState.Phase.SGG) {
                state.ggStockCount += 5;
            } else {
                enterGg(rng, 5, state.ggLoopRate, context);
            }
            ggTriggered = true;
            setBanner("GOD揃い +5SET!!", 0xFFD840, 80);
            context.playSound(SlotSound.GOD_FANFARE);
            context.spawnParticle("electric_spark", 0.0, 0.2, 0.14, 16, 0.22, 0.06);
            context.spawnParticle("totem_of_undying", 0.0, 0.15, 0.14, 12, 0.2, 0.06);
            return new StopResult(true, true, penaltyTriggered, naviMatched, payout, true, false, false, true);
        }

        // 2. RED7 alignment -> SGG (or reset SGG +1 stock)
        if (currentFlag == GodFlag.RED7) {
            doorOpen = true;
            enterOrExtendSgg(context);
            sggTriggered = true;
            return new StopResult(true, true, penaltyTriggered, naviMatched, payout, false, true, false, false);
        }

        // 3. Phase-specific resolution (LCD digits are already pre-determined at beginSpin)
        switch (state.phase) {
            case NORMAL -> {
                if (state.penaltyRemaining > 0) {
                    if (!spinTriggeredPenalty) {
                        state.penaltyRemaining--;
                    }
                } else {
                    state.gamesSinceLastGg++;
                    if (outcome == PlannedOutcome.NORMAL_CEILING_GG || state.gamesSinceLastGg >= GodSpec.CEILING_GAMES) {
                        int loopRate = GodSpec.drawLoopRateForCeiling(rng);
                        enterGg(rng, 1, loopRate, context);
                        ggTriggered = true;
                        setBanner("天井到達!! GOD GAME", 0xFFD840, 70);
                    } else {
                        boolean wonGg = (outcome == PlannedOutcome.NORMAL_GG);
                        boolean wonGStop = (outcome == PlannedOutcome.NORMAL_G_STOP);

                        // Handle rare lucky YELLOW7_NAVI match in NORMAL completing a Y streak
                        if (!wonGg && !wonGStop && currentFlag == GodFlag.YELLOW7_NAVI && naviMatched) {
                            int yStreak = state.countTrailingHistory('Y');
                            if (yStreak >= 4 || (yStreak == 3 && Math.floorMod(rng.nextInt(4), 4) == 0)) {
                                wonGg = true;
                            }
                        }

                        if (wonGg) {
                            doorOpen = true;
                            enterGg(rng, 1, GodSpec.drawLoopRateForNormalGg(rng), context);
                            ggTriggered = true;
                        } else if (wonGStop) {
                            enterGStop();
                            gStopTriggered = true;
                            context.playSound(SlotSound.GOD_GG_START);
                        } else {
                            state.mode = GodSpec.transitionMode(rng, state.mode, currentFlag);
                            if (state.gameCount % 12 == 0 || currentFlag == GodFlag.YELLOW7_MID) {
                                state.stage = GodSpec.stageForNormalMode(rng, state.mode);
                            }
                        }
                    }
                }
            }
            case GG -> {
                state.ggRemainingGames = Math.max(0, state.ggRemainingGames - 1);
                boolean stockAdded = false;
                if (state.countTrailingHistory('Y') >= 5) {
                    state.ggStockCount++;
                    stockAdded = true;
                } else if (currentFlag == GodFlag.YELLOW7_MID && Math.floorMod(rng.nextInt(4), 4) == 0) {
                    state.ggStockCount++;
                    stockAdded = true;
                } else if ((currentFlag == GodFlag.YELLOW7_DIAG || currentFlag == GodFlag.BLUE7_MID)
                        && Math.floorMod(rng.nextInt(12), 12) == 0) {
                    state.ggStockCount++;
                    stockAdded = true;
                }
                if (stockAdded) {
                    setBanner("GG STOCK +1!", 0xFFD840, 45);
                    context.playSound(SlotSound.GOD_STOCK_UP);
                    context.spawnParticle("end_rod", 0.0, 0.15, 0.14, 10, 0.2, 0.04);
                }
                if (state.ggRemainingGames <= 0) {
                    state.phase = GodState.Phase.G_ZONE;
                    state.gZoneRemaining = GodSpec.G_ZONE_GAMES;
                    state.stage = GodStage.G_ZONE_STAGE;
                    setBanner("G-ZONE 5G", 0x60D8FF, 40);
                }
            }
            case G_ZONE -> {
                state.gZoneRemaining = Math.max(0, state.gZoneRemaining - 1);
                if (outcome == PlannedOutcome.G_ZONE_CONTINUE) {
                    state.ggStockCount = Math.max(0, state.ggStockCount - 1);
                    startNextGgSet(rng, context);
                    ggTriggered = true;
                } else if (state.gZoneRemaining <= 0) {
                    // GG chain ended
                    state.phase = GodState.Phase.NORMAL;
                    state.mode = GodMode.NORMAL;
                    state.stage = GodStage.ARGOS;
                    state.gamesSinceLastGg = 0;
                    state.ggLoopRate = 0;
                    state.ggSetCount = 0;
                    state.ggTotalCoins = 0;
                }
            }
            case SGG -> {
                if (!state.sggMedusa && (currentFlag == GodFlag.BLUE7_MID || currentFlag == GodFlag.ICE)
                        && Math.floorMod(rng.nextInt(5), 5) == 0) {
                    state.sggMedusa = true;
                    state.stage = GodStage.SGG_MEDUSA;
                    setBanner("メデューサモード!", 0xC060FF, 50);
                    context.playSound(SlotSound.GOD_THUNDER);
                } else if (state.sggMedusa && currentFlag == GodFlag.MISS && Math.floorMod(rng.nextInt(6), 6) == 0) {
                    state.sggMedusa = false;
                    state.stage = GodStage.SGG_STAGE;
                }
                if (!state.sggMedusa) {
                    state.sggRemaining = Math.max(0, state.sggRemaining - 1);
                }
                if (state.sggRemaining <= 0) {
                    state.sggMedusa = false;
                    if (state.ggRemainingGames > 0) {
                        state.phase = GodState.Phase.GG;
                        state.stage = pickGgStage(rng);
                        startAppropriateBgm(context);
                    } else {
                        state.ggStockCount = Math.max(0, state.ggStockCount - 1);
                        startNextGgSet(rng, context);
                    }
                }
            }
            case G_STOP -> {
                state.gStopRemaining = Math.max(0, state.gStopRemaining - 1);
                if (currentFlag == GodFlag.BLUE7_COMMON || currentFlag == GodFlag.BLUE7_MID || currentFlag == GodFlag.ICE) {
                    state.gStopMirrors = Math.min(3, state.gStopMirrors + 1);
                }
                switch (outcome) {
                    case G_STOP_SGG -> {
                        enterOrExtendSgg(context);
                        sggTriggered = true;
                    }
                    case G_STOP_GOD_5SET -> {
                        enterGg(rng, 5, GodSpec.drawLoopRateForNormalGg(rng), context);
                        ggTriggered = true;
                    }
                    case G_STOP_V_3SET -> {
                        enterGg(rng, 3, GodSpec.drawLoopRateForNormalGg(rng), context);
                        ggTriggered = true;
                    }
                    case G_STOP_ODD_1SET -> {
                        enterGg(rng, 1, GodSpec.drawLoopRateForNormalGg(rng), context);
                        ggTriggered = true;
                    }
                    default -> {
                        if (state.gStopRemaining <= 0) {
                            state.phase = GodState.Phase.NORMAL;
                            state.stage = GodSpec.stageForNormalMode(rng, state.mode);
                        }
                    }
                }
            }
        }

        return new StopResult(true, true, penaltyTriggered, naviMatched, payout, ggTriggered, sggTriggered, gStopTriggered, false);
    }

    private void enterGg(RandomGenerator rng, int sets, int loopRate, MachineContext context) {
        stats.totalBonusCount++;
        if (sets >= 5) {
            stats.totalBigBonusCount++;
        }
        state.gamesSinceLastGg = 0;
        state.ggStockCount += Math.max(0, sets - 1);
        state.ggLoopRate = Math.max(state.ggLoopRate, loopRate);
        startNextGgSet(rng, context);
    }

    private void startNextGgSet(RandomGenerator rng, MachineContext context) {
        state.phase = GodState.Phase.GG;
        state.ggRemainingGames = GodSpec.GG_GAMES;
        state.ggSetCount++;
        state.stage = pickGgStage(rng);
        setBanner("GOD GAME SET " + state.ggSetCount, 0xFFD840, 55);
        context.playSound(SlotSound.GOD_GG_START);
        startAppropriateBgm(context);
    }

    private void planSpinOutcomeAndLcd(RandomGenerator rng) {
        this.plannedOutcome = PlannedOutcome.NONE;
        this.plannedWinDigit = 0;

        if (currentFlag == GodFlag.GOD || currentFlag == GodFlag.RED7) {
            state.lcdDigits = new int[]{7, 7, 7};
            if (state.phase == GodState.Phase.G_STOP) {
                state.gStopDigits = new int[]{7, 7, 7};
            }
            return;
        }

        switch (state.phase) {
            case NORMAL -> {
                if (state.penaltyRemaining > 0) {
                    rollNormalLcdDigits(rng, false);
                    return;
                }
                if (state.gamesSinceLastGg + 1 >= GodSpec.CEILING_GAMES) {
                    this.plannedOutcome = PlannedOutcome.NORMAL_CEILING_GG;
                    this.plannedWinDigit = pickGgWinDigit(rng, state.ggStockCount);
                    state.lcdDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                    return;
                }
                char previewCode = previewHistoryCode(currentFlag);
                int yStreak = previewTrailingHistory('Y', previewCode);
                int bStreak = previewTrailingHistory('B', previewCode);
                if (yStreak >= 4 || (yStreak == 3 && Math.floorMod(rng.nextInt(4), 4) == 0)) {
                    this.plannedOutcome = PlannedOutcome.NORMAL_GG;
                } else if (bStreak >= 5) {
                    this.plannedOutcome = PlannedOutcome.NORMAL_GG;
                } else if (bStreak >= 4 || (bStreak == 3 && Math.floorMod(rng.nextInt(4), 4) == 0)) {
                    this.plannedOutcome = PlannedOutcome.NORMAL_G_STOP;
                } else {
                    int permille = GodSpec.directGgPermille(settingId, state.mode, currentFlag);
                    if (permille > 0 && Math.floorMod(rng.nextInt(1000), 1000) < permille) {
                        this.plannedOutcome = PlannedOutcome.NORMAL_GG;
                    }
                }
                if (this.plannedOutcome == PlannedOutcome.NORMAL_GG) {
                    this.plannedWinDigit = pickGgWinDigit(rng, state.ggStockCount);
                    state.lcdDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                } else {
                    rollNormalLcdDigits(rng, false);
                }
            }
            case GG, SGG -> rollNormalLcdDigits(rng, false);
            case G_ZONE -> {
                int nextRemaining = Math.max(0, state.gZoneRemaining - 1);
                boolean hasContinuation = state.ggStockCount > 0;
                if (!hasContinuation && nextRemaining == 0 && state.ggLoopRate > 0
                        && Math.floorMod(rng.nextInt(100), 100) < state.ggLoopRate) {
                    hasContinuation = true;
                }
                boolean revealNow = hasContinuation && (nextRemaining == 0 || Math.floorMod(rng.nextInt(3), 3) == 0);
                if (revealNow) {
                    this.plannedOutcome = PlannedOutcome.G_ZONE_CONTINUE;
                    int stockAfterConsume = Math.max(0, state.ggStockCount - 1);
                    this.plannedWinDigit = pickGgWinDigit(rng, stockAfterConsume);
                    state.lcdDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                } else {
                    rollNormalLcdDigits(rng, false);
                }
            }
            case G_STOP -> {
                int nextMirrors = state.gStopMirrors;
                if (currentFlag == GodFlag.BLUE7_COMMON || currentFlag == GodFlag.BLUE7_MID || currentFlag == GodFlag.ICE) {
                    nextMirrors = Math.min(3, nextMirrors + 1);
                }
                int winChancePercent = 10 + nextMirrors * 12;
                if (Math.floorMod(rng.nextInt(100), 100) < winChancePercent) {
                    int prizeRoll = Math.floorMod(rng.nextInt(100), 100);
                    if (prizeRoll < 8) {
                        this.plannedOutcome = PlannedOutcome.G_STOP_SGG;
                        this.plannedWinDigit = 9; // S-S-S
                    } else if (prizeRoll < 16) {
                        this.plannedOutcome = PlannedOutcome.G_STOP_GOD_5SET;
                        this.plannedWinDigit = 7; // 7-7-7
                    } else if (prizeRoll < 32) {
                        this.plannedOutcome = PlannedOutcome.G_STOP_V_3SET;
                        this.plannedWinDigit = 8; // V-V-V
                    } else {
                        int[] odds = {1, 3, 5};
                        this.plannedOutcome = PlannedOutcome.G_STOP_ODD_1SET;
                        this.plannedWinDigit = odds[Math.floorMod(rng.nextInt(odds.length), odds.length)];
                    }
                    state.gStopDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                    state.lcdDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                } else {
                    int[] pool = {1, 3, 5, 7, 8, 9};
                    int d0 = pool[Math.floorMod(rng.nextInt(pool.length), pool.length)];
                    int d1 = pool[Math.floorMod(rng.nextInt(pool.length), pool.length)];
                    int d2 = pool[Math.floorMod(rng.nextInt(pool.length), pool.length)];
                    if (d0 == d1 && d1 == d2) {
                        d2 = (d2 == 1) ? 3 : 1;
                    }
                    state.gStopDigits = new int[]{d0, d1, d2};
                    state.lcdDigits = new int[]{d0, d1, d2};
                }
            }
        }
    }

    private int pickGgWinDigit(RandomGenerator rng, int remainingStock) {
        if (remainingStock >= 4) {
            return 7;
        }
        if (remainingStock >= 2) {
            return 8; // V-V-V
        }
        int[] odds = {1, 3, 5};
        return odds[Math.floorMod(rng.nextInt(odds.length), odds.length)];
    }

    private static char previewHistoryCode(GodFlag flag) {
        return switch (flag) {
            case YELLOW7_MID, YELLOW7_DIAG -> 'Y';
            case BLUE7_MID, BLUE7_COMMON -> 'B';
            case GOD -> 'G';
            case RED7 -> 'R';
            default -> 'N';
        };
    }

    private int previewTrailingHistory(char target, char nextCode) {
        if (nextCode != target) {
            return 0;
        }
        return Math.min(GodSpec.HISTORY_SIZE, state.countTrailingHistory(target) + 1);
    }

    private GodStage pickGgStage(RandomGenerator rng) {
        if (state.ggStockCount >= 4) {
            int roll = Math.floorMod(rng.nextInt(100), 100);
            if (roll < 35) return GodStage.GG_AMAZING;
            if (roll < 75) return GodStage.GG_ZEUS;
        }
        return GodStage.GG_OLYMPUS;
    }

    private void enterOrExtendSgg(MachineContext context) {
        boolean wasSgg = (state.phase == GodState.Phase.SGG);
        state.ggStockCount++;
        state.phase = GodState.Phase.SGG;
        state.sggRemaining = GodSpec.SGG_GAMES;
        if (!wasSgg) {
            state.sggMedusa = false;
            state.stage = GodStage.SGG_STAGE;
            setBanner("SPECIAL GOD GAME!", 0xFF4444, 65);
            context.playSound(SlotSound.GOD_RED7_SGG);
        } else {
            setBanner("赤7揃い! SGG再セット", 0xFF4040, 45);
            context.playSound(SlotSound.GOD_STOCK_UP);
        }
        context.spawnParticle("flame", 0.0, 0.15, 0.14, 14, 0.22, 0.05);
        startAppropriateBgm(context);
    }

    private void enterGStop() {
        state.phase = GodState.Phase.G_STOP;
        state.gStopRemaining = GodSpec.G_STOP_GAMES;
        state.gStopMirrors = 0;
        state.gStopDigits = new int[]{1, 3, 5};
        state.stage = GodStage.G_STOP_STAGE;
        setBanner("G-STOP 5G!!", 0x48D8FF, 55);
    }

    private void rollNormalLcdDigits(RandomGenerator rng, boolean forceOdd) {
        int d0 = 1 + Math.floorMod(rng.nextInt(7), 7);
        int d1 = 1 + Math.floorMod(rng.nextInt(7), 7);
        int d2 = 1 + Math.floorMod(rng.nextInt(7), 7);
        if (!forceOdd && d0 == d1 && d1 == d2) {
            d2 = (d2 % 7) + 1;
        }
        state.lcdDigits = new int[]{d0, d1, d2};
    }

    private void setBanner(String text, int colorRgb, int ticks) {
        this.bannerText = text;
        this.bannerColorRgb = colorRgb;
        this.bannerTicks = ticks;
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
        for (GodReel reel : reels) {
            if (reel.isRunning()) {
                double deltaSymbols = clampedDeltaMs * (GodSpec.REEL_RPM * reel.getLength()) / 60_000.0;
                reel.advance(deltaSymbols);
                moved = true;
            }
        }
        return moved;
    }

    public synchronized boolean processPayoutTick(long tick) {
        if (tick % 2 != 0 || state.payOut <= 0) {
            return false;
        }
        state.payOut--;
        if (state.coin < GodSpec.MAX_CREDIT) {
            state.coin++;
        } else {
            state.tray++;
        }
        return true;
    }

    private boolean areAllReelsStopped() {
        return reels[0].isStopped() && reels[1].isStopped() && reels[2].isStopped();
    }

    private void syncReelsToState() {
        state.savedReelIndices = new int[]{
                reels[0].getCount(),
                reels[1].getCount(),
                reels[2].getCount()
        };
        state.savedStatus = status;
        state.savedCurrentFlag = currentFlag;
        state.savedNaviOrder = naviOrder != null ? Arrays.copyOf(naviOrder, naviOrder.length) : null;
        state.savedShowNavi = showNavi;
        state.savedStopSequence = Arrays.copyOf(stopSequence, stopSequence.length);
        state.savedStopCount = stopCount;
        state.savedSpinTriggeredPenalty = spinTriggeredPenalty;
        state.savedReelRunning = new boolean[]{
                !reels[0].isStopped(),
                !reels[1].isStopped(),
                !reels[2].isStopped()
        };
        state.savedFreezeTicks = freezeTicks;
        state.savedActiveEffect = activeEffect;
        state.savedDoorOpen = doorOpen;
        state.savedPlannedOutcome = plannedOutcome;
        state.savedPlannedWinDigit = plannedWinDigit;
    }

    @Override
    public synchronized String serializeState() {
        syncReelsToState();
        return state.toStateJson();
    }

    @Override
    public synchronized MachineSnapshot snapshot() {
        syncReelsToState();
        return new MachineSnapshot(
                settingId,
                state.coin,
                state.tray,
                state.payOut,
                state.gameCount,
                state.toStateJson(),
                stats.copy()
        );
    }

    @Override
    public synchronized void cancelPlay() {
        for (GodReel reel : reels) {
            reel.stop(0);
        }
        freezeTicks = 0;
        plannedOutcome = PlannedOutcome.NONE;
        plannedWinDigit = 0;
        status = SlotStatus.IDLE;
    }

    @Override
    public synchronized @Nullable CashoutResult tryCashOut() {
        if ((status != SlotStatus.IDLE && status != SlotStatus.WAITING) || state.payOut > 0 || freezeTicks > 0) {
            return null;
        }
        long games = state.gameCount;
        long credit = state.coin;
        long tray = state.tray;
        long total = credit + tray;
        if (total > 0) {
            stats.totalPayOut += total;
            state.coin = 0;
            state.tray = 0;
        }
        cancelPlay();
        return new CashoutResult(total, credit, tray, games);
    }

    @Override
    public synchronized void restoreCashedOutCoins(long creditAmount, long trayAmount) {
        long total = Math.max(0L, creditAmount) + Math.max(0L, trayAmount);
        if (creditAmount > 0) state.coin += creditAmount;
        if (trayAmount > 0) state.tray += trayAmount;
        if (total > 0) stats.totalPayOut = Math.max(0L, stats.totalPayOut - total);
    }

    @Override
    public synchronized void addPayout(long amount) {
        if (amount > 0) state.payOut += amount;
    }

    @Override
    public synchronized void addPayInStat(long amount) {
        if (amount > 0) stats.totalPayIn += amount;
    }

    @Override
    public synchronized void nextSetting() {
        settingId = (settingId % GodSpec.maxSetting()) + 1;
    }

    @Override
    public synchronized int setSettingId(int settingId) {
        this.settingId = Math.max(1, Math.min(GodSpec.maxSetting(), settingId));
        return this.settingId;
    }

    @Override
    public int getMaxSetting() {
        return GodSpec.maxSetting();
    }

    @Override
    public synchronized int getSettingId() {
        return settingId;
    }

    @Override
    public synchronized long getCredit() {
        return state.coin;
    }

    @Override
    public synchronized long getTray() {
        return state.tray;
    }

    @Override
    public synchronized long getPayOut() {
        return state.payOut;
    }

    @Override
    public synchronized long getGameCount() {
        return state.gameCount;
    }

    @Override
    public synchronized SlotStatus getStatus() {
        return status;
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
    public synchronized @Nullable String getDebugFlagName() {
        return debugForcedFlag != null ? debugForcedFlag.name() : null;
    }

    @Override
    public synchronized void nextDebugFlag() {
        GodFlag[] flags = GodFlag.values();
        int nextIdx = debugForcedFlag == null ? 0 : (debugForcedFlag.ordinal() + 1) % flags.length;
        debugForcedFlag = flags[nextIdx];
    }

    public synchronized void setDebugForcedFlag(@Nullable GodFlag flag) {
        this.debugForcedFlag = flag;
    }

    @Override
    public synchronized void resetRam() {
        state.coin = 0;
        state.tray = 0;
        state.payOut = 0;
        state.gameCount = 0;
        state.gamesSinceLastGg = 0;
        state.phase = GodState.Phase.NORMAL;
        state.mode = GodMode.LOW;
        state.stage = GodStage.ARGOS;
        state.ggRemainingGames = 0;
        state.ggStockCount = 0;
        state.ggLoopRate = 0;
        state.ggSetCount = 0;
        state.ggTotalCoins = 0;
        state.gZoneRemaining = 0;
        state.sggRemaining = 0;
        state.sggMedusa = false;
        state.gStopRemaining = 0;
        state.gStopMirrors = 0;
        state.penaltyRemaining = 0;
        state.replay = false;
        state.history = "";
        state.lcdDigits = new int[]{1, 2, 3};
        this.lastSpinStartMs = 0L;
        this.naviOrder = null;
        this.showNavi = false;
        this.activeEffect = EffectType.NONE;
        this.doorOpen = false;
        this.bannerTicks = 0;
        this.thunderFlashTicks = 0;
        cancelPlay();
    }

    @Override
    public synchronized SlotStats getStatsSnapshot() {
        return stats.copy();
    }

    public synchronized GodState getStateSnapshot() {
        return state.copy();
    }

    public synchronized GodReel getReel(int index) {
        return reels[index];
    }

    public synchronized boolean isFreezeActive() {
        return freezeTicks > 0;
    }

    public synchronized boolean isThunderFlashing() {
        return thunderFlashTicks > 0;
    }

    public synchronized EffectType getActiveEffect() {
        return activeEffect;
    }

    public synchronized boolean isDoorOpen() {
        return doorOpen;
    }

    public synchronized @Nullable int[] getVisibleNaviOrder() {
        if (!showNavi || naviOrder == null || !status.isPlaying()) {
            return null;
        }
        return Arrays.copyOf(naviOrder, naviOrder.length);
    }

    public synchronized int getStopCount() {
        return stopCount;
    }

    public synchronized String getBannerText() {
        return bannerTicks > 0 ? bannerText : "";
    }

    public synchronized int getBannerColorRgb() {
        return bannerColorRgb;
    }
}
