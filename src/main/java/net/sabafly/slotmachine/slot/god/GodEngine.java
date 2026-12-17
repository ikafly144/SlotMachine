// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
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

/**
 * Engine for Smaslot Million God - Kamigami no Kiseki (スマスロ ミリオンゴッド-神々の軌跡-).
 */
public class GodEngine implements SlotMachineEngine {

    private static final long MAX_REEL_DELTA_MS = 200L;

    public enum EffectType {
        NONE,
        DELAYED,
        THUNDER,
        GOD_THUNDER,
        DOOR_NORMAL,
        DOOR_RED,
        DOOR_GOLD,
        ARTEMIS_ARROW,
        BLACKHOLE,
        HEAT_HAZE,
        AURORA
    }

    public enum PlannedOutcome {
        NONE,
        NORMAL_CEILING_GG,
        NORMAL_CEILING_ZZONE,
        PREQUEL_GG,
        PREQUEL_ZZONE,
        GAIA_GG,
        GAIA_ZZONE,
        G_ZONE_CONTINUE,
        SGG_RETRY_CONTINUE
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
            boolean zZoneTriggered,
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
    private int plannedCeilingLoopRate = 0;
    private boolean plannedConsumeStock = true;
    private boolean plannedGaiaWinNeedsNavi = false;
    private int freezeTicks = 0;
    private int bannerTicks = 0;
    private String bannerText = "";
    private int bannerColorRgb = 0xFFD840;
    private int thunderFlashTicks = 0;

    private long lastSpinStartMs = 0L;
    private long waitUntilMs = 0L;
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
        this.settingId = GodSpec.clampSetting(settingId);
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
        this.plannedCeilingLoopRate = state.savedPlannedCeilingLoopRate;
        this.plannedConsumeStock = state.savedPlannedConsumeStock;
        this.plannedGaiaWinNeedsNavi = state.savedPlannedGaiaWinNeedsNavi;
        this.waitUntilMs = Math.max(0L, state.savedWaitUntilMs);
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
        return state.phase == GodState.Phase.GG
                || state.phase == GodState.Phase.SGG
                || state.phase == GodState.Phase.SGG_RETRY
                || state.phase == GodState.Phase.Z_ZONE
                || state.phase == GodState.Phase.Z_GAME;
    }

    private void startAppropriateBgm(MachineContext context) {
        if (state.phase == GodState.Phase.Z_ZONE || state.phase == GodState.Phase.Z_GAME) {
            context.startBgmLoop(SlotSound.GOD_Z_BGM, 4,
                    () -> state.phase == GodState.Phase.Z_ZONE || state.phase == GodState.Phase.Z_GAME, null);
        } else if (state.phase == GodState.Phase.SGG || state.phase == GodState.Phase.SGG_RETRY) {
            context.startBgmLoop(SlotSound.GOD_SGG_BGM, 6,
                    () -> state.phase == GodState.Phase.SGG || state.phase == GodState.Phase.SGG_RETRY, null);
        } else if (state.phase == GodState.Phase.GG) {
            if (state.stage == GodStage.GG_GOD) {
                context.startBgmLoop(SlotSound.GOD_STAGE_BGM, 6,
                        () -> state.phase == GodState.Phase.GG && state.stage == GodStage.GG_GOD, null);
            } else if (state.stage == GodStage.GG_AMAZING) {
                context.startBgmLoop(SlotSound.GOD_AMAZING_BGM, 6,
                        () -> state.phase == GodState.Phase.GG && state.stage == GodStage.GG_AMAZING, null);
            } else if (state.stage == GodStage.GG_ZEUS || state.zeusMode) {
                context.startBgmLoop(SlotSound.GOD_ZEUS_BGM, 4,
                        () -> state.phase == GodState.Phase.GG
                                && (state.stage == GodStage.GG_ZEUS || state.zeusMode)
                                && state.stage != GodStage.GG_GOD
                                && state.stage != GodStage.GG_AMAZING, null);
            } else {
                context.startBgmLoop(SlotSound.GOD_GG_BGM, 6,
                        () -> state.phase == GodState.Phase.GG
                                && state.stage != GodStage.GG_GOD
                                && state.stage != GodStage.GG_AMAZING
                                && state.stage != GodStage.GG_ZEUS
                                && !state.zeusMode, null);
            }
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
            context.playSound(SlotSound.GOD_PAYOUT_TICK);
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
            case LEND_COINS -> { context.requestLend(); yield true; }
            case CASHOUT -> { context.requestCashout(); yield true; }
            case WITHDRAW_MEDAL -> { context.requestWithdraw(); yield true; }
            case START_LEVER -> handleStartLever(nowMs, context);
            case STOP_LEFT -> handleStop(0, nowMs, context);
            case STOP_CENTER -> handleStop(1, nowMs, context);
            case STOP_RIGHT -> handleStop(2, nowMs, context);
        };
        if (acted) {
            context.swingHand();
        }
    }

    private boolean handleStartLever(long nowMs, MachineContext context) {
        StartResult result = start(ThreadLocalRandom.current(), nowMs, context);
        if (result == StartResult.STARTED) {
            playSpinStartAudio(context);
            return true;
        }
        if (result == StartResult.WAITING) {
            context.playSound(SlotSound.GOD_STOP_1);
            return true;
        }
        return result == StartResult.FREEZING;
    }

    private void playSpinStartAudio(MachineContext context) {
        if (activeEffect == EffectType.DELAYED) {
            context.playSound(SlotSound.GOD_LEVER_DELAYED);
        } else {
            context.playSound(SlotSound.GOD_LEVER);
        }
        switch (activeEffect) {
            case THUNDER, GOD_THUNDER -> context.playSound(SlotSound.GOD_THUNDER);
            case DOOR_NORMAL, DOOR_RED, DOOR_GOLD -> context.playSound(SlotSound.GOD_DOOR);
            case ARTEMIS_ARROW -> context.playSound(SlotSound.GOD_ARROW);
            case BLACKHOLE -> context.playSound(SlotSound.GOD_BLACKHOLE);
            case AURORA -> context.playSound(SlotSound.GOD_AURORA);
            default -> {}
        }
        if (showNavi) {
            if (currentFlag == GodFlag.GAIA_BELL) {
                context.playSound(SlotSound.GOD_GAIA_NAVI);
            } else {
                context.playSound(SlotSound.GOD_NAVI);
            }
        }
    }

