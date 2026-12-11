package net.sabafly.slotmachine.slot.pachinko;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.SlotMachineEngine;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.random.RandomGenerator;

public class PachinkoEngine implements SlotMachineEngine {
    private static final int LAUNCH_INTERVAL_TICKS = 9; // ~133 balls/min at 20 TPS
    private static final int SPIN_TICKS = 22;
    private static final int PSEUDO_NEXT_TICKS = 16;
    private static final int REACH_PREVIEW_TICKS = 26;
    private static final int SP_REACH_TICKS = 28;
    private static final int PUSH_CHANCE_TICKS = 50;
    private static final int JACKPOT_INTRO_TICKS = 28;
    private static final int JACKPOT_ROUND_TIMEOUT_TICKS = 160;
    private static final int JACKPOT_END_TICKS = 22;

    private final Key typeId;
    private final IntSupplier ballsPerMedalSupplier;
    private final PachinkoBallAnimator animator = new PachinkoBallAnimator();
    private final PachinkoState state;
    private final SlotStats stats;

    private int settingId;
    private boolean debug = false;
    private @Nullable DebugForce debugForce = null;
    private long lastLaunchTick = -LAUNCH_INTERVAL_TICKS;

    private boolean prevInputLeft = false;
    private boolean prevInputRight = false;
    private boolean prevInputJump = false;

    public enum DebugForce {
        JACKPOT_4R,
        JACKPOT_10R
    }

    public record RenderSnapshot(
            PachinkoState state,
            List<PachinkoBall> balls,
            boolean denchuOpen,
            boolean attackerOpen
    ) {
    }

    public PachinkoEngine(
            Key typeId,
            int settingId,
            PachinkoState state,
            SlotStats stats,
            IntSupplier ballsPerMedalSupplier
    ) {
        this.typeId = typeId;
        this.settingId = PachinkoSpec.clampSetting(settingId);
        this.state = state;
        this.stats = stats;
        this.ballsPerMedalSupplier = ballsPerMedalSupplier;
    }

    public int getBallsPerMedal() {
        return Math.max(1, ballsPerMedalSupplier.getAsInt());
    }

    @Override
    public Key typeId() {
        return typeId;
    }

    @Override
    public boolean supportsSeating() {
        return true;
    }

    @Override
    public boolean useCompactTray() {
        return true;
    }

    @Override
    public synchronized boolean isSeatedClickButton(int px, int py) {
        PachinkoScreenRenderer.ButtonAction action = PachinkoScreenRenderer.hitTest(px, py);
        if (action == null) {
            return false;
        }
        return switch (action) {
            case LEND_COINS, WITHDRAW_MEDAL, CASHOUT -> true;
            case PUSH_BUTTON -> state.phase == PachinkoState.Phase.PUSH_CHANCE;
        };
    }

    @Override
    public synchronized void onSeatChanged(boolean seated) {
        state.seated = seated;
        if (!seated) {
            state.shooting = false;
            prevInputLeft = false;
            prevInputRight = false;
            prevInputJump = false;
        }
    }

    @Override
    public synchronized void handleSeatInput(boolean left, boolean right, boolean jump, MachineContext context) {
        if (left && !prevInputLeft) {
            PachinkoState.ShootLane next = state.shootLane.stepLeft();
            if (next != state.shootLane) {
                state.shootLane = next;
                context.playPlayerSound(Key.key("ui.button.click"), 0.7f, lanePitch(next));
            }
        }
        if (right && !prevInputRight) {
            PachinkoState.ShootLane next = state.shootLane.stepRight();
            if (next != state.shootLane) {
                state.shootLane = next;
                context.playPlayerSound(Key.key("ui.button.click"), 0.7f, lanePitch(next));
            }
        }

        // Pressing Space during PUSH_CHANCE triggers immediate reveal
        if (jump && !prevInputJump && state.phase == PachinkoState.Phase.PUSH_CHANCE) {
            triggerPushReveal(context);
        }

        // Holding Space shoots balls; releasing Space stops shooting
        if (jump && (state.coin + state.tray) <= 0) {
            if (!prevInputJump) {
                context.playPlayerSound(Key.key("block.note_block.didgeridoo"), 0.9f, 1.0f);
            }
            state.shooting = false;
        } else {
            state.shooting = jump;
        }

        prevInputLeft = left;
        prevInputRight = right;
        prevInputJump = jump;
    }

