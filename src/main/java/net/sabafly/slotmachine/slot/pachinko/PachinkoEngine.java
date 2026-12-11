package net.sabafly.slotmachine.slot.pachinko;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
import net.sabafly.slotmachine.slot.OverlayItem;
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
    private static final int LAUNCH_INTERVAL_TICKS = 9;

    private static final int SPIN_NORMAL_TICKS = 54;
    private static final int SPIN_ST_TICKS = 34;
    private static final int RESULT_DWELL_TICKS = 18;
    private static final int RESULT_DWELL_ST_TICKS = 10;
    private static final int BLACKOUT_TICKS = 46;          // ~2.3s silent freeze -> eyes -> 10R burst
    private static final int SKULL_COLLECT_TICKS = 34;
    private static final int EQUIP_ACQUIRE_TICKS = 48;
    private static final int EQUIP_ACQUIRE_ST_TICKS = 30;
    private static final int WITHER_SUMMON_TICKS = 44;
    private static final int WITHER_SUMMON_ST_TICKS = 22;
    private static final int BATTLE_CLASH_TICKS = 76;
    private static final int BATTLE_CLASH_ST_TICKS = 48;
    private static final int CUT_IN_TICKS = 22;            // ~1.1s dramatic full-width cut-in
    private static final int PUSH_CHANCE_TICKS = 70;
    private static final int BATTLE_FINISHER_TICKS = 52;
    private static final int BATTLE_FINISHER_ST_TICKS = 34;
    private static final int BATTLE_DEFEAT_MISS_TICKS = 34;
    private static final int BATTLE_DEFEAT_REVIVAL_TICKS = 38;
    private static final int REVIVAL_TICKS = 48;
    private static final int JACKPOT_INTRO_TICKS = 44;
    private static final int JACKPOT_ROUND_TIMEOUT_TICKS = 160;
    private static final int JACKPOT_END_TICKS = 32;

    private final Key typeId;
    private final IntSupplier ballsPerMedalSupplier;
    private final PachinkoBallAnimator animator = new PachinkoBallAnimator();
    private final PachinkoState state;
    private final SlotStats stats;

    private int settingId;
    private boolean debug = false;
    private @Nullable DebugForce debugForce = null;
    private long lastLaunchTick = -LAUNCH_INTERVAL_TICKS;
    private long lastLeftWarnSoundTick = -40;

    private boolean prevInputLeft = false;
    private boolean prevInputRight = false;
    private boolean prevInputJump = false;

    public enum DebugForce {
        JACKPOT_4R,
        JACKPOT_10R,
        TOTEM_REVIVAL,
        RULE_BREAK_10R,
        BLACKOUT_10R
    }

    public record RenderSnapshot(
            PachinkoState state,
            int settingId,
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

        if (jump && !prevInputJump && state.phase == PachinkoState.Phase.PUSH_CHANCE) {
            triggerPushReveal(context);
        }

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

        // Hide all overlays during silent blackout freeze for maximum impact
        if (state.phase == PachinkoState.Phase.BLACKOUT && state.phaseTicks < 34) {
            lines.add(new OverlayLine("header", -0.05, 0.44, 0.035, 0.21f, 0x00000000, false, null));
            lines.add(new OverlayLine("callout", -0.05, -0.08, 0.055, 0.30f, 0x00000000, false, null));
            lines.add(new OverlayLine("hud", -0.05, -0.44, 0.04, 0.18f, 0x00000000, false, null));
            return lines;
        }

        // 1. Minimal top status banner
        Component headerText;
        int headerBg;
        boolean isJackpot = isJackpotPhase();
        if (isJackpot) {
            String title = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS ? "10R BIG" : "4R BONUS";
            headerText = Component.text("★ " + title + " R" + state.jackpotCurrentRound + "/"
                    + state.jackpotTotalRounds + " +" + state.jackpotTotalPayout + " ★",
                    NamedTextColor.GOLD, TextDecoration.BOLD);
            headerBg = 0xAA7F1D1D;
        } else if (state.mode == PachinkoState.Mode.ST) {
            String streak = state.rushStreak > 0 ? " [" + state.rushStreak + "連]" : "";
            headerText = Component.text("★ RUSH 残" + state.stRemaining + streak + " >> ★",
                    NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD);
            headerBg = 0xAA3B0764;
        } else {
            headerText = Component.text("回転: " + state.gameCount,
                    NamedTextColor.WHITE, TextDecoration.BOLD);
            headerBg = 0x7712091A;
        }
        lines.add(new OverlayLine("header", -0.05, 0.44, 0.035, 0.21f, headerBg, true, headerText));

        // 2. Iconic minimal callouts ONLY (zero explanatory prose!)
        Component calloutText = null;
        int calloutBg = 0xCC000000;
        float calloutScale = 0.32f;
        double calloutUp = -0.06;

        if (state.leftShootWarningTicks > 0 && !isJackpot && state.mode == PachinkoState.Mode.NORMAL) {
            NamedTextColor warnCol = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.RED;
            calloutText = Component.text("⚠ 左打ちに戻してください ⚠", warnCol, TextDecoration.BOLD);
            calloutBg = 0xDD7F1D1D;
            calloutScale = 0.28f;
            calloutUp = 0.04;
        } else {
            switch (state.phase) {
                case PUSH_CHANCE -> {
                    NamedTextColor col = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.WHITE;
                    calloutText = Component.text("▶ PUSH! ◀", col, TextDecoration.BOLD);
                    calloutBg = 0xDDDC2626;
                    calloutScale = 0.34f;
                    calloutUp = -0.10;
                }
                case BATTLE_DEFEAT -> {
                    calloutText = Component.text("YOU DIED!", NamedTextColor.RED, TextDecoration.BOLD);
                    calloutBg = 0xCC450A0A;
                    calloutScale = 0.38f;
                    calloutUp = 0.02;
                }
                case JACKPOT_INTRO -> {
                    String tag = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS ? "★ 10R BIG >> ★" : "★ 4R BONUS >> ★";
                    calloutText = Component.text(tag, NamedTextColor.GOLD, TextDecoration.BOLD);
                    calloutBg = 0xCCB45309;
                    calloutScale = 0.34f;
                    calloutUp = -0.12;
                }
                default -> {
                    // All story beats (skull collect, chest/weapon, summon, clash, cut-in, finisher, revival)
                    // speak visually via graphics, ItemDisplay, sounds, and particles!
                }
            }
        }
        lines.add(new OverlayLine("callout", -0.05, calloutUp, 0.055, calloutScale, calloutBg, true, calloutText));

        // 3. Compact bottom HUD
        String laneLabel = switch (state.shootLane) {
            case LEFT -> "左";
            case CENTER -> "中";
            case RIGHT -> "右";
        };
        NamedTextColor laneColor = state.shootLane == PachinkoState.ShootLane.RIGHT
                ? NamedTextColor.RED
                : (state.shootLane == PachinkoState.ShootLane.CENTER ? NamedTextColor.GOLD : NamedTextColor.AQUA);
        long totalBalls = state.coin + state.tray;
        Component hudLine1 = Component.text("玉:" + totalBalls + " ", NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text("[" + laneLabel + "]", laneColor, TextDecoration.BOLD))
                .append(state.shooting
                        ? Component.text(" ●", NamedTextColor.GREEN, TextDecoration.BOLD)
                        : Component.empty());
        Component hudLine2 = state.seated
                ? Component.text("[A/D] [SPACE] [SHIFT]", NamedTextColor.GRAY)
                : Component.text("右クリックで着席", NamedTextColor.GRAY);
        lines.add(new OverlayLine("hud", -0.05, -0.44, 0.04, 0.18f, 0x880F172A, true,
                hudLine1.append(Component.newline()).append(hudLine2)));

        return lines;
    }

    @Override
    public synchronized List<OverlayItem> getOverlayItems(long tick) {
        List<OverlayItem> items = new ArrayList<>();
        float gentleSpin = (float) ((tick % 50) * (Math.PI * 2.0 / 50.0));

        switch (state.phase) {
            case SKULL_COLLECT -> {
                int count = Math.max(1, Math.min(3, state.skullStep));
                for (int i = 0; i < count; i++) {
                    double rx = -0.20 + i * 0.15;
                    items.add(new OverlayItem("skull_" + i, rx, 0.24, 0.07, 0.19f, 0f, "wither_skeleton_skull", false));
                }
            }
            case EQUIP_ACQUIRE -> {
                int half = (state.mode == PachinkoState.Mode.ST ? EQUIP_ACQUIRE_ST_TICKS : EQUIP_ACQUIRE_TICKS) / 2;
                if (state.phaseTicks < half) {
                    items.add(new OverlayItem("chest", -0.05, 0.08, 0.10, 0.34f, 0f, "chest", false));
                } else {
                    items.add(new OverlayItem(
                            "weapon_acquire",
                            -0.05,
                            0.12,
                            0.13,
                            0.36f,
                            gentleSpin,
                            state.currentWeapon.itemKey(),
                            state.currentWeapon.glint()
                    ));
                }
            }
            case WITHER_SUMMON, BATTLE_CLASH, CUT_IN, PUSH_CHANCE, BATTLE_FINISHER -> {
                float sway = (state.phase == PachinkoState.Phase.BATTLE_FINISHER)
                        ? (float) (Math.sin(tick * 0.7) * 0.55)
                        : (float) (Math.sin(tick * 0.2) * 0.15);
                double upBob = (state.phase == PachinkoState.Phase.BATTLE_FINISHER)
                        ? -0.20 + Math.abs(Math.sin(tick * 0.6)) * 0.06
                        : -0.22;
                items.add(new OverlayItem(
                        "weapon_hand",
                        0.34,
                        upBob,
                        0.10,
                        0.21f,
                        sway,
                        state.currentWeapon.itemKey(),
                        state.currentWeapon.glint()
                ));
            }
            case REVIVAL -> {
                float popScale = Math.min(0.46f, 0.24f + state.phaseTicks * 0.010f);
                items.add(new OverlayItem(
                        "totem",
                        -0.05,
                        0.10,
                        0.16,
                        popScale,
                        gentleSpin * 1.4f,
                        "totem_of_undying",
                        true
                ));
            }
            case JACKPOT_INTRO -> {
                items.add(new OverlayItem(
                        "trophy",
                        -0.05,
                        0.12,
                        0.13,
                        0.36f,
                        gentleSpin,
                        "nether_star",
                        true
                ));
            }
            case JACKPOT_ROUND -> {
                items.add(new OverlayItem(
                        "beacon_hand",
                        0.34,
                        -0.22,
                        0.09,
                        0.21f,
                        gentleSpin,
                        "beacon",
                        true
                ));
            }
            default -> {
            }
        }
        return items;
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
        state.digestingReserveColor = null;
        state.skullStep = 1;
        state.skullTarget = 1;
        state.allyJoined = false;
        state.hasPushChance = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;
        state.currentSpinBlackout = false;
        state.doubleReach = false;
        state.pushFlashTicks = 0;
        state.leftShootWarningTicks = 0;
        state.playerHp = PachinkoState.MAX_PLAYER_HP;
        state.witherHp = PachinkoState.MAX_WITHER_HP;
        state.witherEffectTicks = 0;
        state.damageFlashTicks = 0;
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
        state.rushStreak = 0;
        state.hesoReserves.clear();
        state.denchuReserves.clear();
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.digestingReserveColor = null;
        state.skullStep = 1;
        state.skullTarget = 1;
        state.allyJoined = false;
        state.hasPushChance = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;
        state.currentSpinBlackout = false;
        state.doubleReach = false;
        state.pushFlashTicks = 0;
        state.leftShootWarningTicks = 0;
        state.playerHp = PachinkoState.MAX_PLAYER_HP;
        state.witherHp = PachinkoState.MAX_WITHER_HP;
        state.witherEffectTicks = 0;
        state.damageFlashTicks = 0;
        state.displayDigits = new int[]{7, 7, 7};
        state.targetIndices = new int[]{6, 6, 7};
        state.reelOffset = new double[]{6.0, 6.0, 7.0};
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
        } else if (debugForce == DebugForce.JACKPOT_10R) {
            debugForce = DebugForce.TOTEM_REVIVAL;
        } else if (debugForce == DebugForce.TOTEM_REVIVAL) {
            debugForce = DebugForce.RULE_BREAK_10R;
        } else if (debugForce == DebugForce.RULE_BREAK_10R) {
            debugForce = DebugForce.BLACKOUT_10R;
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

    private boolean isJackpotPhase() {
        return state.phase == PachinkoState.Phase.JACKPOT_INTRO
                || state.phase == PachinkoState.Phase.JACKPOT_ROUND
                || state.phase == PachinkoState.Phase.JACKPOT_END;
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
        if (state.pushFlashTicks > 0) state.pushFlashTicks--;
        if (state.damageFlashTicks > 0) state.damageFlashTicks--;
        if (state.witherEffectTicks > 0) state.witherEffectTicks--;
        if (state.leftShootWarningTicks > 0) state.leftShootWarningTicks--;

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

        boolean denchuOpen = isDenchuOpen();
        boolean attackerOpen = isAttackerOpen();
        if (state.shooting && (tick - lastLaunchTick) >= LAUNCH_INTERVAL_TICKS) {
            if (consumeOneBall()) {
                if (animator.launchBall(state.shootLane, settingId, denchuOpen, attackerOpen, rng)) {
                    lastLaunchTick = tick;
                    context.playSound(SlotSound.PACHINKO_LAUNCH);
                    // Left-shoot warning when shooting right during normal mode!
                    if (state.shootLane == PachinkoState.ShootLane.RIGHT
                            && state.mode == PachinkoState.Mode.NORMAL
                            && !isJackpotPhase()) {
                        state.leftShootWarningTicks = 32;
                        if (tick - lastLeftWarnSoundTick >= 24) {
                            lastLeftWarnSoundTick = tick;
                            context.playSound(SlotSound.PACHINKO_LEFT_WARN);
                        }
                    }
                } else {
                    state.coin++;
                }
            } else {
                state.shooting = false;
            }
        }

        List<PachinkoBallAnimator.HitType> hits = animator.stepTick();
        for (PachinkoBallAnimator.HitType hit : hits) {
            handleBallHit(hit, rng, context);
        }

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
        state.pushFlashTicks = 10;
        context.playSound(SlotSound.PACHINKO_PUSH);
        startBattleFinisher(context);
    }

    private void startBattleFinisher(MachineContext context) {
        state.phase = PachinkoState.Phase.BATTLE_FINISHER;
        state.phaseTicks = 0;
        context.playSound(SlotSound.PACHINKO_FINISHER_STRIKE);
        context.spawnParticle("crit", 0.0, 0.05, 0.16, 14, 0.20, 0.08);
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
                    if (entry.color() == PachinkoStaging.ReserveColor.RAINBOW) {
                        context.spawnParticle("end_rod", -0.04, -0.32, 0.14, 14, 0.14, 0.05);
                    } else if (entry.color() == PachinkoStaging.ReserveColor.RED) {
                        context.spawnParticle("flame", -0.04, -0.32, 0.14, 10, 0.12, 0.04);
                    }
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
            }
        }
    }

    private PachinkoStaging.ReserveEntry createReserveEntry(RandomGenerator rng, boolean stMode) {
        if (debugForce != null) {
            DebugForce f = debugForce;
            debugForce = null;
            return switch (f) {
                case JACKPOT_4R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.SMALL_ROUNDS, true, false, false);
                case JACKPOT_10R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, false);
                case TOTEM_REVIVAL -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, true, false);
                case RULE_BREAK_10R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, true);
                case BLACKOUT_10R -> PachinkoStaging.createForcedBlackout();
            };
        }
        return PachinkoStaging.createReserve(rng, stMode);
    }

    private void advancePhase(RandomGenerator rng, MachineContext context) {
        boolean inSt = state.mode == PachinkoState.Mode.ST;
        switch (state.phase) {
            case IDLE -> {
                if (!state.denchuReserves.isEmpty()) {
                    startDigitalSpin(state.denchuReserves.remove(0), rng);
                } else if (!state.hesoReserves.isEmpty()) {
                    startDigitalSpin(state.hesoReserves.remove(0), rng);
                }
            }
            case SPINNING -> {
                state.phaseTicks++;
                // Premium Blackout (プチュン) freeze shortly after spin start!
                if (state.currentSpinBlackout && state.phaseTicks == 10) {
                    state.phase = PachinkoState.Phase.BLACKOUT;
                    state.phaseTicks = 0;
                    context.playSound(SlotSound.PACHINKO_BLACKOUT);
                    return;
                }

                int totalTicks = inSt ? SPIN_ST_TICKS : SPIN_NORMAL_TICKS;
                int stop0Tick = inSt ? 12 : 18;
                int stop2Tick = inSt ? 22 : 34;

                if (state.phaseTicks < stop0Tick) {
                    scrollColumn(0, 0.42);
                    scrollColumn(1, 0.54);
                    scrollColumn(2, 0.48);
                } else if (state.phaseTicks == stop0Tick) {
                    int stop0Idx = (state.skullStep < state.skullTarget)
                            ? PachinkoStaging.wrapIndex(state.targetIndices[0] + 2)
                            : state.targetIndices[0];
                    snapColumnIndex(0, stop0Idx);
                    scrollColumn(1, 0.54);
                    scrollColumn(2, 0.48);
                } else if (state.phaseTicks < stop2Tick) {
                    scrollColumn(1, 0.54);
                    scrollColumn(2, 0.48);
                } else if (state.phaseTicks == stop2Tick) {
                    if (state.skullStep < state.skullTarget) {
                        snapColumnIndex(1, PachinkoStaging.indexOfDigit(1, 7));
                        snapColumnIndex(2, PachinkoStaging.wrapIndex(state.targetIndices[2] + 3));
                        state.skullStep++;
                        state.phase = PachinkoState.Phase.SKULL_COLLECT;
                        state.phaseTicks = 0;
                        context.playSound(SlotSound.PACHINKO_PSEUDO_NEXT);
                        context.spawnParticle("soul_fire_flame", 0.0, 0.15, 0.14, 10, 0.20, 0.03);
                        return;
                    }
                    snapColumnIndex(2, state.targetIndices[2]);
                    if (state.currentSpinReach) {
                        state.phase = PachinkoState.Phase.EQUIP_ACQUIRE;
                        state.phaseTicks = 0;
                        context.playSound(SlotSound.PACHINKO_REACH);
                        return;
                    }
                } else if (state.phaseTicks < totalTicks) {
                    scrollColumn(1, 0.36);
                } else {
                    snapColumnIndex(1, state.targetIndices[1]);
                    state.phase = PachinkoState.Phase.RESULT_DWELL;
                    state.phaseTicks = 0;
                }
            }
            case BLACKOUT -> {
                state.phaseTicks++;
                if (state.phaseTicks == 34) {
                    context.playSound(SlotSound.PACHINKO_WITHER_ROAR);
                    context.spawnParticle("soul_fire_flame", 0.0, 0.05, 0.16, 18, 0.25, 0.04);
                } else if (state.phaseTicks >= BLACKOUT_TICKS) {
                    state.pushFlashTicks = 14;
                    context.spawnParticle("firework", 0.0, 0.10, 0.20, 28, 0.30, 0.12);
                    context.spawnParticle("end_rod", 0.0, 0.10, 0.18, 20, 0.28, 0.08);
                    enterJackpot(context);
                }
            }
            case RESULT_DWELL -> {
                state.phaseTicks++;
                int limit = inSt ? RESULT_DWELL_ST_TICKS : RESULT_DWELL_TICKS;
                if (state.phaseTicks >= limit) {
                    finishMiss();
                }
            }
            case SKULL_COLLECT -> {
                state.phaseTicks++;
                if (state.phaseTicks >= SKULL_COLLECT_TICKS) {
                    state.phase = PachinkoState.Phase.SPINNING;
                    state.phaseTicks = 0;
                    state.reelStopped = new boolean[]{false, false, false};
                }
            }
            case EQUIP_ACQUIRE -> {
                state.phaseTicks++;
                scrollColumn(1, 0.14);
                int limit = inSt ? EQUIP_ACQUIRE_ST_TICKS : EQUIP_ACQUIRE_TICKS;
                if (state.phaseTicks == limit / 2) {
                    context.playSound(SlotSound.PACHINKO_CHEST_OPEN);
                    context.spawnParticle("enchant", 0.0, 0.08, 0.15, 16, 0.22, 0.08);
                }
                if (state.phaseTicks >= limit) {
                    state.phase = PachinkoState.Phase.WITHER_SUMMON;
                    state.phaseTicks = 0;
                    state.witherHp = 10;
                    context.playSound(SlotSound.PACHINKO_WITHER_SPAWN);
                    context.spawnParticle("soul_fire_flame", 0.0, 0.10, 0.16, 16, 0.26, 0.04);
                    context.spawnParticle("large_smoke", 0.0, 0.10, 0.16, 12, 0.24, 0.03);
                }
            }
            case WITHER_SUMMON -> {
                state.phaseTicks++;
                scrollColumn(1, 0.12);
                int limit = inSt ? WITHER_SUMMON_ST_TICKS : WITHER_SUMMON_TICKS;
                state.witherHp = Math.min(PachinkoState.MAX_WITHER_HP,
                        (state.phaseTicks * PachinkoState.MAX_WITHER_HP) / Math.max(1, limit));
                if (state.phaseTicks == limit / 2) {
                    context.playSound(SlotSound.PACHINKO_WITHER_ROAR);
                }
                if (state.phaseTicks % 8 == 0) {
                    context.spawnParticle("soul_fire_flame", 0.0, 0.08, 0.15, 5, 0.22, 0.03);
                }
                if (state.phaseTicks >= limit) {
                    state.witherHp = PachinkoState.MAX_WITHER_HP;
                    state.phase = PachinkoState.Phase.BATTLE_CLASH;
                    state.phaseTicks = 0;
                    state.allyJoined = false;
                    context.playSound(SlotSound.PACHINKO_WITHER_ATTACK);
                }
            }
            case BATTLE_CLASH -> {
                state.phaseTicks++;
                scrollColumn(1, 0.10);
                int limit = inSt ? BATTLE_CLASH_ST_TICKS : BATTLE_CLASH_TICKS;
                int damageTick = limit / 3;
                int allyTick = (limit * 5) / 9;

                if (state.phaseTicks == damageTick) {
                    int dmg = state.currentWitherAttack.damageHp();
                    state.playerHp = Math.max(2, state.playerHp - dmg);
                    state.damageFlashTicks = 8;
                    if (state.currentWitherAttack.appliesWitherEffect()) {
                        state.witherEffectTicks = 40;
                    }
                    context.playSound(SlotSound.PACHINKO_DAMAGE);
                    context.spawnParticle("large_smoke", 0.0, 0.0, 0.18, 12, 0.22, 0.05);
                    context.spawnParticle("damage_indicator", 0.0, -0.10, 0.18, 8, 0.18, 0.05);
                }
                if (state.phaseTicks == allyTick && state.currentAlly != PachinkoStaging.AllyType.NONE) {
                    state.allyJoined = true;
                    context.playSound(SlotSound.PACHINKO_ALLY_JOIN);
                    context.spawnParticle("enchant", 0.0, 0.05, 0.16, 18, 0.25, 0.08);
                }
                if (state.phaseTicks > allyTick && state.phaseTicks % 6 == 0) {
                    int chip = state.allyJoined ? 9 : 5;
                    state.witherHp = Math.max(30, state.witherHp - chip);
                    context.playSound(SlotSound.PACHINKO_WITHER_HURT);
                    context.spawnParticle("crit", 0.0, 0.12, 0.16, 8, 0.18, 0.06);
                }

                if (state.phaseTicks >= limit) {
                    state.phase = PachinkoState.Phase.CUT_IN;
                    state.phaseTicks = 0;
                    context.playSound(SlotSound.PACHINKO_CUT_IN);
                    String cutParticle = (state.currentCutIn == PachinkoStaging.CutInColor.GOLD
                            || state.currentCutIn == PachinkoStaging.CutInColor.RAINBOW)
                            ? "electric_spark" : "enchant";
                    context.spawnParticle(cutParticle, 0.0, 0.05, 0.18, 22, 0.28, 0.10);
                }
            }
            case CUT_IN -> {
                state.phaseTicks++;
                scrollColumn(1, 0.12);
                if (state.phaseTicks >= CUT_IN_TICKS) {
                    if (state.hasPushChance) {
                        state.phase = PachinkoState.Phase.PUSH_CHANCE;
                        state.phaseTicks = 0;
                    } else {
                        startBattleFinisher(context);
                    }
                }
            }
            case PUSH_CHANCE -> {
                state.phaseTicks++;
                scrollColumn(1, 0.14);
                if (state.phaseTicks >= PUSH_CHANCE_TICKS) {
                    state.pushFlashTicks = 8;
                    startBattleFinisher(context);
                }
            }
            case BATTLE_FINISHER -> {
                state.phaseTicks++;
                scrollColumn(1, 0.12);
                int limit = inSt ? BATTLE_FINISHER_ST_TICKS : BATTLE_FINISHER_TICKS;
                boolean directWin = state.currentSpinJackpot && !state.currentSpinRevival;

                if (directWin) {
                    int targetHp = Math.max(0, 35 - (state.phaseTicks * 45) / Math.max(1, limit - 8));
                    state.witherHp = Math.min(state.witherHp, targetHp);
                    if (state.phaseTicks == limit / 2) {
                        context.playSound(SlotSound.PACHINKO_FINISHER_STRIKE);
                        state.pushFlashTicks = 6;
                        context.spawnParticle("firework", 0.0, 0.10, 0.18, 18, 0.25, 0.10);
                        context.spawnParticle("explosion", 0.0, 0.10, 0.18, 3, 0.15, 0.02);
                    }
                } else {
                    if (state.phaseTicks < limit / 2 && state.phaseTicks % 6 == 0) {
                        state.witherHp = Math.max(14, state.witherHp - 4);
                        context.playSound(SlotSound.PACHINKO_WITHER_HURT);
                    } else if (state.phaseTicks == limit / 2) {
                        state.playerHp = 0;
                        state.damageFlashTicks = 12;
                        context.playSound(SlotSound.PACHINKO_DAMAGE);
                        context.spawnParticle("large_smoke", 0.0, 0.0, 0.18, 16, 0.25, 0.05);
                    }
                }

                if (state.phaseTicks >= limit) {
                    resolveBattleOutcome(context);
                }
            }
            case BATTLE_DEFEAT -> {
                state.phaseTicks++;
                int limit = state.currentSpinRevival ? BATTLE_DEFEAT_REVIVAL_TICKS : BATTLE_DEFEAT_MISS_TICKS;
                if (state.phaseTicks >= limit) {
                    if (state.currentSpinRevival) {
                        state.phase = PachinkoState.Phase.REVIVAL;
                        state.phaseTicks = 0;
                        state.pushFlashTicks = 12;
                        state.playerHp = PachinkoState.MAX_PLAYER_HP;
                        state.witherEffectTicks = 0;
                        state.witherHp = 0;
                        context.playSound(SlotSound.PACHINKO_TOTEM_REVIVE);
                        context.spawnParticle("totem_of_undying", 0.0, 0.05, 0.22, 36, 0.30, 0.16);
                    } else {
                        finishMiss();
                    }
                }
            }
            case REVIVAL -> {
                state.phaseTicks++;
                if (state.phaseTicks % 10 == 0) {
                    context.spawnParticle("totem_of_undying", 0.0, 0.08, 0.20, 12, 0.24, 0.10);
                }
                if (state.phaseTicks >= REVIVAL_TICKS) {
                    enterJackpot(context);
                }
            }
            case JACKPOT_INTRO -> {
                state.phaseTicks++;
                if (state.phaseTicks % 12 == 0) {
                    context.spawnParticle("firework", 0.0, 0.14, 0.20, 14, 0.28, 0.10);
                }
                if (state.phaseTicks >= JACKPOT_INTRO_TICKS) {
                    state.phase = PachinkoState.Phase.JACKPOT_ROUND;
                    state.phaseTicks = 0;
                    state.jackpotCurrentRound = 1;
                    state.jackpotRoundBalls = 0;
                }
            }
            case JACKPOT_ROUND -> {
                state.phaseTicks++;
                if (state.phaseTicks % 20 == 0) {
                    context.spawnParticle("end_rod", 0.0, 0.16, 0.18, 6, 0.25, 0.04);
                }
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
                        state.rushStreak = 0;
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

    private void resolveBattleOutcome(MachineContext context) {
        if (state.currentSpinJackpot && !state.currentSpinRevival) {
            state.witherHp = 0;
            enterJackpot(context);
            return;
        }
        snapColumnIndex(1, state.targetIndices[1]);
        state.playerHp = 0;
        state.phase = PachinkoState.Phase.BATTLE_DEFEAT;
        state.phaseTicks = 0;
        context.playSound(SlotSound.PACHINKO_DEFEAT);
    }

    private void enterJackpot(MachineContext context) {
        for (int i = 0; i < 3; i++) {
            snapColumnIndex(i, state.targetIndices[i]);
        }
        state.activeReserve = null;
        state.digestingReserveColor = null;
        state.hasPushChance = false;
        state.allyJoined = false;
        state.currentSpinRevival = false;
        state.currentSpinBlackout = false;
        state.witherEffectTicks = 0;
        state.leftShootWarningTicks = 0;

        stats.totalBonusCount++;
        if (state.currentSpinRounds >= PachinkoSpec.BIG_ROUNDS) {
            stats.totalBigBonusCount++;
        }
        state.rushStreak++;
        state.phase = PachinkoState.Phase.JACKPOT_INTRO;
        state.phaseTicks = 0;
        state.jackpotTotalRounds = state.currentSpinRounds;
        state.jackpotCurrentRound = 0;
        state.jackpotRoundBalls = 0;
        state.jackpotTotalPayout = 0;
        state.jackpotEnterSt = state.currentSpinEnterSt;
        context.spawnParticle("firework", 0.0, 0.12, 0.22, 24, 0.30, 0.12);
        context.spawnParticle("end_rod", 0.0, 0.12, 0.18, 16, 0.26, 0.06);
        context.playSound(SlotSound.PACHINKO_WITHER_WIN, 0, () ->
                context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null));
    }

    private void finishMiss() {
        for (int i = 0; i < 3; i++) {
            snapColumnIndex(i, state.targetIndices[i]);
        }
        state.activeReserve = null;
        state.digestingReserveColor = null;
        state.hasPushChance = false;
        state.allyJoined = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;
        state.currentSpinBlackout = false;
        state.doubleReach = false;
        state.witherEffectTicks = 0;
        state.playerHp = PachinkoState.MAX_PLAYER_HP;
        state.witherHp = PachinkoState.MAX_WITHER_HP;

        if (state.mode == PachinkoState.Mode.ST) {
            state.stRemaining--;
            if (state.stRemaining <= 0) {
                state.stRemaining = 0;
                state.mode = PachinkoState.Mode.NORMAL;
                state.rushStreak = 0;
            }
        }
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
    }

    private void scrollColumn(int col, double speed) {
        state.reelStopped[col] = false;
        double next = (state.reelOffset[col] + speed) % 9.0;
        if (next < 0) next += 9.0;
        state.reelOffset[col] = next;
        int idx = ((int) Math.floor(next)) % 9;
        state.displayDigits[col] = PachinkoStaging.digitAt(col, idx);
    }

    private void snapColumnIndex(int col, int stripIndex) {
        int idx = PachinkoStaging.wrapIndex(stripIndex);
        state.reelStopped[col] = true;
        state.reelOffset[col] = idx;
        state.displayDigits[col] = PachinkoStaging.digitAt(col, idx);
    }

    private void startDigitalSpin(PachinkoStaging.ReserveEntry entry, RandomGenerator rng) {
        state.gameCount++;
        stats.totalGameCount++;

        PachinkoStaging.ReserveEntry active = entry;
        if (debugForce != null) {
            DebugForce f = debugForce;
            debugForce = null;
            active = switch (f) {
                case JACKPOT_4R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.SMALL_ROUNDS, true, false, false);
                case JACKPOT_10R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, false);
                case TOTEM_REVIVAL -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, true, false);
                case RULE_BREAK_10R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, true);
                case BLACKOUT_10R -> PachinkoStaging.createForcedBlackout();
            };
        }

        state.activeReserve = active;
        state.digestingReserveColor = active.color();
        state.skullStep = 1;
        state.skullTarget = Math.max(1, Math.min(3, active.skullCount()));
        state.currentWeapon = active.weapon();
        state.currentWitherAttack = active.witherAttack();
        state.currentAlly = active.ally();
        state.currentCutIn = active.cutIn();
        state.allyJoined = false;
        state.hasPushChance = active.hasPushChance();
        state.currentSpinRevival = active.revival();
        state.currentSpinRuleBreak = active.ruleBreak();
        state.currentSpinBlackout = active.blackout();
        state.currentReachDigit = active.reachDigit();
        state.currentPayLine = active.payLine();

        state.playerHp = PachinkoState.MAX_PLAYER_HP;
        state.witherHp = PachinkoState.MAX_WITHER_HP;
        state.witherEffectTicks = 0;
        state.damageFlashTicks = 0;

        state.currentSpinJackpot = active.jackpot();
        state.currentSpinReach = active.reach();
        state.currentSpinRounds = active.rounds();
        state.currentSpinEnterSt = active.enterSt();

        state.targetIndices = PachinkoStaging.computeTargetIndices(
                rng,
                active.jackpot(),
                active.reach(),
                active.reachDigit(),
                active.payLine()
        );
        List<PachinkoStaging.PayLine> reachLines = PachinkoStaging.evaluateReachLines(
                state.targetIndices[0], state.targetIndices[2]
        );
        state.doubleReach = reachLines.size() >= 2;

        state.reelStopped = new boolean[]{false, false, false};
        state.phase = PachinkoState.Phase.SPINNING;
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
        return new RenderSnapshot(state.copy(), settingId, copyBalls, isDenchuOpen(), isAttackerOpen());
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