    private boolean handleAutoStop(long nowMs, MachineContext context) {
        if (!status.isPlaying() || freezeTicks > 0) {
            return false;
        }
        int nextReel = -1;
        if (showNavi && naviOrder != null && stopCount < 3) {
            int candidate = naviOrder[stopCount];
            if (reels[candidate].isRunning()) {
                nextReel = candidate;
            }
        }
        if (nextReel < 0) {
            for (int i = 0; i < 3; i++) {
                if (reels[i].isRunning()) {
                    nextReel = i;
                    break;
                }
            }
        }
        return nextReel >= 0 && handleStop(nextReel, nowMs, context);
    }

    private boolean handleStop(int reelIdx, long nowMs, MachineContext context) {
        int stepBefore = stopCount;
        StopResult res = stopReel(reelIdx, ThreadLocalRandom.current(), context);
        if (!res.accepted()) {
            return false;
        }
        SlotSound stopSe = switch (stepBefore) {
            case 0 -> SlotSound.GOD_STOP_1;
            case 1 -> SlotSound.GOD_STOP_2;
            default -> SlotSound.GOD_STOP_3;
        };
        context.playSound(stopSe);
        return true;
    }

    public synchronized StartResult start(RandomGenerator rng, long nowMs) {
        return start(rng, nowMs, MachineContext.NOOP);
    }