    private static float lanePitch(PachinkoState.ShootLane lane) {
        return switch (lane) {
            case LEFT -> 0.85f;
            case CENTER -> 1.05f;
            case RIGHT -> 1.30f;
        };
    }

    @Override
    public synchronized List<OverlayLine> getOverlayLines(long tick) {
        List<OverlayLine> lines = new ArrayList<>(3);

        // 1. Top status banner (high-contrast crisp TextDisplay above the reels)
        Component headerText;
        int headerBg;
        boolean isJackpot = state.phase == PachinkoState.Phase.JACKPOT_INTRO
                || state.phase == PachinkoState.Phase.JACKPOT_ROUND
                || state.phase == PachinkoState.Phase.JACKPOT_END;
        if (isJackpot) {
            String title = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS ? "BIG 10R" : "BONUS 4R";
            headerText = Component.text("★ " + title + "  R" + state.jackpotCurrentRound + "/"
                    + state.jackpotTotalRounds + "  +" + state.jackpotTotalPayout + "玉 ★",
                    NamedTextColor.GOLD, TextDecoration.BOLD);
            headerBg = 0xAA7F1D1D;
        } else if (state.mode == PachinkoState.Mode.ST) {
            headerText = Component.text("★ 海ST 残り " + state.stRemaining + "回転  右打ち >> ★",
                    NamedTextColor.AQUA, TextDecoration.BOLD);
            headerBg = 0xAA064E3B;
        } else {
            headerText = Component.text("OCEAN MARINE  回転:" + state.gameCount,
                    NamedTextColor.WHITE, TextDecoration.BOLD);
            headerBg = 0x8806234F;
        }
        lines.add(new OverlayLine("header", -0.05, 0.44, 0.035, 0.24f, headerBg, true, headerText));

        // 2. Center staging callout (only visible during dramatic phases)
        Component calloutText = null;
        int calloutBg = 0xAA000000;
        float calloutScale = 0.30f;
        switch (state.phase) {
            case PSEUDO_NEXT -> {
                calloutText = Component.text("NEXT ×" + state.pseudoStep + "!",
                        NamedTextColor.GOLD, TextDecoration.BOLD);
                calloutBg = 0xCC9A3412;
            }
            case REACH_PREVIEW -> {
                if (state.previewType == PachinkoStaging.PreviewType.FISH_SCHOOL) {
                    calloutText = Component.text("★ 魚群到来!! ★", NamedTextColor.YELLOW, TextDecoration.BOLD);
                    calloutBg = 0xCC0369A1;
                } else {
                    calloutText = Component.text("泡リーチ!", NamedTextColor.AQUA, TextDecoration.BOLD);
                    calloutBg = 0xAA0E7490;
                }
            }
            case SP_REACH -> {
                calloutText = Component.text("マリンSPリーチ!!", NamedTextColor.GOLD, TextDecoration.BOLD);
                calloutBg = 0xCC7F1D1D;
            }
            case PUSH_CHANCE -> {
                NamedTextColor col = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.WHITE;
                calloutText = Component.text("▶ PUSH! [SPACE / クリック] ◀", col, TextDecoration.BOLD);
                calloutBg = 0xDDDC2626;
                calloutScale = 0.33f;
            }
            case JACKPOT_INTRO -> {
                calloutText = Component.text("★ 大当たり!! 右打ち >> ★", NamedTextColor.GOLD, TextDecoration.BOLD);
                calloutBg = 0xCCB45309;
                calloutScale = 0.33f;
            }
            case JACKPOT_ROUND -> {
                calloutText = Component.text("右打ち消化中 >> R" + state.jackpotCurrentRound
                        + "/" + state.jackpotTotalRounds, NamedTextColor.YELLOW, TextDecoration.BOLD);
                calloutBg = 0x997F1D1D;
                calloutScale = 0.25f;
            }
            default -> {
                // Keep center clean during IDLE/SPINNING
            }
        }
        lines.add(new OverlayLine("callout", -0.05, -0.08, 0.055, calloutScale, calloutBg, true, calloutText));

        // 3. Bottom HUD (ball counts, active shoot lane, concise control hint)
        String laneLabel = switch (state.shootLane) {
            case LEFT -> "◀ 左打ち";
            case CENTER -> "◆ 中打ち";
            case RIGHT -> "右打ち ▶";
        };
        NamedTextColor laneColor = switch (state.shootLane) {
            case LEFT -> NamedTextColor.AQUA;
            case CENTER -> NamedTextColor.YELLOW;
            case RIGHT -> NamedTextColor.RED;
        };
        Component hudLine1 = Component.text("玉:" + state.coin + " (下皿:" + state.tray + ")  ", NamedTextColor.GOLD)
                .append(Component.text(laneLabel, laneColor, TextDecoration.BOLD))
                .append(state.shooting
                        ? Component.text(" [発射中]", NamedTextColor.GREEN, TextDecoration.BOLD)
                        : Component.empty());
        Component hudLine2 = state.seated
                ? Component.text("[A/D]打ち分け [SPACE]発射 [SHIFT]離席", NamedTextColor.GRAY)
                : Component.text("台を右クリックで着席", NamedTextColor.GRAY);
        Component hudText = hudLine1.append(Component.newline()).append(hudLine2);
        lines.add(new OverlayLine("hud", -0.05, -0.43, 0.04, 0.19f, 0x990F172A, true, hudText));

        return lines;
    }

