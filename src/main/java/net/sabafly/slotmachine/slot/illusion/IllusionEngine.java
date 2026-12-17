// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.config.MessageService;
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

public class IllusionEngine implements SlotMachineEngine {

    /**
     * 6th-gen Illusion payout caps (2-bet bonus mode, 14 coins payout per game):
     * BB = 21G x 14 = 294 payout (net +252 coins),
     * RB = 8G x 14 = 112 payout (net +96 coins).
     */
    public static final int BIG_BONUS_MAX_COINS = 294;
    public static final int REGULAR_BONUS_MAX_COINS = 112;
    public static final long MAX_CREDIT = 50L;
    public static final long WAIT_MILLIS = 4100L;
    public static final double REEL_RPM = 80.0;
    private static final long MAX_REEL_DELTA_MS = 200L;

    private final Key typeId;
    private final IllusionVariant variant;
    private final WheelSet wheelSet;
    private final SettingSet settingSet;
    private final Reel[] reels;
    private final IllusionRamData ram;
    private final SlotStats stats;
    private final @Nullable MessageService messages;

    private int settingId;
    private SlotStatus status = SlotStatus.IDLE;
    private boolean debug = false;
    private @Nullable SpinOutcome spinOutcome = null;
    private int activeSpinBet = 3;
    private @Nullable ReelPosition boundTargetReel = null;
    private long lastSpinStartMs = 0L;
    private long lastReelUpdateMs = 0L;
    private StartEffect lastStartEffect = StartEffect.NORMAL;
    private boolean earlyAnnouncedThisSpin = false;
    private @Nullable PayLine highlightLine = null;
    private @Nullable Flag highlightFlag = null;

    private boolean seated = false;
    private boolean prevInputForward = false;
    private boolean prevInputBackward = false;
    private boolean prevInputLeft = false;
    private boolean prevInputRight = false;
    private boolean prevInputJump = false;

    public IllusionEngine(WheelSet wheelSet, SettingSet settingSet, int settingId) {
        this(IllusionMachineType.ID, wheelSet, settingSet, settingId, new IllusionRamData(), new SlotStats());
    }

    public IllusionEngine(IllusionVariant variant, int settingId) {
        this(variant, settingId, new IllusionRamData(), new SlotStats());
    }

    public IllusionEngine(IllusionVariant variant, int settingId, IllusionRamData ram, SlotStats stats) {
        this(variant, settingId, ram, stats, null);
    }

    public IllusionEngine(
            IllusionVariant variant,
            int settingId,
            IllusionRamData ram,
            SlotStats stats,
            @Nullable MessageService messages
    ) {
        this(variant.typeId(), variant, variant.wheelSet(), variant.settingSet(), settingId, ram, stats, messages);
    }

    public IllusionEngine(
            Key typeId,
            WheelSet wheelSet,
            SettingSet settingSet,
            int settingId,
            IllusionRamData ram,
            SlotStats stats
    ) {
        this(typeId, IllusionVariant.fromTypeId(typeId), wheelSet, settingSet, settingId, ram, stats, null);
    }