    public synchronized StartResult start(RandomGenerator rng, long nowMs, MachineContext context) {
        if (status != SlotStatus.IDLE || state.payOut > 0 || freezeTicks > 0) {
            return StartResult.BUSY;
        }
        if (!state.replay && (state.coin + state.tray) < GodSpec.BET_COINS) {
            return StartResult.INSUFFICIENT_COINS;
        }
        if (lastSpinStartMs > 0 && (nowMs - lastSpinStartMs) < GodSpec.WAIT_MILLIS) {
            this.waitUntilMs = lastSpinStartMs + GodSpec.WAIT_MILLIS;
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
        if ((waitUntilMs > 0 && nowMs < waitUntilMs)
                || (lastSpinStartMs > 0 && (nowMs - lastSpinStartMs) < GodSpec.WAIT_MILLIS)) {
            return StartResult.WAITING;
        }
        if (!state.replay && (state.coin + state.tray) < GodSpec.BET_COINS) {
            this.waitUntilMs = 0L;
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
        this.waitUntilMs = 0L;

        this.stopCount = 0;
        this.spinTriggeredPenalty = false;
        Arrays.fill(this.stopSequence, -1);
        this.doorOpen = false;

        if (debugForcedFlag != null) {
            this.currentFlag = debugForcedFlag;
            this.debugForcedFlag = null;
        } else {
            this.currentFlag = GodSpec.drawFlag(rng, settingId);
            // Z-ZONE / Z-GAME boost Yellow 7 probability to ~1/1.4 per real machine
            if ((state.phase == GodState.Phase.Z_ZONE || state.phase == GodState.Phase.Z_GAME)
                    && !this.currentFlag.isYellow7()
                    && this.currentFlag != GodFlag.GOD
                    && this.currentFlag != GodFlag.RED7
                    && Math.floorMod(rng.nextInt(3), 3) == 0) {
                this.currentFlag = GodFlag.YELLOW7_NAVI;
            }
        }

        // Push-order navigation setup
        if (currentFlag == GodFlag.GAIA_BELL) {
            // Gaia Navi is always Right 1st ({2, 0, 1} or {2, 1, 0}) and shown even in NORMAL!
            this.naviOrder = Math.floorMod(rng.nextInt(2), 2) == 0 ? new int[]{2, 0, 1} : new int[]{2, 1, 0};
            this.showNavi = true;
        } else if (currentFlag == GodFlag.YELLOW7_NAVI) {
            this.naviOrder = GodSpec.PUSH_ORDERS[Math.floorMod(rng.nextInt(GodSpec.PUSH_ORDERS.length), GodSpec.PUSH_ORDERS.length)];
            this.showNavi = (state.phase == GodState.Phase.GG
                    || state.phase == GodState.Phase.SGG
                    || state.phase == GodState.Phase.SGG_RETRY
                    || state.phase == GodState.Phase.G_ZONE
                    || state.phase == GodState.Phase.Z_ZONE
                    || state.phase == GodState.Phase.Z_GAME);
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
            return;
        }
        if (currentFlag == GodFlag.RED7 || currentFlag == GodFlag.RED7_FAKE) {
            if (roll < 45) activeEffect = EffectType.DOOR_RED;
            else if (roll < 75) activeEffect = EffectType.DOOR_NORMAL;
            else activeEffect = EffectType.DELAYED;
            return;
        }
        if (state.phase == GodState.Phase.GAIA) {
            if (plannedOutcome == PlannedOutcome.GAIA_GG || plannedOutcome == PlannedOutcome.GAIA_ZZONE || roll < 35) {
                activeEffect = (roll % 2 == 0) ? EffectType.AURORA : EffectType.THUNDER;
                thunderFlashTicks = (activeEffect == EffectType.THUNDER) ? 14 : 0;
            } else {
                activeEffect = EffectType.NONE;
            }
            return;
        }
        if (state.prequelRemainingGames > 0 && roll < 32) {
            if (roll < 14) activeEffect = EffectType.BLACKHOLE;
            else if (roll < 24) activeEffect = EffectType.THUNDER;
            else activeEffect = EffectType.HEAT_HAZE;
            thunderFlashTicks = (activeEffect == EffectType.THUNDER) ? 12 : 0;
            return;
        }
        if (currentFlag == GodFlag.BLUE7_UPPER || currentFlag == GodFlag.BLUE7_MID) {
            // Artemis Arrow effect (usually Blue7; if non-Blue7 in back heaven, hints Back Heaven!)
            if (roll < 28) {
                activeEffect = EffectType.ARTEMIS_ARROW;
                return;
            }
        }
        if (state.backMode == GodSpec.BackMode.BACK_HEAVEN && currentFlag == GodFlag.YELLOW7_LOWER && roll < 45) {
            activeEffect = EffectType.ARTEMIS_ARROW; // Blue7 negated -> Back Heaven hint!
            return;
        }
        if (currentFlag.isRare()) {
            if (roll < 25) {
                activeEffect = EffectType.THUNDER;
                thunderFlashTicks = 12;
            } else if (roll < 45) {
                activeEffect = EffectType.BLACKHOLE;
            } else if (roll < 60) {
                activeEffect = EffectType.DOOR_NORMAL;
            } else if (roll < 72) {
                activeEffect = EffectType.DELAYED;
            } else {
                activeEffect = EffectType.HEAT_HAZE;
            }
            return;
        }
        if ((state.mode == GodMode.HEAVEN || state.mode == GodMode.SUPER_HEAVEN) && roll < 18) {
            activeEffect = EffectType.HEAT_HAZE;
            return;
        }
        if (currentFlag == GodFlag.MISS && roll < 4) {
            activeEffect = roll < 2 ? EffectType.THUNDER : EffectType.HEAT_HAZE;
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
        // Normal mode irregular stop triggers 5G penalty EXCEPT on GOD / RED7 / GAIA_BELL (right-1st navi)
        if (stopCount == 0 && state.phase == GodState.Phase.NORMAL && reelIdx != 0
                && currentFlag != GodFlag.GOD && currentFlag != GodFlag.RED7 && currentFlag != GodFlag.GAIA_BELL) {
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

        // If a planned Gaia history win depended on matching push-order navi and the player missed,
        // cancel the win immediately and adjust a still-spinning LCD digit so stopped digits never change.
        if (plannedGaiaWinNeedsNavi
                && (naviOrder == null || stopSequence[stopCount - 1] != naviOrder[stopCount - 1])) {
            plannedOutcome = PlannedOutcome.NONE;
            plannedWinDigit = 0;
            plannedGaiaWinNeedsNavi = false;
            breakUnstoppedLcdTrio();
        }

        if (!areAllReelsStopped()) {
            return new StopResult(true, false, penaltyTriggered, false, 0, false, false, false, false);
        }

        this.status = SlotStatus.IDLE;
        return resolveCompletedSpin(rng, penaltyTriggered, context);
    }

    private void breakUnstoppedLcdTrio() {
        if (state.lcdDigits == null || state.lcdDigits.length != 3) {
            return;
        }
        if (state.lcdDigits[0] != state.lcdDigits[1] || state.lcdDigits[1] != state.lcdDigits[2]) {
            return;
        }
        for (int i = 2; i >= 0; i--) {
            if (!reels[i].isStopped()) {
                int cur = state.lcdDigits[i];
                state.lcdDigits[i] = (cur <= 0) ? 1 : (cur % 7) + 1;
                return;
            }
        }
    }

    private void alignReelForCurrentFlag(int reelIdx) {
        GodReel reel = reels[reelIdx];
        switch (currentFlag) {
            case GOD -> reel.stopAtTargetRow(GodSymbol.GOD, 1);
            case RED7 -> reel.stopAtTargetRow(GodSymbol.RED7, 1);
            case RED7_FAKE -> {
                // Red 7 fake aligns RED7 on reels 0 & 1, misses on reel 2
                if (reelIdx < 2) reel.stopAtTargetRow(GodSymbol.RED7, 1);
                else reel.stopAtTargetRow(GodSymbol.BLANK, 1);
            }
            case YELLOW7_MID, YELLOW7_COMMON -> reel.stopAtTargetRow(GodSymbol.YELLOW7, 1);
            case YELLOW7_DIAG -> reel.stopAtTargetRow(GodSymbol.YELLOW7, reelIdx); // offset 0=bottom, 1=mid, 2=top (rising)
            case YELLOW7_LOWER -> reel.stopAtTargetRow(GodSymbol.YELLOW7, 0); // offset 0=bottom row
            case YELLOW7_NAVI -> {
                boolean onTrack = naviOrder != null && stopSequence[stopCount - 1] == naviOrder[stopCount - 1];
                if (onTrack) reel.stopAtTargetRow(GodSymbol.YELLOW7, 1);
                else reel.stopAtTargetRow(GodSymbol.BLANK, 1);
            }
            case GAIA_BELL -> {
                boolean onTrack = naviOrder != null && stopSequence[stopCount - 1] == naviOrder[stopCount - 1];
                if (onTrack) reel.stopAtTargetRow(GodSymbol.ICE, 1);
                else reel.stopAtTargetRow(GodSymbol.BLANK, 1);
            }
            case BLUE7_MID -> reel.stopAtTargetRow(GodSymbol.BLUE7, 1);
            case BLUE7_UPPER -> reel.stopAtTargetRow(GodSymbol.BLUE7, 2); // offset 2=top row
            case SP_ROLE -> reel.stopAtTargetRow(GodSymbol.FEATHER, 1);
            case MISS -> reel.stopAtTargetRow(GodSymbol.BLANK, 1);
        }
    }

    private StopResult resolveCompletedSpin(RandomGenerator rng, boolean penaltyTriggered, MachineContext context) {
        boolean naviMatched = false;
        int payout = 0;

        if (currentFlag == GodFlag.YELLOW7_NAVI || currentFlag == GodFlag.GAIA_BELL) {
            naviMatched = naviOrder != null
                    && stopSequence[0] == naviOrder[0]
                    && stopSequence[1] == naviOrder[1]
                    && stopSequence[2] == naviOrder[2];
            if (naviMatched) {
                payout = currentFlag.payoutCoins();
            }
        } else {
            payout = currentFlag.payoutCoins();
        }

        if (currentFlag.isReplay()) {
            state.replay = true;
        }
        if (payout > 0) {
            state.payOut += payout;
            if (isAtBgmActive()) {
                state.ggTotalCoins += payout;
            }
        }

        // Push role history ('W' for matched Gaia Bell acts as both Y and B wildcard)
        char histCode;
        if (currentFlag == GodFlag.YELLOW7_NAVI) {
            histCode = naviMatched ? 'Y' : 'N';
        } else if (currentFlag == GodFlag.GAIA_BELL) {
            histCode = naviMatched ? 'W' : 'N';
        } else {
            histCode = currentFlag.historyCode();
        }
        state.pushHistory(histCode);

        boolean ggTriggered = false;
        boolean sggTriggered = false;
        boolean zZoneTriggered = false;
        boolean godAligned = (currentFlag == GodFlag.GOD);

        PlannedOutcome outcome = this.plannedOutcome;
        int ceilingLoopRate = this.plannedCeilingLoopRate;
        boolean consumeStock = this.plannedConsumeStock;
        boolean gaiaWinNeedsNavi = this.plannedGaiaWinNeedsNavi;
        this.plannedOutcome = PlannedOutcome.NONE;
        this.plannedWinDigit = 0;
        this.plannedCeilingLoopRate = 0;
        this.plannedConsumeStock = true;
        this.plannedGaiaWinNeedsNavi = false;

        // 1. GOD alignment -> GOD Stage 50G + 3 GG sets (total 4 sets) + strong loop stock
        if (godAligned) {
            doorOpen = true;
            state.prequelRemainingGames = 0;
            state.ggLoopRate = Math.max(state.ggLoopRate, GodSpec.drawLoopRateForGod(rng));
            if (state.phase == GodState.Phase.SGG || state.phase == GodState.Phase.SGG_RETRY) {
                state.ggStockCount += 4;
                setBanner("GOD!! +4 STOCK", 0xFFD840, 80);
            } else {
                enterGodStagePgg(rng, context);
                setBanner("GOD揃い!! GOD STAGE", 0xFFD840, 80);
            }
            ggTriggered = true;
            context.playSound(SlotSound.GOD_FANFARE);
            context.spawnParticle("electric_spark", 0.0, 0.2, 0.14, 16, 0.22, 0.06);
            context.spawnParticle("totem_of_undying", 0.0, 0.15, 0.14, 12, 0.2, 0.06);
            return new StopResult(true, true, penaltyTriggered, naviMatched, payout, true, false, false, true);
        }

        // 2. RED7 alignment -> Planetary SGG + GG1 set + loop stock
        if (currentFlag == GodFlag.RED7) {
            doorOpen = true;
            state.prequelRemainingGames = 0;
            enterOrExtendSgg(rng, context);
            sggTriggered = true;
            return new StopResult(true, true, penaltyTriggered, naviMatched, payout, false, true, false, false);
        }

        // 3. Phase-specific resolution (LCD digits already pre-determined at beginSpin)
        switch (state.phase) {
            case NORMAL -> {
                if (state.penaltyRemaining > 0) {
                    if (!spinTriggeredPenalty) {
                        state.penaltyRemaining--;
                    }
                } else {
                    state.gamesSinceLastGg++;
                    if (outcome == PlannedOutcome.NORMAL_CEILING_ZZONE) {
                        state.prequelRemainingGames = 0;
                        state.ggLoopRate = Math.max(state.ggLoopRate, Math.max(1, ceilingLoopRate));
                        enterZZone(context);
                        zZoneTriggered = true;
                        setBanner("天井到達!! Z-ZONE", 0x48E8FF, 70);
                    } else if (outcome == PlannedOutcome.NORMAL_CEILING_GG) {
                        state.prequelRemainingGames = 0;
                        int loopRate = ceilingLoopRate > 0 ? ceilingLoopRate : 1;
                        enterGg(rng, 1, loopRate, context);
                        ggTriggered = true;
                        setBanner("天井到達!! GOD GAME", 0xFFD840, 70);
                    } else if (outcome == PlannedOutcome.PREQUEL_ZZONE) {
                        state.prequelRemainingGames = 0;
                        state.ggLoopRate = Math.max(state.ggLoopRate, state.prequelLoopRate);
                        state.ggStockCount += state.prequelStockBonus;
                        state.prequelStockBonus = 0;
                        enterZZone(context);
                        zZoneTriggered = true;
                    } else if (outcome == PlannedOutcome.PREQUEL_GG) {
                        state.prequelRemainingGames = 0;
                        int sets = 1 + state.prequelStockBonus;
                        int loop = Math.max(state.ggLoopRate, state.prequelLoopRate);
                        state.prequelStockBonus = 0;
                        doorOpen = true;
                        enterGg(rng, sets, loop, context);
                        ggTriggered = true;
                    } else if (state.prequelRemainingGames > 0) {
                        state.prequelRemainingGames--;
                        if (state.stage != GodStage.ATHENA && Math.floorMod(rng.nextInt(3), 3) == 0) {
                            state.stage = GodStage.ATHENA;
                        }
                    } else {
                        // Gaia Bell cycle check
                        boolean enteredGaia = false;
                        if (currentFlag == GodFlag.GAIA_BELL && naviMatched) {
                            state.gaiaBellCount++;
                            if (state.gaiaBellCount >= state.gaiaBellQuota) {
                                state.gaiaBellCount = 0;
                                if (Math.floorMod(rng.nextInt(1000), 1000) < GodSpec.gaiaTransitionPermille(state.gaiaMode)) {
                                    enterGaiaStage(context);
                                    enteredGaia = true;
                                }
                                state.gaiaMode = GodSpec.nextGaiaMode(rng, state.gaiaMode);
                                state.gaiaBellQuota = GodSpec.drawGaiaQuota(rng, state.gaiaMode);
                            }
                        }

                        if (!enteredGaia) {
                            // Normal GG / history trigger -> enters 本前兆 (prequel)
                            int yStreak = state.countTrailingHistory('Y');
                            int bStreak = state.countTrailingHistory('B');
                            int histProb = GodSpec.historyGgPer10000(settingId, yStreak, bStreak);
                            int directProb = GodSpec.directGgPer10000(settingId, state.mode, state.backMode, currentFlag);

                            boolean wonByHistory = histProb > 0 && Math.floorMod(rng.nextInt(10000), 10000) < histProb;
                            boolean wonByDirect = !wonByHistory && directProb > 0 && Math.floorMod(rng.nextInt(10000), 10000) < directProb;

                            if (wonByHistory || wonByDirect) {
                                startPrequel(rng, wonByHistory, false);
                            } else {
                                state.mode = GodSpec.transitionMode(rng, state.mode, currentFlag);
                                state.backMode = GodSpec.transitionBackMode(rng, state.backMode, currentFlag);
                                if (state.gameCount % 12 == 0 || currentFlag.isRare()) {
                                    state.stage = GodSpec.stageForNormalMode(rng, state.mode, false);
                                }
                            }
                        }
                    }
                }
            }
            case GAIA -> {
                boolean gaiaWinValid = !(gaiaWinNeedsNavi && !naviMatched);
                if (gaiaWinValid && outcome == PlannedOutcome.GAIA_ZZONE) {
                    state.gaiaRemainingGames = 0;
                    enterZZone(context);
                    zZoneTriggered = true;
                } else if (gaiaWinValid && outcome == PlannedOutcome.GAIA_GG) {
                    state.gaiaRemainingGames = 0;
                    doorOpen = true;
                    enterGg(rng, 1, GodSpec.drawLoopRateForNormalGg(rng, state.mode, currentFlag), context);
                    ggTriggered = true;
                } else {
                    // Guarantee extension when <= 3G remaining
                    if (state.gaiaRemainingGames > 0 && state.gaiaRemainingGames <= 3) {
                        int extPermille = (currentFlag == GodFlag.BLUE7_MID || currentFlag == GodFlag.YELLOW7_DIAG) ? 1000 : 53;
                        if (Math.floorMod(rng.nextInt(1000), 1000) < extPermille) {
                            state.gaiaRemainingGames += 3;
                        }
                    }
                    if (state.gaiaRemainingGames > 0) {
                        state.gaiaRemainingGames--;
                    } else {
                        // Fall back to NORMAL at 12.9% on MISS or missed YELLOW7_NAVI
                        boolean canFall = (currentFlag == GodFlag.MISS) || (currentFlag == GodFlag.YELLOW7_NAVI && !naviMatched);
                        if (canFall && Math.floorMod(rng.nextInt(1000), 1000) < 129) {
                            state.phase = GodState.Phase.NORMAL;
                            state.stage = GodSpec.stageForNormalMode(rng, state.mode, false);
                        }
                    }
                }
            }
            case Z_ZONE -> {
                boolean isYellowHit = (currentFlag.isYellow7() && (currentFlag != GodFlag.YELLOW7_NAVI || naviMatched));
                if (isYellowHit) {
                    state.zZoneAnyYellow = true;
                    state.zZoneYellowStreak++;
                    // Yellow 7 pauses Z-ZONE remaining decrement!
                    boolean instantZGame = (currentFlag == GodFlag.YELLOW7_DIAG || currentFlag == GodFlag.YELLOW7_MID);
                    if (instantZGame || state.zZoneYellowStreak >= 5) {
                        state.ggStockCount++;
                        enterZGame(context);
                    }
                } else {
                    state.zZoneYellowStreak = 0;
                    state.zZoneRemaining = Math.max(0, state.zZoneRemaining - 1);
                    if (state.zZoneRemaining <= 0) {
                        // Special bonus if zero yellow 7s landed across entire Z-ZONE
                        if (!state.zZoneAnyYellow) {
                            state.ggStockCount++;
                        }
                        int sets = Math.max(1, state.ggStockCount);
                        state.ggStockCount = Math.max(0, sets - 1);
                        startNextGgSet(rng, context);
                        ggTriggered = true;
                    }
                }
            }
            case Z_GAME -> {
                boolean isYellowHit = (currentFlag.isYellow7() && (currentFlag != GodFlag.YELLOW7_NAVI || naviMatched));
                if (isYellowHit) {
                    state.ggStockCount++;
                    state.zGameStockEarned++;
                    setBanner("Z-GAME STOCK +1!!", 0x48E8FF, 40);
                    context.playSound(SlotSound.GOD_ZGAME_STOCK);
                    context.spawnParticle("electric_spark", 0.0, 0.18, 0.14, 14, 0.22, 0.05);
                } else {
                    // End Z-GAME -> enter GG with accumulated stocks
                    if (state.ggStockCount > 0) {
                        state.ggStockCount--;
                    }
                    startNextGgSet(rng, context);
                    ggTriggered = true;
                }
            }
            case GG -> {
                state.ggRemainingGames = Math.max(0, state.ggRemainingGames - 1);
                boolean stockAdded = false;
                if (currentFlag == GodFlag.SP_ROLE && Math.floorMod(rng.nextInt(2), 2) == 0) {
                    state.ggStockCount++;
                    state.ggLoopRate = Math.max(state.ggLoopRate, 80);
                    stockAdded = true;
                } else if (currentFlag == GodFlag.YELLOW7_MID && Math.floorMod(rng.nextInt(3), 3) == 0) {
                    state.ggStockCount++;
                    stockAdded = true;
                } else if ((currentFlag == GodFlag.YELLOW7_DIAG || currentFlag == GodFlag.YELLOW7_COMMON)
                        && Math.floorMod(rng.nextInt(8), 8) == 0) {
                    state.ggStockCount++;
                    stockAdded = true;
                } else if (currentFlag == GodFlag.BLUE7_MID && Math.floorMod(rng.nextInt(12), 12) == 0) {
                    state.ggStockCount++;
                    stockAdded = true;
                }
                if (stockAdded) {
                    state.ggStockAddedThisSet = true;
                    setBanner("GG STOCK +1!", 0xFFD840, 45);
                    context.playSound(SlotSound.GOD_STOCK_UP);
                    context.spawnParticle("end_rod", 0.0, 0.15, 0.14, 10, 0.2, 0.04);
                }
                state.mode = GodSpec.transitionMode(rng, state.mode, currentFlag);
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
                    if (consumeStock && state.ggStockCount > 0) {
                        state.ggStockCount--;
                    }
                    startNextGgSet(rng, context);
                    ggTriggered = true;
                } else if (state.gZoneRemaining <= 0) {
                    // GG chain ended -> back to NORMAL
                    state.phase = GodState.Phase.NORMAL;
                    state.mode = GodMode.NORMAL;
                    state.stage = GodStage.APOLLO;
                    state.gamesSinceLastGg = 0;
                    state.ceilingTargetGames = GodSpec.CEILING_GAMES;
                    state.ggLoopRate = 0;
                    state.ggSetCount = 0;
                    state.ggTotalCoins = 0;
                    state.zeusMode = false;
                    state.ggStockAddedThisSet = false;
                }
            }
            case SGG -> {
                if (currentFlag.isRare() && Math.floorMod(rng.nextInt(4), 4) == 0) {
                    state.sggContinueStocks++;
                    setBanner("SGG CONTINUE STOCK!", 0xFF6080, 45);
                    context.playSound(SlotSound.GOD_STOCK_UP);
                }
                state.sggRemaining = Math.max(0, state.sggRemaining - 1);
                // Planetary stage upgrade reveal mid-set if target exceeds current stage
                GodStage targetPlanet = GodSpec.stageForSggGames(state.sggTargetGames);
                if (state.sggRemaining > 0 && state.stage.ordinal() < targetPlanet.ordinal()
                        && Math.floorMod(rng.nextInt(6), 6) == 0) {
                    state.stage = GodStage.values()[state.stage.ordinal() + 1];
                    setBanner("STAGE UP!! " + state.stage.name().replace("SGG_", ""), 0xFF80C0, 45);
                    context.playSound(SlotSound.GOD_SGG_STAGE_UP);
                }
                if (state.sggRemaining <= 0) {
                    state.phase = GodState.Phase.SGG_RETRY;
                    state.sggRetryRemaining = GodSpec.SGG_RETRY_GAMES;
                    state.stage = GodStage.SGG_RETRY_STAGE;
                    setBanner("SGG 引き戻し 3G", 0xFF5070, 45);
                }
            }
            case SGG_RETRY -> {
                state.sggRetryRemaining = Math.max(0, state.sggRetryRemaining - 1);
                if (outcome == PlannedOutcome.SGG_RETRY_CONTINUE) {
                    if (state.sggContinueStocks > 0) {
                        state.sggContinueStocks--;
                    }
                    startNextSggSet(rng, context);
                    sggTriggered = true;
                } else if (state.sggRetryRemaining <= 0) {
                    // SGG ended -> return to remaining GG or start next GG set
                    if (state.ggRemainingGames > 0) {
                        state.phase = GodState.Phase.GG;
                        state.stage = pickGgStage(rng);
                        startAppropriateBgm(context);
                    } else {
                        state.ggStockCount = Math.max(0, state.ggStockCount - 1);
                        startNextGgSet(rng, context);
                        ggTriggered = true;
                    }
                }
            }
        }

        return new StopResult(true, true, penaltyTriggered, naviMatched, payout, ggTriggered, sggTriggered, zZoneTriggered, false);
    }

    private void startPrequel(RandomGenerator rng, boolean fromHistory, boolean fromGaia) {
        state.prequelRemainingGames = GodSpec.drawPrequelGames(rng, fromHistory);
        state.prequelToZZone = Math.floorMod(rng.nextInt(1000), 1000) < GodSpec.zZoneUpgradePermille(settingId, fromGaia);

        // White 7 x3 uninterrupted in winning streak -> 80% loop stock!
        int whiteInY = state.countTrailingWhiteInStreak('Y');
        int whiteInB = state.countTrailingWhiteInStreak('B');
        if (fromHistory && (whiteInY >= 3 || whiteInB >= 3)) {
            state.prequelLoopRate = 80;
        } else {
            state.prequelLoopRate = GodSpec.drawLoopRateForNormalGg(rng, state.mode, currentFlag);
        }

        // Back Heaven awards multiple stocks on GG win
        if (state.backMode == GodSpec.BackMode.BACK_HEAVEN) {
            state.prequelStockBonus = 1 + Math.floorMod(rng.nextInt(3), 3); // +1~3 extra sets
            state.backMode = GodSpec.BackMode.BACK_NORMAL;
        } else {
            state.prequelStockBonus = 0;
        }
    }

    private void enterGaiaStage(MachineContext context) {
        state.phase = GodState.Phase.GAIA;
        state.stage = GodStage.GAIA_STAGE;
        state.gaiaRemainingGames = GodSpec.GAIA_GUARANTEE_GAMES;
        setBanner("GAIA STAGE!!", 0x48F0C8, 60);
        context.playSound(SlotSound.GOD_AURORA);
        context.spawnParticle("end_rod", 0.0, 0.18, 0.14, 14, 0.22, 0.05);
    }

    private void enterZZone(MachineContext context) {
        state.phase = GodState.Phase.Z_ZONE;
        state.stage = GodStage.Z_ZONE_STAGE;
        state.gamesSinceLastGg = 0;
        state.zZoneRemaining = GodSpec.Z_ZONE_GAMES;
        state.zZoneYellowStreak = 0;
        state.zZoneAnyYellow = false;
        state.zGameStockEarned = 0;
        setBanner("0揃い!! Z-ZONE 5G", 0x48E8FF, 65);
        context.playSound(SlotSound.GOD_ZERO_ALIGN);
        context.spawnParticle("electric_spark", 0.0, 0.18, 0.14, 16, 0.22, 0.05);
        startAppropriateBgm(context);
    }

    private void enterZGame(MachineContext context) {
        state.phase = GodState.Phase.Z_GAME;
        state.stage = GodStage.Z_GAME_STAGE;
        state.zGameStockEarned = 1;
        setBanner("Z-GAME 突入!!", 0x48E8FF, 65);
        context.playSound(SlotSound.GOD_ZGAME_START);
        context.spawnParticle("totem_of_undying", 0.0, 0.18, 0.14, 16, 0.24, 0.06);
        startAppropriateBgm(context);
    }

    private void enterGodStagePgg(RandomGenerator rng, MachineContext context) {
        stats.totalBonusCount++;
        stats.totalBigBonusCount++;
        state.gamesSinceLastGg = 0;
        state.ggStockCount += 3; // GOD Stage 50G + 3 GG sets = 4 sets total
        state.phase = GodState.Phase.GG;
        state.ggRemainingGames = GodSpec.GG_GAMES;
        state.ggSetCount++;
        state.ggStockAddedThisSet = false;
        state.stage = GodStage.GG_GOD;
        startAppropriateBgm(context);
    }

    private void enterGg(RandomGenerator rng, int sets, int loopRate, MachineContext context) {
        stats.totalBonusCount++;
        if (sets >= 4) {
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
        state.ggStockAddedThisSet = false;
        if (!state.zeusMode && state.ggSetCount >= 3 && Math.floorMod(rng.nextInt(12), 12) == 0) {
            state.zeusMode = true;
            state.mode = GodMode.SUPER_HEAVEN;
        }
        state.stage = pickGgStage(rng);
        setBanner("GOD GAME SET " + state.ggSetCount, 0xFFD840, 55);
        context.playSound(SlotSound.GOD_GG_START);
        startAppropriateBgm(context);
    }

    private GodStage pickGgStage(RandomGenerator rng) {
        if (state.zeusMode) {
            return GodStage.GG_ZEUS;
        }
        if (state.ggStockCount >= 4 && Math.floorMod(rng.nextInt(100), 100) < 35) {
            return GodStage.GG_AMAZING;
        }
        if (state.ggStockCount >= 1) {
            int roll = Math.floorMod(rng.nextInt(100), 100);
            if ((state.mode == GodMode.HEAVEN || state.mode == GodMode.SUPER_HEAVEN) && roll < 50) {
                return GodStage.GG_ZEUS;
            }
            if (state.mode.ordinal() >= GodMode.NORMAL.ordinal() && roll < 45) {
                return GodStage.GG_POSEIDON;
            }
        }
        return GodStage.GG_OLYMPUS;
    }

    private void enterOrExtendSgg(RandomGenerator rng, MachineContext context) {
        boolean inSgg = (state.phase == GodState.Phase.SGG);
        state.ggStockCount++;
        state.ggLoopRate = Math.max(state.ggLoopRate, GodSpec.drawLoopRateForNormalGg(rng, state.mode, GodFlag.RED7));
        if (inSgg) {
            state.sggContinueStocks++;
            setBanner("赤7揃い! SGG継続ストック", 0xFF4040, 45);
            context.playSound(SlotSound.GOD_STOCK_UP);
        } else {
            state.sggSetCount = 0;
            state.sggContinueStocks = 0;
            startNextSggSet(rng, context);
        }
        context.spawnParticle("flame", 0.0, 0.15, 0.14, 14, 0.22, 0.05);
    }

    private void startNextSggSet(RandomGenerator rng, MachineContext context) {
        state.phase = GodState.Phase.SGG;
        state.sggSetCount++;
        state.sggTargetGames = GodSpec.drawSggSetGames(rng, state.sggSetCount);
        state.sggRemaining = state.sggTargetGames;
        // Display either the true planet or start lower for mid-set upgrade excitement
        GodStage truePlanet = GodSpec.stageForSggGames(state.sggTargetGames);
        if (truePlanet.ordinal() > GodStage.SGG_MOON.ordinal() && Math.floorMod(rng.nextInt(3), 3) == 0) {
            state.stage = GodStage.SGG_MOON;
        } else {
            state.stage = truePlanet;
        }
        setBanner("SGG SET " + state.sggSetCount + " (" + state.stage.name().replace("SGG_", "") + ")", 0xFF4466, 65);
        context.playSound(SlotSound.GOD_RED7_SGG);
        startAppropriateBgm(context);
    }

    private void planSpinOutcomeAndLcd(RandomGenerator rng) {
        this.plannedOutcome = PlannedOutcome.NONE;
        this.plannedWinDigit = 0;
        this.plannedCeilingLoopRate = 0;
        this.plannedConsumeStock = true;
        this.plannedGaiaWinNeedsNavi = false;

        if (currentFlag == GodFlag.GOD) {
            state.lcdDigits = new int[]{7, 7, 7};
            return;
        }
        if (currentFlag == GodFlag.RED7) {
            // Kamigami no Kiseki displays S-S-S (9-9-9) on RED7 alignment!
            state.lcdDigits = new int[]{9, 9, 9};
            return;
        }

        switch (state.phase) {
            case NORMAL -> {
                if (state.penaltyRemaining > 0) {
                    rollNormalLcdDigits(rng, false);
                    return;
                }
                // Ceiling takes precedence over prequel so LCD and settlement always agree
                if (state.gamesSinceLastGg + 1 >= state.ceilingTargetGames) {
                    int reward = GodSpec.drawCeilingReward(rng);
                    if (reward < 0) {
                        this.plannedOutcome = PlannedOutcome.NORMAL_CEILING_ZZONE;
                        this.plannedCeilingLoopRate = 1;
                        this.plannedWinDigit = 0;
                        state.lcdDigits = new int[]{0, 0, 0};
                    } else {
                        this.plannedOutcome = PlannedOutcome.NORMAL_CEILING_GG;
                        this.plannedCeilingLoopRate = reward;
                        this.plannedWinDigit = pickGgWinDigit(rng, state.ggStockCount);
                        state.lcdDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                    }
                    return;
                }
                if (state.prequelRemainingGames == 1) {
                    if (state.prequelToZZone) {
                        this.plannedOutcome = PlannedOutcome.PREQUEL_ZZONE;
                        this.plannedWinDigit = 0;
                        state.lcdDigits = new int[]{0, 0, 0};
                    } else {
                        this.plannedOutcome = PlannedOutcome.PREQUEL_GG;
                        this.plannedWinDigit = pickGgWinDigit(rng, state.ggStockCount + state.prequelStockBonus);
                        state.lcdDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                    }
                    return;
                }
                rollNormalLcdDigits(rng, false);
            }
            case GAIA -> {
                char previewCode = previewHistoryCode(currentFlag);
                int yStreak = previewTrailingHistory('Y', previewCode);
                int bStreak = previewTrailingHistory('B', previewCode);
                int histProb = GodSpec.gaiaHistoryGgPer10000(yStreak, bStreak);
                int directProb = GodSpec.gaiaDirectGgPer10000(currentFlag);
                boolean directWon = directProb > 0 && Math.floorMod(rng.nextInt(10000), 10000) < directProb;
                boolean histWon = !directWon && histProb > 0 && Math.floorMod(rng.nextInt(10000), 10000) < histProb;
                if (directWon || histWon) {
                    this.plannedGaiaWinNeedsNavi = histWon && currentFlag == GodFlag.GAIA_BELL;
                    boolean toZZone = Math.floorMod(rng.nextInt(1000), 1000) < GodSpec.zZoneUpgradePermille(settingId, true);
                    if (toZZone) {
                        this.plannedOutcome = PlannedOutcome.GAIA_ZZONE;
                        this.plannedWinDigit = 0;
                        state.lcdDigits = new int[]{0, 0, 0};
                    } else {
                        this.plannedOutcome = PlannedOutcome.GAIA_GG;
                        this.plannedWinDigit = pickGgWinDigit(rng, state.ggStockCount);
                        state.lcdDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                    }
                } else {
                    rollNormalLcdDigits(rng, false);
                }
            }
            case Z_ZONE, Z_GAME, GG, SGG -> rollNormalLcdDigits(rng, false);
            case G_ZONE -> {
                int nextRemaining = Math.max(0, state.gZoneRemaining - 1);
                boolean zeusFreeContinue = state.zeusMode && state.ggStockAddedThisSet;
                boolean hasContinuation = zeusFreeContinue || state.ggStockCount > 0;
                boolean consumeStock = !zeusFreeContinue && state.ggStockCount > 0;
                if (!hasContinuation && nextRemaining == 0) {
                    if (state.zeusMode && Math.floorMod(rng.nextInt(2), 2) == 0) {
                        hasContinuation = true;
                        consumeStock = false;
                    } else if (state.ggLoopRate > 0 && Math.floorMod(rng.nextInt(100), 100) < state.ggLoopRate) {
                        hasContinuation = true;
                        consumeStock = false;
                    }
                }
                boolean revealNow;
                if (!hasContinuation) {
                    revealNow = false;
                } else if (nextRemaining == 0) {
                    revealNow = true;
                } else if (state.zeusMode && state.gZoneRemaining == GodSpec.G_ZONE_GAMES) {
                    revealNow = Math.floorMod(rng.nextInt(2), 2) == 0; // 50% on 1G in Zeus Mode
                } else {
                    revealNow = Math.floorMod(rng.nextInt(3), 3) == 0;
                }
                if (revealNow) {
                    if (consumeStock && state.zeusMode && Math.floorMod(rng.nextInt(2), 2) == 0) {
                        consumeStock = false;
                    }
                    this.plannedOutcome = PlannedOutcome.G_ZONE_CONTINUE;
                    this.plannedConsumeStock = consumeStock;
                    int stockAfter = consumeStock ? Math.max(0, state.ggStockCount - 1) : state.ggStockCount;
                    this.plannedWinDigit = pickGgWinDigit(rng, stockAfter);
                    state.lcdDigits = new int[]{plannedWinDigit, plannedWinDigit, plannedWinDigit};
                } else {
                    rollNormalLcdDigits(rng, false);
                }
            }
            case SGG_RETRY -> {
                int nextRemaining = Math.max(0, state.sggRetryRemaining - 1);
                boolean guaranteed = state.sggContinueStocks > 0;
                // >= 75% overall loop across 3G (~40% per game, or guaranteed on final G if stocked)
                boolean winNow = (guaranteed && nextRemaining == 0)
                        || (guaranteed && Math.floorMod(rng.nextInt(2), 2) == 0)
                        || (!guaranteed && Math.floorMod(rng.nextInt(100), 100) < 40);
                if (winNow) {
                    this.plannedOutcome = PlannedOutcome.SGG_RETRY_CONTINUE;
                    this.plannedWinDigit = 9; // S-S-S
                    state.lcdDigits = new int[]{9, 9, 9};
                } else {
                    rollNormalLcdDigits(rng, false);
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
            case YELLOW7_MID, YELLOW7_DIAG, YELLOW7_COMMON, YELLOW7_LOWER -> 'Y';
            case BLUE7_MID, BLUE7_UPPER -> 'B';
            case GAIA_BELL -> 'W';
            case GOD -> 'G';
            case RED7 -> 'R';
            default -> 'N';
        };
    }

    private int previewTrailingHistory(char target, char nextCode) {
        if (nextCode != target && nextCode != 'W') {
            return 0;
        }
        return Math.min(GodSpec.HISTORY_SIZE, state.countTrailingHistory(target) + 1);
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

    public synchronized void advanceReels(long nowMs) {
        if (!status.isPlaying() || freezeTicks > 0) {
            lastReelUpdateMs = nowMs;
            return;
        }
        if (lastReelUpdateMs <= 0L) {
            lastReelUpdateMs = nowMs;
            return;
        }
        long elapsedMs = nowMs - lastReelUpdateMs;
        if (elapsedMs <= 0L) {
            return;
        }
        long clampedMs = Math.min(elapsedMs, MAX_REEL_DELTA_MS);
        lastReelUpdateMs = nowMs;
        double symbolsPerMs = (GodSpec.REEL_RPM * 21.0) / 60_000.0;
        double delta = clampedMs * symbolsPerMs;
        for (GodReel reel : reels) {
            reel.advance(delta);
        }
    }

    public synchronized boolean processPayoutTick(long tick) {
        if (state.payOut <= 0 || tick % 2 != 0) {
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
        state.savedPlannedCeilingLoopRate = plannedCeilingLoopRate;
        state.savedPlannedConsumeStock = plannedConsumeStock;
        state.savedPlannedGaiaWinNeedsNavi = plannedGaiaWinNeedsNavi;
        state.savedWaitUntilMs = waitUntilMs;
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
        plannedCeilingLoopRate = 0;
        plannedConsumeStock = true;
        plannedGaiaWinNeedsNavi = false;
        waitUntilMs = 0L;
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
        return new CashoutResult(total, games, credit, tray);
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
        if (amount > 0) {
            state.payOut += amount;
        }
    }

    @Override
    public synchronized void addMedals(long amount) {
        if (amount <= 0) return;
        long creditSpace = Math.max(0L, GodSpec.MAX_CREDIT - state.coin);
        long toCredit = Math.min(amount, creditSpace);
        state.coin += toCredit;
        long remainder = amount - toCredit;
        if (remainder > 0) {
            state.tray += remainder;
        }
    }

    @Override
    public synchronized void addPayInStat(long amount) {
        if (amount > 0) {
            stats.totalPayIn += amount;
        }
    }

    @Override
    public synchronized boolean canAcceptMedals() {
        return status == SlotStatus.IDLE || status == SlotStatus.WAITING;
    }

    @Override
    public synchronized void nextSetting() {
        settingId = (settingId % GodSpec.maxSetting()) + 1;
    }

    @Override
    public synchronized int setSettingId(int settingId) {
        this.settingId = GodSpec.clampSetting(settingId);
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
        RandomGenerator rng = ThreadLocalRandom.current();
        state.coin = 0;
        state.tray = 0;
        state.payOut = 0;
        state.gameCount = 0;
        state.gamesSinceLastGg = 0;
        state.ceilingTargetGames = GodSpec.drawResetCeiling(rng);
        state.phase = GodState.Phase.NORMAL;
        state.mode = GodMode.LOW_A;
        state.backMode = GodSpec.BackMode.BACK_NORMAL;
        state.gaiaMode = GodSpec.GaiaMode.GAIA_LOW;
        state.stage = GodStage.APOLLO;
        state.gaiaBellCount = 0;
        state.gaiaBellQuota = GodSpec.drawGaiaQuota(rng, state.gaiaMode);
        state.gaiaRemainingGames = 0;
        state.prequelRemainingGames = 0;
        state.prequelToZZone = false;
        state.prequelLoopRate = 0;
        state.prequelStockBonus = 0;
        state.ggRemainingGames = 0;
        state.ggStockCount = 0;
        state.ggLoopRate = 0;
        state.ggSetCount = 0;
        state.ggTotalCoins = 0;
        state.zeusMode = false;
        state.ggStockAddedThisSet = false;
        state.gZoneRemaining = 0;
        state.zZoneRemaining = 0;
        state.zZoneYellowStreak = 0;
        state.zZoneAnyYellow = false;
        state.zGameStockEarned = 0;
        state.sggRemaining = 0;
        state.sggSetCount = 0;
        state.sggContinueStocks = 0;
        state.sggRetryRemaining = 0;
        state.sggTargetGames = 0;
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