    @Override
    public synchronized SlotStatus getStatus() {
        if (state.phase != PachinkoState.Phase.IDLE || state.shooting || animator.activeBallCount() > 0) {
            return SlotStatus.PLAYING;
        }
        return SlotStatus.IDLE;
    }

    @Override
    public synchronized int getSettingId() {
        return settingId;
    }

    @Override
    public synchronized int setSettingId(int settingId) {
        this.settingId = PachinkoSpec.clampSetting(settingId);
        return this.settingId;
    }

    @Override
    public synchronized void nextSetting() {
        this.settingId++;
        if (this.settingId > PachinkoSpec.MAX_SETTING) {
            this.settingId = 1;
        }
    }

    @Override
    public int getMaxSetting() {
        return PachinkoSpec.MAX_SETTING;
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
    public synchronized SlotStats getStatsSnapshot() {
        return stats.copy();
    }

    @Override
    public synchronized void addPayout(long amount) {
        if (amount > 0) {
            state.payOut += amount;
        }
    }

    @Override
    public synchronized void addMedals(long medals) {
        if (medals > 0) {
            state.payOut += medals * getBallsPerMedal();
        }
    }

    @Override
    public synchronized boolean canAcceptMedals() {
        return true;
    }

    @Override
    public synchronized void addPayInStat(long amount) {
        if (amount > 0) {
            stats.totalPayIn += amount;
        }
    }

    @Override
    public synchronized @Nullable CashoutResult tryCashOut() {
        if (state.payOut > 0) {
            return null;
        }
        state.shooting = false;
        int active = animator.activeBallCount();
        if (active > 0) {
            animator.clearBalls();
            state.coin += active;
        }

        long rate = getBallsPerMedal();
        long totalBalls = state.coin + state.tray;
        long wholeMedals = totalBalls / rate;
        long ballsToDeduct = wholeMedals * rate;

        long trayDeducted = Math.min(state.tray, ballsToDeduct);
        long remainingToDeduct = ballsToDeduct - trayDeducted;
        long creditDeducted = Math.min(state.coin, remainingToDeduct);

        state.tray -= trayDeducted;
        state.coin -= creditDeducted;
        if (wholeMedals > 0) {
            stats.totalPayOut += wholeMedals;
        }
        return new CashoutResult(wholeMedals, creditDeducted, trayDeducted, state.gameCount);
    }

    @Override
    public synchronized void restoreCashedOutCoins(long creditAmount, long trayAmount) {
        long rate = getBallsPerMedal();
        long restoredBalls = Math.max(0L, creditAmount) + Math.max(0L, trayAmount);
        if (creditAmount > 0) {
            state.coin += creditAmount;
        }
        if (trayAmount > 0) {
            state.tray += trayAmount;
        }
        if (restoredBalls > 0) {
            stats.totalPayOut = Math.max(0L, stats.totalPayOut - (restoredBalls / rate));
        }
    }

    @Override
    public synchronized void cancelPlay() {
        state.shooting = false;
        animator.clearBalls();
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.pseudoStep = 1;
        state.pseudoTarget = 1;
        state.previewType = PachinkoStaging.PreviewType.NONE;
        state.hasPushChance = false;
        state.pushFlashTicks = 0;
        state.reelStopped = new boolean[]{true, true, true};
        state.jackpotTotalRounds = 0;
        state.jackpotCurrentRound = 0;
        state.jackpotRoundBalls = 0;
    }

    @Override
    public synchronized void resetRam() {
        animator.clearBalls();
        state.coin = 0;
        state.tray = 0;
        state.payOut = 0;
        state.gameCount = 0;
        state.shooting = false;
        state.shootLane = PachinkoState.ShootLane.LEFT;
        state.mode = PachinkoState.Mode.NORMAL;
        state.stRemaining = 0;
        state.hesoReserves.clear();
        state.denchuReserves.clear();
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.pseudoStep = 1;
        state.pseudoTarget = 1;
        state.previewType = PachinkoStaging.PreviewType.NONE;
        state.hasPushChance = false;
        state.pushFlashTicks = 0;
        state.displayDigits = new int[]{7, 7, 7};
        state.reelOffset = new double[]{6.0, 6.0, 6.0};
        state.reelStopped = new boolean[]{true, true, true};
        state.jackpotTotalRounds = 0;
        state.jackpotCurrentRound = 0;
        state.jackpotRoundBalls = 0;
        state.jackpotTotalPayout = 0;
    }

    @Override
    public synchronized @Nullable String getDebugFlagName() {
        return debugForce != null ? debugForce.name() : null;
    }

    @Override
    public synchronized void nextDebugFlag() {
        if (debugForce == null) {
            debugForce = DebugForce.JACKPOT_4R;
        } else if (debugForce == DebugForce.JACKPOT_4R) {
            debugForce = DebugForce.JACKPOT_10R;
        } else {
            debugForce = null;
        }
    }

    @Override
    public synchronized void onLoad(MachineContext context) {
        if (isRushOrJackpot()) {
            context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null);
        }
    }