    private IllusionEngine(
            Key typeId,
            IllusionVariant variant,
            WheelSet wheelSet,
            SettingSet settingSet,
            int settingId,
            IllusionRamData ram,
            SlotStats stats,
            @Nullable MessageService messages
    ) {
        this.typeId = typeId;
        this.variant = variant;
        this.wheelSet = wheelSet;
        this.settingSet = settingSet;
        this.settingId = Math.max(1, Math.min(settingSet.size(), settingId));
        this.ram = ram;
        this.stats = stats;
        this.messages = messages;
        this.activeSpinBet = (ram.lastBet >= 1 && ram.lastBet <= 3) ? ram.lastBet : 3;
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

    public IllusionVariant getVariant() {
        return variant;
    }

    private int bgmBarDelayTicks() {
        return 0;
    }

    public synchronized IllusionPremiumEffect getActivePremiumEffect() {
        return ram.premiumEffect != null ? ram.premiumEffect : IllusionPremiumEffect.NONE;
    }

    @Override
    public void onLoad(MachineContext context) {
        if (isBonusNow()) {
            SlotSound bgm = variant.bonusBgmSound(ram.bonusFlag, getActivePremiumEffect(), ram.bonusChainSpecial);
            context.startBgmLoop(bgm, bgmBarDelayTicks(), this::isBonusNow, variant.bonusEndSound());
        }
    }

    @Override
    public synchronized boolean needsHighFrameRate() {
        if (status.isPlaying() && !areAllReelsStopped()) {
            return true;
        }
        long nowMs = System.currentTimeMillis();
        for (Reel reel : reels) {
            if (reel.isBounding(nowMs)) {
                return true;
            }
        }
        return false;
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
        IllusionScreenRenderer.ButtonAction action = IllusionScreenRenderer.hitTest(px, py);
        return action == IllusionScreenRenderer.ButtonAction.LEND_COINS
                || action == IllusionScreenRenderer.ButtonAction.CASHOUT
                || action == IllusionScreenRenderer.ButtonAction.WITHDRAW_MEDAL
                || action == IllusionScreenRenderer.ButtonAction.BET_1
                || action == IllusionScreenRenderer.ButtonAction.MAX_BET;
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
            if (getStatus().isPlaying()) {
                acted |= handleSequentialStop(nowMs, context);
            } else if (getStatus() == SlotStatus.IDLE) {
                acted |= handleBetMax(context);
            }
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
        String hintText = messages != null ? messages.getRaw("overlay.illusion-controls") : "Space:MAX BET/Stop  W:Lever  A/S/D:Stop  Shift:Leave";
        Component hint = Component.text(hintText, NamedTextColor.GRAY);
        return List.of(new OverlayLine("hud", 0.0, -0.45, 0.04, 0.16f, 0x880F172A, true, hint));
    }

    @Override
    public void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context) {
        if (isAttack) return;

        IllusionScreenRenderer.ButtonAction action = IllusionScreenRenderer.hitTest(px, py);
        if (action == null) return;

        boolean acted = switch (action) {
            case STOP_LEFT -> handleStop(ReelPosition.LEFT, nowMs, context);
            case STOP_CENTER -> handleStop(ReelPosition.CENTER, nowMs, context);
            case STOP_RIGHT -> handleStop(ReelPosition.RIGHT, nowMs, context);
            case START_LEVER -> handleStartLever(nowMs, context);
            case BET_1 -> handleBetOne(context);
            case MAX_BET -> handleBetMax(context);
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

    public synchronized int getMaxBet() {
        return isBonusNow() ? 2 : 3;
    }

    public synchronized int getCurrentBet() {
        return ram.currentBet;
    }

    public synchronized int getActiveSpinBet() {
        return activeSpinBet;
    }

    public synchronized int getDisplayBet() {
        return status == SlotStatus.PLAYING ? activeSpinBet : ram.currentBet;
    }

    public synchronized boolean isReplayLit() {
        return ram.replay;
    }

    public synchronized BetResult betOne() {
        if (status == SlotStatus.PLAYING || status == SlotStatus.WAITING || status == SlotStatus.MAINTENANCE || ram.payOut > 0 || ram.replay) {
            return BetResult.BUSY;
        }
        int maxBet = getMaxBet();
        if (ram.currentBet >= maxBet) {
            return BetResult.ALREADY_MAX;
        }
        if ((ram.coin + ram.tray) < 1) {
            return BetResult.INSUFFICIENT_COINS;
        }
        refillCreditIfNeeded(1);
        ram.coin -= 1;
        ram.currentBet += 1;
        return BetResult.ACCEPTED;
    }

    public synchronized BetResult betMax() {
        if (status == SlotStatus.PLAYING || status == SlotStatus.WAITING || status == SlotStatus.MAINTENANCE || ram.payOut > 0 || ram.replay) {
            return BetResult.BUSY;
        }
        int maxBet = getMaxBet();
        if (ram.currentBet >= maxBet) {
            return BetResult.ALREADY_MAX;
        }
        long available = ram.coin + ram.tray;
        if (available <= 0) {
            return BetResult.INSUFFICIENT_COINS;
        }
        int toBet = (int) Math.min(maxBet - ram.currentBet, available);
        refillCreditIfNeeded(toBet);
        ram.coin -= toBet;
        ram.currentBet += toBet;
        return BetResult.ACCEPTED;
    }

    private void refillCreditIfNeeded(int needed) {
        if (ram.coin < needed && ram.tray > 0) {
            long transfer = Math.min(ram.tray, MAX_CREDIT - ram.coin);
            ram.tray -= transfer;
            ram.coin += transfer;
        }
    }

    private boolean handleBetOne(MachineContext context) {
        BetResult result = betOne();
        if (result == BetResult.ACCEPTED) {
            context.playPlayerSound(Key.key("ui.button.click"), 0.8f, 1.4f);
            return true;
        }
        if (result == BetResult.INSUFFICIENT_COINS) {
            context.playPlayerSound(Key.key("block.note_block.didgeridoo"), 1f, 1f);
        }
        return false;
    }

    private boolean handleBetMax(MachineContext context) {
        BetResult result = betMax();
        if (result == BetResult.ACCEPTED) {
            context.playPlayerSound(Key.key("ui.button.click"), 0.8f, 1.5f);
            return true;
        }
        if (result == BetResult.INSUFFICIENT_COINS) {
            context.playPlayerSound(Key.key("block.note_block.didgeridoo"), 1f, 1f);
        }
        return false;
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
        if (result == StartResult.INSUFFICIENT_COINS || result == StartResult.NO_BET) {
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

    private static @Nullable SlotSound soundForPremium(IllusionPremiumEffect premium) {
        return switch (premium) {
            case MY_TORAPPI -> SlotSound.MY_ILLUSION_TORAPPI;
            case MY_RAINBOW, MY_COLOR_GREEN, MY_COLOR_BLUE, MY_COLOR_RED, MY_STEP_UP -> SlotSound.MY_ILLUSION_PREMIUM;
            case FUNKY_GAKO_MACHINEGUN -> SlotSound.FUNKY_GAKO_MACHINEGUN;
            case FUNKY_ELEKI -> SlotSound.FUNKY_ELEKI;
            case FUNKY_DRIFT -> SlotSound.FUNKY_DRIFT;
            case FUNKY_SEVEN_SEG -> SlotSound.FUNKY_SEVEN_SEG;
            case FUNKY_TENPAI_LETS_GO -> SlotSound.FUNKY_TENPAI_LETS_GO;
            case FUNKY_MAROKICHI -> SlotSound.FUNKY_GAKO_MACHINEGUN;
            case NONE -> null;
        };
    }

    private void playStartSound(MachineContext context) {
        switch (getLastStartEffect()) {
            case SILENT -> {
                // Silent start cue
            }
            case DELAYED -> context.playSound(SlotSound.START, 4, null);
            case NORMAL -> context.playSound(SlotSound.START);
        }
        if (earlyAnnouncedThisSpin) {
            IllusionPremiumEffect premium = getActivePremiumEffect();
            SlotSound premiumSound = soundForPremium(premium);
            if (premiumSound != null) {
                context.playSound(premiumSound);
            } else if (variant == IllusionVariant.FUNKY_ILLUSION_2) {
                context.playSound(SlotSound.BONUS_ANNOUNCE);
            }
        }
    }

    private boolean handleStop(ReelPosition pos, long nowMs, MachineContext context) {
        if (!getStatus().isPlaying() || !getReel(pos).isRunning()) return false;
        advanceReels(nowMs);
        IllusionPremiumEffect activePremium = getActivePremiumEffect();
        boolean driftStop = variant == IllusionVariant.FUNKY_ILLUSION_2
                && activePremium == IllusionPremiumEffect.FUNKY_DRIFT
                && (ram.bonusAnnounced || (spinOutcome != null && spinOutcome.flag().isBonus()));
        context.playSound(driftStop ? SlotSound.FUNKY_DRIFT : SlotSound.CLICK_CHORD);
        StopResult result = stopReel(pos, nowMs);
        if (!result.allStopped()) {
            if (result.bonusTenpai()) {
                if (variant == IllusionVariant.FUNKY_ILLUSION_2
                        && getActivePremiumEffect() == IllusionPremiumEffect.FUNKY_TENPAI_LETS_GO) {
                    context.playSound(SlotSound.FUNKY_TENPAI_LETS_GO);
                } else {
                    context.playSound(SlotSound.TENPAI);
                }
            }
            return true;
        }

        if (result.bonusAnnouncedNow()) {
            SlotSound premiumSound = soundForPremium(getActivePremiumEffect());
            if (premiumSound != null) {
                context.playSound(premiumSound);
            } else if (variant.lateAnnounceSoundPercent() >= 100
                    || ThreadLocalRandom.current().nextInt(100) < variant.lateAnnounceSoundPercent()) {
                context.playSound(SlotSound.BONUS_ANNOUNCE);
            }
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
            SlotSound bgm = variant.bonusBgmSound(result.matchedFlag(), getActivePremiumEffect(), ram.bonusChainSpecial);
            if (result.matchedFlag() == Flag.F_BB) {
                context.playSound(variant.bigWinSound(), 0, () ->
                        context.startBgmLoop(bgm, bgmBarDelayTicks(), this::isBonusNow, variant.bonusEndSound()));
            } else {
                context.startBgmLoop(bgm, bgmBarDelayTicks(), this::isBonusNow, variant.bonusEndSound());
            }
        }
        return true;
    }

    private void syncTransientStateToRam() {
        ram.lastBet = activeSpinBet;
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
            int limit = ram.bonusFlag.isBigBonus() ? variant.bigBonusMaxCoins() : variant.regularBonusMaxCoins();
            if (ram.bonusCoinCount >= limit) {
                ram.bonusFlag = null;
                ram.bonusCoinCount = 0;
                ram.bonusAnnounced = false;
                ram.premiumEffect = IllusionPremiumEffect.NONE;
                ram.bonusChainSpecial = false;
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
        int minRequiredBet = isBonusNow() ? 2 : 1;
        if (!ram.replay && ram.currentBet < minRequiredBet) {
            return StartResult.NO_BET;
        }
        if (lastSpinStartMs > 0 && (nowMs - lastSpinStartMs) < WAIT_MILLIS) {
            status = SlotStatus.WAITING;
            return StartResult.WAITING;
        }
        return beginSpin(rng, nowMs);
    }

    public synchronized StartResult processWaitTick(RandomGenerator rng, long nowMs) {
        if (status != SlotStatus.WAITING) {
            return StartResult.BUSY;
        }
        if (lastSpinStartMs > 0 && (nowMs - lastSpinStartMs) < WAIT_MILLIS) {
            return StartResult.WAITING;
        }
        int minRequiredBet = isBonusNow() ? 2 : 1;
        if (!ram.replay && ram.currentBet < minRequiredBet) {
            status = SlotStatus.IDLE;
            return StartResult.NO_BET;
        }
        return beginSpin(rng, nowMs);
    }

    private StartResult beginSpin(RandomGenerator rng, long nowMs) {
        int maxBet = getMaxBet();
        int bet;
        if (ram.replay) {
            bet = ram.currentBet > 0 ? Math.min(ram.currentBet, maxBet) : maxBet;
            ram.currentBet = 0;
        } else {
            bet = Math.min(ram.currentBet, maxBet);
            int excess = ram.currentBet - bet;
            if (excess > 0) {
                ram.coin += excess;
            }
            ram.currentBet = 0;
        }
        this.activeSpinBet = Math.max(1, bet);
        ram.lastBet = this.activeSpinBet;
        this.highlightLine = null;
        this.highlightFlag = null;
        this.boundTargetReel = null;
        ram.gameCount++;
        stats.totalGameCount++;
        if (!isBonusNow()) {
            ram.gamesSinceLastBonus++;
        }
        ram.replay = false;
        this.lastSpinStartMs = nowMs;
        this.earlyAnnouncedThisSpin = false;

        boolean bonusHeld = ram.estOutcome != null && ram.estOutcome.flag().isBonus();
        boolean newlyEstablishedBonus = false;
        StartEffect effect = StartEffect.NORMAL;
        if (!bonusHeld) {
            if (isBonusNow()) {
                ram.estOutcome = Flag.generate(rng, Setting.BONUS);
            } else if (activeSpinBet >= 3 || Math.floorMod(rng.nextInt(3), 3) < activeSpinBet) {
                ram.estOutcome = Flag.generate(rng, settingSet.get(settingId));
            } else {
                ram.estOutcome = null;
            }
            if (ram.estOutcome != null && ram.estOutcome.flag().isBonus()) {
                newlyEstablishedBonus = true;
                ram.premiumEffect = ram.estOutcome.flag().isBigBonus()
                        ? variant.rollPremiumForBig(rng)
                        : IllusionPremiumEffect.NONE;
                int effectRoll = Math.floorMod(rng.nextInt(10), 10);
                if (effectRoll == 0) {
                    effect = StartEffect.SILENT;
                } else if (effectRoll <= 2) {
                    effect = StartEffect.DELAYED;
                }
                if (!ram.bonusAnnounced && ram.estOutcome.earlyAnnounce()) {
                    ram.bonusAnnounced = true;
                    this.earlyAnnouncedThisSpin = true;
                    ram.estOutcome = ram.estOutcome.withoutCherry();
                }
            }
            this.spinOutcome = ram.estOutcome;
        } else {
            // A bonus flag is already held (MAGIC! CHANCE); draw small roles scaled by bet count
            // so 1-bet alignment encounters fewer small roles, matching real Illusion.
            SpinOutcome drawn = (activeSpinBet >= 3 || Math.floorMod(rng.nextInt(3), 3) < activeSpinBet)
                    ? Flag.generate(rng, settingSet.get(settingId))
                    : null;
            this.spinOutcome = (drawn != null && !drawn.flag().isBonus()) ? drawn : ram.estOutcome;
        }

        if (newlyEstablishedBonus && Math.floorMod(rng.nextInt(4), 4) == 0) {
            ReelPosition[] positions = ReelPosition.values();
            this.boundTargetReel = positions[Math.floorMod(rng.nextInt(positions.length), positions.length)];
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
        return stopReel(pos, System.currentTimeMillis());
    }

    public synchronized StopResult stopReel(@NotNull ReelPosition pos, long nowMs) {
        Reel target = getReel(pos);
        if (!status.isPlaying() || !target.isRunning()) {
            return StopResult.IGNORED;
        }
        SpinOutcome activeOutcome = this.spinOutcome != null ? this.spinOutcome : ram.estOutcome;
        int stepCount = calculateStepCount(activeOutcome, pos);
        target.stop(stepCount);

        boolean boundStopped = false;
        if (boundTargetReel == pos) {
            target.triggerBound(nowMs);
            boundTargetReel = null;
            boundStopped = true;
        }

        if (!areAllReelsStopped()) {
            boolean tenpai = stoppedReelCount() == 2 && isBonusTenpai();
            return new StopResult(true, false, null, false, false, false, tenpai, boundStopped);
        }

        this.highlightLine = null;
        this.highlightFlag = null;
        this.status = SlotStatus.IDLE;
        this.spinOutcome = null;
        this.boundTargetReel = null;

        Flag matchedFlag = findMatchedFlag();
        SpinOutcome heldOutcome = ram.estOutcome;
        boolean bonusAnnouncedNow = false;

        if (!ram.bonusAnnounced && heldOutcome != null && heldOutcome.flag().isBonus()) {
            ram.bonusAnnounced = true;
            ram.estOutcome = heldOutcome.withoutCherry();
            bonusAnnouncedNow = true;
        }

        if (matchedFlag == null) {
            stats.recordSlumpPoint(stats.totalGameCount, getNetProfitMedals(), false);
            return new StopResult(true, true, null, bonusAnnouncedNow, false, true, false, boundStopped);
        }

        if (matchedFlag == Flag.F_REPLAY) {
            ram.replay = true;
            ram.currentBet = activeSpinBet;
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
            ram.bonusChainSpecial = ram.hasBonusHistory && ram.gamesSinceLastBonus > 0 && ram.gamesSinceLastBonus <= 100;
            ram.hasBonusHistory = true;
            ram.gamesSinceLastBonus = 0;
            stats.totalBonusPayOut += matchedFlag.getCoin();
            bonusStarted = true;
        }
        stats.recordSlumpPoint(stats.totalGameCount, getNetProfitMedals(), bonusStarted);
        return new StopResult(true, true, matchedFlag, bonusAnnouncedNow, bonusStarted, false, false, boundStopped);
    }

    private List<PayLine> activePayLines() {
        return PayLine.activeLinesForBet(activeSpinBet);
    }

    private boolean isBonusTenpai() {
        if (!ram.bonusAnnounced && (ram.estOutcome == null || !ram.estOutcome.flag().isBonus())) {
            return false;
        }
        for (PayLine line : activePayLines()) {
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
        if (!ram.replay && ram.currentBet > 0) {
            ram.coin += ram.currentBet;
            ram.currentBet = 0;
        }
        ram.bonusFlag = null;
        endPlay();
    }

    @Override
    public synchronized @Nullable CashoutResult tryCashOut() {
        if ((status != SlotStatus.IDLE && status != SlotStatus.WAITING) || ram.payOut > 0) {
            return null;
        }
        if (!ram.replay && ram.currentBet > 0) {
            ram.coin += ram.currentBet;
            ram.currentBet = 0;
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
        this.boundTargetReel = null;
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
        ram.currentBet = 0;
        ram.lastBet = 3;
        ram.premiumEffect = IllusionPremiumEffect.NONE;
        ram.gamesSinceLastBonus = 0;
        ram.bonusChainSpecial = false;
        ram.hasBonusHistory = false;
        this.activeSpinBet = 3;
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

    public synchronized IllusionRamData getRamSnapshot() {
        return ram.copy();
    }

    @Override
    public synchronized SlotStats getStatsSnapshot() {
        return stats.copy();
    }

    @Override
    public synchronized long getStatsFingerprint() {
        return stats.visualFingerprint();
    }

    @Override
    public boolean supportsRenderFingerprint() {
        return true;
    }

    @Override
    public synchronized long computeRenderFingerprint(long tick, long nowMs, int lastClickX, int lastClickY) {
        long h = 0x9E3779B97F4A7C15L;
        h = mixFp(h, variant.ordinal());
        h = mixFp(h, status.ordinal());
        h = mixFp(h, getDisplayBet());
        h = mixFp(h, getMaxBet());
        h = mixFp(h, ram.currentBet);
        h = mixFp(h, ram.coin);
        h = mixFp(h, ram.tray);
        h = mixFp(h, ram.payOut);
        h = mixFp(h, ram.bonusCoinCount);
        h = mixFp(h, ram.bonusFlag != null ? ram.bonusFlag.ordinal() + 1 : 0);
        h = mixFp(h, ram.bonusAnnounced ? 1L : 0L);
        h = mixFp(h, ram.replay ? 1L : 0L);
        IllusionPremiumEffect premium = ram.premiumEffect != null ? ram.premiumEffect : IllusionPremiumEffect.NONE;
        h = mixFp(h, premium.ordinal());

        // Time-based lamp & blink parities
        if (ram.replay) {
            h = mixFp(h, (tick / 4L) & 1L);
        }
        if (ram.bonusAnnounced) {
            if (variant == IllusionVariant.MY_ILLUSION_V) {
                if (premium == IllusionPremiumEffect.MY_RAINBOW) {
                    h = mixFp(h, (tick / 3L) % 5L);
                } else if (premium == IllusionPremiumEffect.MY_STEP_UP) {
                    h = mixFp(h, (tick / 6L) % 3L);
                }
            } else if (variant == IllusionVariant.FUNKY_ILLUSION_2) {
                h = mixFp(h, (tick / 2L) & 1L);
            }
        }

        boolean highlightActive = highlightFlag != null && highlightLine != null;
        h = mixFp(h, highlightFlag != null ? highlightFlag.ordinal() + 1 : 0);
        h = mixFp(h, highlightLine != null ? highlightLine.ordinal() + 1 : 0);
        if (highlightActive && status != SlotStatus.WAITING) {
            h = mixFp(h, (tick / 5L) & 1L);
        }

        for (Reel reel : reels) {
            boolean running = reel.isRunning();
            int pixelOffset = running
                    ? Math.min(IllusionScreenRenderer.REEL_STRIDE - 1,
                            Math.max(0, (int) Math.round(reel.getFraction() * IllusionScreenRenderer.REEL_STRIDE)))
                    : reel.getBoundPixelOffset(nowMs);
            h = mixFp(h, running ? 1L : 0L);
            h = mixFp(h, reel.getCount());
            h = mixFp(h, pixelOffset);
        }

        h = mixFp(h, debug ? 1L : 0L);
        if (debug) {
            h = mixFp(h, tick);
            h = mixFp(h, lastClickX);
            h = mixFp(h, lastClickY);
            h = mixFp(h, ram.gameCount);
            h = mixFp(h, ram.estOutcome != null ? ram.estOutcome.flag().ordinal() + 1 : 0);
        }
        return h;
    }

    private static long mixFp(long h, long value) {
        h ^= value + 0x9E3779B97F4A7C15L + (h << 6) + (h >>> 2);
        return h;
    }

    @Override
    public synchronized long getGamesSinceLastBonus() {
        return ram.gamesSinceLastBonus;
    }

    private long currentHeldMedals() {
        long activeBet = ram.replay ? 0L : ram.currentBet;
        return ram.coin + ram.tray + ram.payOut + activeBet;
    }

    @Override
    public synchronized long getNetProfitMedals() {
        return (stats.totalPayOut + currentHeldMedals()) - stats.totalPayIn - stats.baselineMedals;
    }

    @Override
    public synchronized boolean isBonusActiveForChart() {
        return isBonusNow();
    }

    @Override
    public synchronized void resetStats() {
        stats.reset(currentHeldMedals());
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

    public synchronized @Nullable Flag findMatchedFlag() {
        return findMatchedFlag(0, 0, 0);
    }

    private @Nullable Flag findMatchedFlag(int leftShift, int centerShift, int rightShift) {
        for (PayLine line : activePayLines()) {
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
        for (PayLine line : activePayLines()) {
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

    private boolean windowContains(WheelPattern[] window, int shift, WheelPattern target) {
        return window[shift] == target || window[shift + 1] == target || window[shift + 2] == target;
    }

    private boolean activeLeftHasCherry(Reel leftReel, int shift, List<PayLine> activeLines) {
        for (PayLine line : activeLines) {
            if (leftReel.getPattern(line.get(ReelPosition.LEFT) + shift) == WheelPattern.CHERRY) {
                return true;
            }
        }
        return false;
    }

    private boolean canAlignFlagOnLine(PayLine line, Flag flag, ReelPosition pos, int shift) {
        Reel wheel = getReel(pos);
        List<WheelPattern> required = flag.getWheelPatterns();
        if (wheel.getPattern(line.get(pos) + shift) != required.get(pos.getIndex())) {
            return false;
        }
        for (ReelPosition other : ReelPosition.values()) {
            if (other == pos) continue;
            Reel otherReel = getReel(other);
            if (otherReel.isStopped() && otherReel.getPattern(line.get(other)) != required.get(other.getIndex())) {
                return false;
            }
        }
        return true;
    }

    private boolean isSafeForCherry(ReelPosition pos, int shift) {
        if (stoppedReelCount() < 2) {
            return true;
        }
        Flag matched = findFlagShifted(pos, shift);
        return matched == null || matched == Flag.F_CHERRY;
    }

    private int findLeftCherryRow() {
        Reel left = getReel(ReelPosition.LEFT);
        if (!left.isStopped()) {
            return -1;
        }
        for (int row : new int[]{0, 2, 1}) {
            if (left.getPattern(row) == WheelPattern.CHERRY) {
                return row;
            }
        }
        return -1;
    }

    private int calculateStepCount(@Nullable SpinOutcome outcome, ReelPosition pos) {
        Reel wheel = getReel(pos);
        WheelPattern[] window = wheel.getWindowPatterns();
        int maxSlip = Math.min(4, window.length - 3);
        List<PayLine> activeLines = activePayLines();
        int stopped = stoppedReelCount();

        if (outcome != null) {
            Flag flag = outcome.flag();
            if (outcome.isCherry()) {
                if (pos == ReelPosition.LEFT) {
                    for (int i = 0; i <= maxSlip; i++) {
                        if (activeLeftHasCherry(wheel, i, activeLines)) {
                            return i;
                        }
                    }
                } else if (flag.isBonus()) {
                    // Cherry + Bonus overlap: pull BAR or SEVEN to diagonal opposite of cherry on RIGHT,
                    // or anywhere in the window as a strong bonus omen.
                    if (pos == ReelPosition.RIGHT) {
                        int cherryRow = findLeftCherryRow();
                        if (cherryRow == 0 || cherryRow == 2) {
                            int oppRow = 2 - cherryRow;
                            for (int i = 0; i <= maxSlip; i++) {
                                WheelPattern p = wheel.getPattern(oppRow + i);
                                if ((p == WheelPattern.BAR || p == WheelPattern.SEVEN) && isSafeForCherry(pos, i)) {
                                    return i;
                                }
                            }
                        }
                    }
                    for (int i = 0; i <= maxSlip; i++) {
                        if ((windowContains(window, i, WheelPattern.BAR) || windowContains(window, i, WheelPattern.SEVEN))
                                && isSafeForCherry(pos, i)) {
                            return i;
                        }
                    }
                    for (int i = 0; i <= maxSlip; i++) {
                        if (isSafeForCherry(pos, i)) {
                            return i;
                        }
                    }
                } else {
                    // Standalone non-bonus cherry: kick BAR and SEVEN from RIGHT/CENTER to contrast with bonus overlap.
                    for (int i = 0; i <= maxSlip; i++) {
                        if (!windowContains(window, i, WheelPattern.BAR)
                                && !windowContains(window, i, WheelPattern.SEVEN)
                                && isSafeForCherry(pos, i)) {
                            return i;
                        }
                    }
                    for (int i = 0; i <= maxSlip; i++) {
                        if (isSafeForCherry(pos, i)) {
                            return i;
                        }
                    }
                }
            } else if (flag.getWheelPatterns().size() == 3) {
                for (int i = 0; i <= maxSlip; i++) {
                    if (pos == ReelPosition.LEFT && activeLeftHasCherry(wheel, i, activeLines)) {
                        continue;
                    }
                    if (stopped == 2) {
                        if (findFlagShifted(pos, i) == flag) {
                            return i;
                        }
                    } else {
                        for (PayLine line : activeLines) {
                            if (canAlignFlagOnLine(line, flag, pos, i)) {
                                return i;
                            }
                        }
                    }
                }

                // Bonus established (non-cherry) but exact 7-7-7 / 7-7-BAR missed within 4 frames:
                // favor BAR / SEVEN omen & reach-me patterns instead of kicking them away.
                if (flag.isBonus()) {
                    for (int i = 0; i <= maxSlip; i++) {
                        if (pos == ReelPosition.LEFT && activeLeftHasCherry(wheel, i, activeLines)) {
                            continue;
                        }
                        if (stopped == 2 && findFlagShifted(pos, i) != null) {
                            continue;
                        }
                        if (windowContains(window, i, WheelPattern.BAR) || windowContains(window, i, WheelPattern.SEVEN)) {
                            return i;
                        }
                    }
                }
            }
        }

        // Miss fallback (limit to max 4-frame slip: i in 0..4)
        if (stopped == 2) {
            for (int i = 0; i <= maxSlip; i++) {
                if (findFlagShifted(pos, i) != null) continue;
                if (pos == ReelPosition.LEFT) {
                    if (!windowContains(window, i, WheelPattern.CHERRY)) return i;
                } else if (!windowContains(window, i, WheelPattern.SEVEN) && !windowContains(window, i, WheelPattern.BAR)) {
                    return i;
                }
            }
            for (int i = 0; i <= maxSlip; i++) {
                if (findFlagShifted(pos, i) == null) return i;
            }
        } else {
            if (pos == ReelPosition.LEFT) {
                for (int i = 0; i <= maxSlip; i++) {
                    if (!windowContains(window, i, WheelPattern.CHERRY)) {
                        return i;
                    }
                }
            } else {
                // Prefer avoiding both SEVEN and BAR on misses so BAR appearances act as meaningful omens
                for (int i = 0; i <= maxSlip; i++) {
                    if (!windowContains(window, i, WheelPattern.SEVEN) && !windowContains(window, i, WheelPattern.BAR)) {
                        return i;
                    }
                }
                for (int i = 0; i <= maxSlip; i++) {
                    if (!windowContains(window, i, WheelPattern.SEVEN)) {
                        return i;
                    }
                }
            }
        }
        return 0;
    }

    public enum BetResult {
        ACCEPTED,
        ALREADY_MAX,
        INSUFFICIENT_COINS,
        BUSY
    }

    public enum StartResult {
        STARTED,
        WAITING,
        BUSY,
        INSUFFICIENT_COINS,
        NO_BET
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
            boolean bonusTenpai,
            boolean boundStopped
    ) {
        public static final StopResult IGNORED = new StopResult(false, false, null, false, false, false, false, false);
    }
}