    public synchronized boolean isRushOrJackpot() {
        return state.mode == PachinkoState.Mode.ST
                || state.phase == PachinkoState.Phase.JACKPOT_INTRO
                || state.phase == PachinkoState.Phase.JACKPOT_ROUND;
    }

    @Override
    public synchronized void tick(long tick, long nowMs, MachineContext context) {
        tickWithRandom(tick, ThreadLocalRandom.current(), context);
    }

    public synchronized void tickWithRandom(long tick, RandomGenerator rng, MachineContext context) {
        if (state.pushFlashTicks > 0) {
            state.pushFlashTicks--;
        }

        // 1. Payout balls smoothly
        if (state.payOut > 0) {
            long transfer = Math.min(state.payOut, 4L);
            state.payOut -= transfer;
            long toUpper = Math.min(transfer, Math.max(0L, PachinkoSpec.MAX_UPPER_TRAY - state.coin));
            state.coin += toUpper;
            state.tray += (transfer - toUpper);
            if (tick % 3 == 0) {
                context.playSound(SlotSound.PAYOUT_TICK);
            }
        }

        // 2. Launch scripted animated balls while shooting is held
        boolean denchuOpen = isDenchuOpen();
        boolean attackerOpen = isAttackerOpen();
        if (state.shooting && (tick - lastLaunchTick) >= LAUNCH_INTERVAL_TICKS) {
            if (consumeOneBall()) {
                if (animator.launchBall(state.shootLane, denchuOpen, attackerOpen, rng)) {
                    lastLaunchTick = tick;
                    context.playSound(SlotSound.PACHINKO_LAUNCH);
                } else {
                    state.coin++;
                }
            } else {
                state.shooting = false;
            }
        }

        // 3. Step scripted ball trajectories
        List<PachinkoBallAnimator.HitType> hits = animator.stepTick();
        for (PachinkoBallAnimator.HitType hit : hits) {
            handleBallHit(hit, rng, context);
        }

        // 4. Advance digital 3-row scroll & staging state machine
        advancePhase(rng, context);
    }

    @Override
    public synchronized void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context) {
        if (isAttack) return;

        PachinkoScreenRenderer.ButtonAction action = PachinkoScreenRenderer.hitTest(px, py);
        if (action == null) return;

        switch (action) {
            case PUSH_BUTTON -> {
                if (state.phase == PachinkoState.Phase.PUSH_CHANCE) {
                    triggerPushReveal(context);
                }
            }
            case LEND_COINS -> context.requestLend();
            case WITHDRAW_MEDAL -> context.requestWithdraw();
            case CASHOUT -> context.requestCashout();
        }
    }

    private void triggerPushReveal(MachineContext context) {
        state.pushFlashTicks = 8;
        context.playSound(SlotSound.PACHINKO_PUSH);
        finishSpin(context);
    }

    private boolean consumeOneBall() {
        if (state.coin <= 0 && state.tray > 0) {
            long refill = Math.min(state.tray, PachinkoSpec.MAX_UPPER_TRAY);
            state.tray -= refill;
            state.coin += refill;
        }
        if (state.coin <= 0) {
            return false;
        }
        state.coin--;
        return true;
    }

    private void handleBallHit(PachinkoBallAnimator.HitType hit, RandomGenerator rng, MachineContext context) {
        switch (hit) {
            case HESO -> {
                state.payOut += PachinkoSpec.HESO_PAYOUT;
                if (state.hesoReserves.size() < PachinkoSpec.MAX_RESERVES) {
                    PachinkoStaging.ReserveEntry entry = createReserveEntry(rng, state.mode == PachinkoState.Mode.ST);
                    state.hesoReserves.add(entry);
                    context.playSound(entry.color().isHot() ? SlotSound.PACHINKO_RESERVE_HOT : SlotSound.PACHINKO_POCKET);
                } else {
                    context.playSound(SlotSound.PACHINKO_POCKET);
                }
            }
            case DENCHU -> {
                state.payOut += PachinkoSpec.DENCHU_PAYOUT;
                if (state.denchuReserves.size() < PachinkoSpec.MAX_RESERVES) {
                    PachinkoStaging.ReserveEntry entry = createReserveEntry(rng, true);
                    state.denchuReserves.add(entry);
                    context.playSound(entry.color().isHot() ? SlotSound.PACHINKO_RESERVE_HOT : SlotSound.PACHINKO_POCKET);
                } else {
                    context.playSound(SlotSound.PACHINKO_POCKET);
                }
            }
            case ATTACKER -> {
                if (state.phase == PachinkoState.Phase.JACKPOT_ROUND) {
                    state.payOut += PachinkoSpec.ATTACKER_PAYOUT;
                    state.jackpotRoundBalls++;
                    state.jackpotTotalPayout += PachinkoSpec.ATTACKER_PAYOUT;
                    stats.totalBonusPayOut += PachinkoSpec.ATTACKER_PAYOUT;
                    context.playSound(SlotSound.PACHINKO_ATTACKER);
                    if (state.jackpotRoundBalls >= PachinkoSpec.ATTACKER_BALLS_PER_ROUND) {
                        advanceJackpotRound();
                    }
                }
            }
            case OUT -> {
                // Ball exited bottom out pocket
            }
        }
    }

    private PachinkoStaging.ReserveEntry createReserveEntry(RandomGenerator rng, boolean stMode) {
        if (debugForce != null) {
            int rounds = debugForce == DebugForce.JACKPOT_10R ? PachinkoSpec.BIG_ROUNDS : PachinkoSpec.SMALL_ROUNDS;
            debugForce = null;
            return PachinkoStaging.createForcedJackpot(rng, rounds, true);
        }
        return PachinkoStaging.createReserve(rng, settingId, stMode);
    }

    private void advancePhase(RandomGenerator rng, MachineContext context) {
        switch (state.phase) {
            case IDLE -> {
                if (!state.denchuReserves.isEmpty()) {
                    PachinkoStaging.ReserveEntry entry = state.denchuReserves.remove(0);
                    startDigitalSpin(entry, rng);
                } else if (!state.hesoReserves.isEmpty()) {
                    PachinkoStaging.ReserveEntry entry = state.hesoReserves.remove(0);
                    startDigitalSpin(entry, rng);
                }
            }
            case SPINNING -> {
                state.phaseTicks++;
                if (state.phaseTicks < 8) {
                    scrollColumn(0, 0.58);
                    scrollColumn(1, 0.72);
                    scrollColumn(2, 0.64);
                } else if (state.phaseTicks == 8) {
                    int stop0 = (state.pseudoStep < state.pseudoTarget)
                            ? nextOceanDigit(state.targetDigits[0], 1)
                            : state.targetDigits[0];
                    snapColumn(0, stop0);
                    scrollColumn(1, 0.72);
                    scrollColumn(2, 0.64);
                } else if (state.phaseTicks < 15) {
                    scrollColumn(1, 0.72);
                    scrollColumn(2, 0.64);
                } else if (state.phaseTicks == 15) {
                    if (state.pseudoStep < state.pseudoTarget) {
                        snapColumn(1, 7);
                        snapColumn(2, nextOceanDigit(state.displayDigits[0], 2));
                        state.pseudoStep++;
                        state.phase = PachinkoState.Phase.PSEUDO_NEXT;
                        state.phaseTicks = 0;
                        context.playSound(SlotSound.PACHINKO_PSEUDO_NEXT);
                        return;
                    }
                    snapColumn(2, state.targetDigits[2]);
                    if (state.currentSpinReach) {
                        if (state.previewType != PachinkoStaging.PreviewType.NONE) {
                            state.phase = PachinkoState.Phase.REACH_PREVIEW;
                            state.phaseTicks = 0;
                            context.playSound(state.previewType == PachinkoStaging.PreviewType.FISH_SCHOOL
                                    ? SlotSound.PACHINKO_FISH_SCHOOL
                                    : SlotSound.PACHINKO_REACH);
                        } else {
                            state.phase = PachinkoState.Phase.SP_REACH;
                            state.phaseTicks = 0;
                            context.playSound(SlotSound.PACHINKO_REACH);
                        }
                        return;
                    }
                } else if (state.phaseTicks < SPIN_TICKS) {
                    scrollColumn(1, 0.55);
                } else {
                    finishSpin(context);
                }
            }
            case PSEUDO_NEXT -> {
                state.phaseTicks++;
                if (state.phaseTicks >= PSEUDO_NEXT_TICKS) {
                    state.phase = PachinkoState.Phase.SPINNING;
                    state.phaseTicks = 0;
                    state.reelStopped = new boolean[]{false, false, false};
                }
            }
            case REACH_PREVIEW -> {
                state.phaseTicks++;
                scrollColumn(1, 0.28);
                if (state.phaseTicks >= REACH_PREVIEW_TICKS) {
                    state.phase = PachinkoState.Phase.SP_REACH;
                    state.phaseTicks = 0;
                }
            }
            case SP_REACH -> {
                state.phaseTicks++;
                scrollColumn(1, 0.16);
                if (state.phaseTicks >= SP_REACH_TICKS) {
                    if (state.hasPushChance) {
                        state.phase = PachinkoState.Phase.PUSH_CHANCE;
                        state.phaseTicks = 0;
                    } else {
                        finishSpin(context);
                    }
                }
            }
            case PUSH_CHANCE -> {
                state.phaseTicks++;
                scrollColumn(1, 0.36);
                if (state.phaseTicks >= PUSH_CHANCE_TICKS) {
                    state.pushFlashTicks = 6;
                    finishSpin(context);
                }
            }
            case JACKPOT_INTRO -> {
                state.phaseTicks++;
                if (state.phaseTicks >= JACKPOT_INTRO_TICKS) {
                    state.phase = PachinkoState.Phase.JACKPOT_ROUND;
                    state.phaseTicks = 0;
                    state.jackpotCurrentRound = 1;
                    state.jackpotRoundBalls = 0;
                }
            }
            case JACKPOT_ROUND -> {
                state.phaseTicks++;
                if (state.phaseTicks >= JACKPOT_ROUND_TIMEOUT_TICKS) {
                    advanceJackpotRound();
                }
            }
            case JACKPOT_END -> {
                state.phaseTicks++;
                if (state.phaseTicks >= JACKPOT_END_TICKS) {
                    if (state.jackpotEnterSt) {
                        state.mode = PachinkoState.Mode.ST;
                        state.stRemaining = PachinkoSpec.ST_SPINS;
                        context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null);
                    } else {
                        state.mode = PachinkoState.Mode.NORMAL;
                        state.stRemaining = 0;
                    }
                    state.phase = PachinkoState.Phase.IDLE;
                    state.phaseTicks = 0;
                    state.jackpotTotalRounds = 0;
                    state.jackpotCurrentRound = 0;
                    state.jackpotRoundBalls = 0;
                }
            }
        }
    }

    private void scrollColumn(int col, double speed) {
        state.reelStopped[col] = false;
        double next = (state.reelOffset[col] + speed) % 9.0;
        if (next < 0) next += 9.0;
        state.reelOffset[col] = next;
        state.displayDigits[col] = ((int) Math.floor(next) % 9) + 1;
    }

    private void snapColumn(int col, int digit) {
        int clamped = Math.max(1, Math.min(9, digit));
        state.reelStopped[col] = true;
        state.displayDigits[col] = clamped;
        state.reelOffset[col] = clamped - 1.0;
    }

    private static int nextOceanDigit(int current, int step) {
        int normalized = Math.max(1, Math.min(9, current));
        return ((normalized - 1 + step) % 9) + 1;
    }

    private void startDigitalSpin(PachinkoStaging.ReserveEntry entry, RandomGenerator rng) {
        state.gameCount++;
        stats.totalGameCount++;

        PachinkoStaging.ReserveEntry active = entry;
        if (debugForce != null) {
            int rounds = debugForce == DebugForce.JACKPOT_10R ? PachinkoSpec.BIG_ROUNDS : PachinkoSpec.SMALL_ROUNDS;
            debugForce = null;
            active = PachinkoStaging.createForcedJackpot(rng, rounds, true);
        }

        state.activeReserve = active;
        state.pseudoStep = 1;
        state.pseudoTarget = Math.max(1, Math.min(3, active.pseudoCount()));
        state.previewType = active.preview();
        state.hasPushChance = active.hasPushChance();

        state.currentSpinJackpot = active.jackpot();
        state.currentSpinReach = active.reach();
        state.currentSpinRounds = active.rounds();
        state.currentSpinEnterSt = active.enterSt();

        if (active.jackpot()) {
            int d;
            if (active.rounds() >= PachinkoSpec.BIG_ROUNDS) {
                d = 7;
            } else if (active.enterSt()) {
                int[] odds = {1, 3, 5, 9};
                d = odds[rng.nextInt(odds.length)];
            } else {
                int[] evens = {2, 4, 6, 8};
                d = evens[rng.nextInt(evens.length)];
            }
            state.targetDigits = new int[]{d, d, d};
        } else if (active.reach()) {
            int d = 1 + rng.nextInt(9);
            int miss = nextOceanDigit(d, 1 + rng.nextInt(8));
            state.targetDigits = new int[]{d, miss, d};
        } else {
            int d0 = 1 + rng.nextInt(9);
            int d2 = nextOceanDigit(d0, 1 + rng.nextInt(8));
            int d1 = 1 + rng.nextInt(9);
            state.targetDigits = new int[]{d0, d1, d2};
        }

        state.reelStopped = new boolean[]{false, false, false};
        state.phase = PachinkoState.Phase.SPINNING;
        state.phaseTicks = 0;
    }

    private void finishSpin(MachineContext context) {
        for (int i = 0; i < 3; i++) {
            snapColumn(i, state.targetDigits[i]);
        }
        state.activeReserve = null;
        state.hasPushChance = false;
        state.previewType = PachinkoStaging.PreviewType.NONE;

        if (state.currentSpinJackpot) {
            stats.totalBonusCount++;
            if (state.currentSpinRounds >= PachinkoSpec.BIG_ROUNDS) {
                stats.totalBigBonusCount++;
            }
            state.phase = PachinkoState.Phase.JACKPOT_INTRO;
            state.phaseTicks = 0;
            state.jackpotTotalRounds = state.currentSpinRounds;
            state.jackpotCurrentRound = 0;
            state.jackpotRoundBalls = 0;
            state.jackpotTotalPayout = 0;
            state.jackpotEnterSt = state.currentSpinEnterSt;
            context.playSound(SlotSound.PACHINKO_JACKPOT, 0, () ->
                    context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null));
            return;
        }

        if (state.mode == PachinkoState.Mode.ST) {
            state.stRemaining--;
            if (state.stRemaining <= 0) {
                state.stRemaining = 0;
                state.mode = PachinkoState.Mode.NORMAL;
            }
        }
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
    }

    private void advanceJackpotRound() {
        state.jackpotRoundBalls = 0;
        state.phaseTicks = 0;
        if (state.jackpotCurrentRound >= state.jackpotTotalRounds) {
            state.phase = PachinkoState.Phase.JACKPOT_END;
        } else {
            state.jackpotCurrentRound++;
        }
    }

    public synchronized boolean isDenchuOpen() {
        return state.mode == PachinkoState.Mode.ST
                && state.phase != PachinkoState.Phase.JACKPOT_INTRO
                && state.phase != PachinkoState.Phase.JACKPOT_ROUND;
    }

    public synchronized boolean isAttackerOpen() {
        return state.phase == PachinkoState.Phase.JACKPOT_ROUND;
    }

    public synchronized PachinkoState getStateSnapshot() {
        return state.copy();
    }

    public synchronized RenderSnapshot getRenderSnapshot() {
        List<PachinkoBall> copyBalls = new ArrayList<>(animator.activeBallCount());
        for (PachinkoBall b : animator.getBalls()) {
            copyBalls.add(new PachinkoBall(b.x, b.y, b.vx, b.vy));
        }
        return new RenderSnapshot(state.copy(), copyBalls, isDenchuOpen(), isAttackerOpen());
    }

    @Override
    public synchronized String serializeState() {
        return state.toStateJson();
    }

    @Override
    public synchronized MachineSnapshot snapshot() {
        long persistedCoin = state.coin + animator.activeBallCount();
        return new MachineSnapshot(
                settingId,
                persistedCoin,
                state.tray,
                state.payOut,
                state.gameCount,
                state.toStateJson(),
                stats.copy()
        );
    }
}
