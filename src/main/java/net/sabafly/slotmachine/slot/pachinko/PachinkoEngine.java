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
    private static final int SPIN_TICKS = 22;
    private static final int SKULL_COLLECT_TICKS = 16;
    private static final int WITHER_SUMMON_TICKS = 22;
    private static final int BATTLE_EQUIP_TICKS = 24;
    private static final int BATTLE_EQUIP_ST_TICKS = 16;
    private static final int BATTLE_CLASH_TICKS = 32;
    private static final int BATTLE_CLASH_ST_TICKS = 18;
    private static final int PUSH_CHANCE_TICKS = 50;
    private static final int BATTLE_DEFEAT_MISS_TICKS = 18;
    private static final int BATTLE_DEFEAT_REVIVAL_TICKS = 22;
    private static final int REVIVAL_TICKS = 28;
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
        JACKPOT_10R,
        TOTEM_REVIVAL,
        RULE_BREAK_10R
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

        // 1. Top status banner
        Component headerText;
        int headerBg;
        boolean isJackpot = state.phase == PachinkoState.Phase.JACKPOT_INTRO
                || state.phase == PachinkoState.Phase.JACKPOT_ROUND
                || state.phase == PachinkoState.Phase.JACKPOT_END;
        if (isJackpot) {
            String title = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS ? "ビーコンBIG 10R" : "討伐BONUS 4R";
            headerText = Component.text("★ " + title + "  R" + state.jackpotCurrentRound + "/"
                    + state.jackpotTotalRounds + "  +" + state.jackpotTotalPayout + "玉 ★",
                    NamedTextColor.GOLD, TextDecoration.BOLD);
            headerBg = 0xAA7F1D1D;
        } else if (state.mode == PachinkoState.Mode.ST) {
            String streak = state.rushStreak > 0 ? " [" + state.rushStreak + "連勝]" : "";
            headerText = Component.text("★ ウィザー討伐RUSH 残り" + state.stRemaining + "回転" + streak + " >> ★",
                    NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD);
            headerBg = 0xAA3B0764;
        } else {
            headerText = Component.text("WITHER SUBJUGATION  回転:" + state.gameCount,
                    NamedTextColor.WHITE, TextDecoration.BOLD);
            headerBg = 0x881F1218;
        }
        lines.add(new OverlayLine("header", -0.05, 0.44, 0.035, 0.23f, headerBg, true, headerText));

        // 2. Center battle callout
        Component calloutText = null;
        int calloutBg = 0xAA000000;
        float calloutScale = 0.29f;
        switch (state.phase) {
            case SKULL_COLLECT -> {
                calloutText = Component.text("ウィザースケルトンの頭 " + state.skullStep + "/3!",
                        NamedTextColor.GOLD, TextDecoration.BOLD);
                calloutBg = 0xCC451A03;
            }
            case WITHER_SUMMON -> {
                calloutText = Component.text("⚠ ウィザー召喚!! 討伐バトル開始!! ⚠",
                        NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD);
                calloutBg = 0xCC2E1065;
            }
            case BATTLE_EQUIP -> {
                NamedTextColor col = switch (state.currentWeapon.tierRank()) {
                    case 5 -> NamedTextColor.LIGHT_PURPLE;
                    case 4 -> NamedTextColor.RED;
                    case 3 -> NamedTextColor.AQUA;
                    case 2 -> NamedTextColor.WHITE;
                    default -> NamedTextColor.GRAY;
                };
                String suffix = state.currentWeapon.isGuaranteed() ? " 【濃厚!!】" : "";
                calloutText = Component.text("装備: " + state.currentWeapon.displayName() + suffix,
                        col, TextDecoration.BOLD);
                calloutBg = 0xCC1E1B4B;
            }
            case BATTLE_CLASH -> {
                if (state.allyJoined && state.currentAlly != PachinkoStaging.AllyType.NONE) {
                    NamedTextColor col = state.currentAlly.isGuaranteed()
                            ? NamedTextColor.GOLD
                            : (state.currentAlly == PachinkoStaging.AllyType.IRON_GOLEM
                            ? NamedTextColor.RED : NamedTextColor.AQUA);
                    String tag = state.currentAlly.isGuaranteed() ? " 【大当たり濃厚!!】" : "";
                    calloutText = Component.text("★ " + state.currentAlly.displayName() + tag,
                            col, TextDecoration.BOLD);
                    calloutBg = 0xCC064E3B;
                } else {
                    NamedTextColor col = state.currentWitherAttack.isHighDanger()
                            ? NamedTextColor.RED : NamedTextColor.YELLOW;
                    calloutText = Component.text("ウィザーの攻撃: " + state.currentWitherAttack.displayName(),
                            col, TextDecoration.BOLD);
                    calloutBg = 0xCC450A0A;
                }
            }
            case PUSH_CHANCE -> {
                NamedTextColor col = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.WHITE;
                calloutText = Component.text("▶ 討伐PUSH! [SPACE / クリック] ◀", col, TextDecoration.BOLD);
                calloutBg = 0xDDDC2626;
                calloutScale = 0.32f;
            }
            case BATTLE_DEFEAT -> {
                calloutText = Component.text("YOU DIED!", NamedTextColor.RED, TextDecoration.BOLD)
                        .append(Component.newline())
                        .append(Component.text("ウィザーに倒されてしまった...", NamedTextColor.GRAY));
                calloutBg = 0xDD450A0A;
                calloutScale = 0.34f;
            }
            case REVIVAL -> {
                calloutText = Component.text("★ 不死のトーテム発動!! ★", NamedTextColor.GOLD, TextDecoration.BOLD)
                        .append(Component.newline())
                        .append(Component.text("逆転ウィザー討伐!!", NamedTextColor.YELLOW, TextDecoration.BOLD));
                calloutBg = 0xCCB45309;
                calloutScale = 0.33f;
            }
            case JACKPOT_INTRO -> {
                String prefix = state.currentSpinRuleBreak ? "★ 法則崩れ濃厚!! " : "★ ウィザー討伐成功!! ";
                calloutText = Component.text(prefix + "右打ち >> ★", NamedTextColor.GOLD, TextDecoration.BOLD);
                calloutBg = 0xCCB45309;
                calloutScale = 0.31f;
            }
            case JACKPOT_ROUND -> {
                calloutText = Component.text("ビーコン発動中 >> R" + state.jackpotCurrentRound
                        + "/" + state.jackpotTotalRounds, NamedTextColor.YELLOW, TextDecoration.BOLD);
                calloutBg = 0x997F1D1D;
                calloutScale = 0.25f;
            }
            default -> {
            }
        }
        lines.add(new OverlayLine("callout", -0.05, -0.10, 0.055, calloutScale, calloutBg, true, calloutText));

        // 3. Bottom HUD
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
        lines.add(new OverlayLine("hud", -0.05, -0.43, 0.04, 0.19f, 0x990F172A, true,
                hudLine1.append(Component.newline()).append(hudLine2)));

        return lines;
    }

    @Override
    public synchronized List<OverlayItem> getOverlayItems(long tick) {
        List<OverlayItem> items = new ArrayList<>();
        float gentleSpin = (float) ((tick % 40) * (Math.PI * 2.0 / 40.0));

        switch (state.phase) {
            case SKULL_COLLECT -> {
                // Show 1..3 collected Wither Skeleton Skulls floating in a row
                int count = Math.max(1, Math.min(3, state.skullStep));
                for (int i = 0; i < count; i++) {
                    double rx = -0.20 + i * 0.15;
                    items.add(new OverlayItem("skull_" + i, rx, 0.14, 0.08, 0.24f, 0f, "wither_skeleton_skull", false));
                }
            }
            case WITHER_SUMMON -> {
                for (int i = 0; i < 3; i++) {
                    double rx = -0.20 + i * 0.15;
                    items.add(new OverlayItem("skull_" + i, rx, 0.16, 0.09, 0.26f, gentleSpin, "wither_skeleton_skull", true));
                }
            }
            case BATTLE_EQUIP, BATTLE_CLASH, PUSH_CHANCE -> {
                // Display selected player weapon prominently as a 3D ItemDisplay
                items.add(new OverlayItem(
                        "weapon",
                        -0.05,
                        0.15,
                        0.10,
                        0.36f,
                        gentleSpin,
                        state.currentWeapon.itemKey(),
                        state.currentWeapon.glint()
                ));
            }
            case REVIVAL -> {
                // Totem of Undying pops forward toward the player!
                float popScale = Math.min(0.55f, 0.28f + state.phaseTicks * 0.015f);
                items.add(new OverlayItem(
                        "totem",
                        -0.05,
                        0.12,
                        0.16,
                        popScale,
                        gentleSpin * 1.5f,
                        "totem_of_undying",
                        true
                ));
            }
            case JACKPOT_INTRO, JACKPOT_ROUND -> {
                // Nether Star & Beacon trophy
                String key = state.phase == PachinkoState.Phase.JACKPOT_INTRO ? "nether_star" : "beacon";
                items.add(new OverlayItem(
                        "trophy",
                        -0.05,
                        0.16,
                        0.10,
                        0.34f,
                        gentleSpin,
                        key,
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
        state.skullStep = 1;
        state.skullTarget = 1;
        state.allyJoined = false;
        state.hasPushChance = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;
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
        state.rushStreak = 0;
        state.hesoReserves.clear();
        state.denchuReserves.clear();
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.skullStep = 1;
        state.skullTarget = 1;
        state.allyJoined = false;
        state.hasPushChance = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;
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
        } else if (debugForce == DebugForce.JACKPOT_10R) {
            debugForce = DebugForce.TOTEM_REVIVAL;
        } else if (debugForce == DebugForce.TOTEM_REVIVAL) {
            debugForce = DebugForce.RULE_BREAK_10R;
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
        state.pushFlashTicks = 8;
        context.playSound(SlotSound.PACHINKO_PUSH);
        resolveBattleOutcome(context);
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
                if (state.phaseTicks < 8) {
                    scrollColumn(0, 0.58);
                    scrollColumn(1, 0.72);
                    scrollColumn(2, 0.64);
                } else if (state.phaseTicks == 8) {
                    int stop0 = (state.skullStep < state.skullTarget)
                            ? nextDigit(state.targetDigits[0], 1)
                            : state.targetDigits[0];
                    snapColumn(0, stop0);
                    scrollColumn(1, 0.72);
                    scrollColumn(2, 0.64);
                } else if (state.phaseTicks < 15) {
                    scrollColumn(1, 0.72);
                    scrollColumn(2, 0.64);
                } else if (state.phaseTicks == 15) {
                    if (state.skullStep < state.skullTarget) {
                        snapColumn(1, 7);
                        snapColumn(2, nextDigit(state.displayDigits[0], 2));
                        state.skullStep++;
                        state.phase = PachinkoState.Phase.SKULL_COLLECT;
                        state.phaseTicks = 0;
                        context.playSound(SlotSound.PACHINKO_PSEUDO_NEXT);
                        return;
                    }
                    snapColumn(2, state.targetDigits[2]);
                    if (state.currentSpinReach) {
                        if (inSt) {
                            state.phase = PachinkoState.Phase.BATTLE_EQUIP;
                            state.phaseTicks = 0;
                            context.playSound(SlotSound.PACHINKO_REACH);
                        } else {
                            state.phase = PachinkoState.Phase.WITHER_SUMMON;
                            state.phaseTicks = 0;
                            context.playSound(SlotSound.PACHINKO_WITHER_SPAWN);
                        }
                        return;
                    }
                } else if (state.phaseTicks < SPIN_TICKS) {
                    scrollColumn(1, 0.55);
                } else {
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
            case WITHER_SUMMON -> {
                state.phaseTicks++;
                scrollColumn(1, 0.30);
                if (state.phaseTicks >= WITHER_SUMMON_TICKS) {
                    state.phase = PachinkoState.Phase.BATTLE_EQUIP;
                    state.phaseTicks = 0;
                    context.playSound(SlotSound.PACHINKO_REACH);
                }
            }
            case BATTLE_EQUIP -> {
                state.phaseTicks++;
                scrollColumn(1, 0.24);
                int limit = inSt ? BATTLE_EQUIP_ST_TICKS : BATTLE_EQUIP_TICKS;
                if (state.phaseTicks >= limit) {
                    state.phase = PachinkoState.Phase.BATTLE_CLASH;
                    state.phaseTicks = 0;
                    state.allyJoined = false;
                    context.playSound(SlotSound.PACHINKO_WITHER_ATTACK);
                }
            }
            case BATTLE_CLASH -> {
                state.phaseTicks++;
                scrollColumn(1, 0.16);
                int limit = inSt ? BATTLE_CLASH_ST_TICKS : BATTLE_CLASH_TICKS;
                int allyTick = limit / 2;
                if (state.phaseTicks == allyTick && state.currentAlly != PachinkoStaging.AllyType.NONE) {
                    state.allyJoined = true;
                    context.playSound(SlotSound.PACHINKO_ALLY_JOIN);
                }
                if (state.phaseTicks >= limit) {
                    if (state.hasPushChance) {
                        state.phase = PachinkoState.Phase.PUSH_CHANCE;
                        state.phaseTicks = 0;
                    } else {
                        resolveBattleOutcome(context);
                    }
                }
            }
            case PUSH_CHANCE -> {
                state.phaseTicks++;
                scrollColumn(1, 0.36);
                if (state.phaseTicks >= PUSH_CHANCE_TICKS) {
                    state.pushFlashTicks = 6;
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
                        state.pushFlashTicks = 10;
                        context.playSound(SlotSound.PACHINKO_TOTEM_REVIVE);
                    } else {
                        finishMiss();
                    }
                }
            }
            case REVIVAL -> {
                state.phaseTicks++;
                if (state.phaseTicks >= REVIVAL_TICKS) {
                    enterJackpot(context);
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
            enterJackpot(context);
            return;
        }
        // Show YOU DIED! screen (either true defeat, or fake-out leading into Totem of Undying revival)
        int d = state.displayDigits[0];
        snapColumn(1, nextDigit(d, 1));
        state.phase = PachinkoState.Phase.BATTLE_DEFEAT;
        state.phaseTicks = 0;
        context.playSound(SlotSound.PACHINKO_DEFEAT);
    }

    private void enterJackpot(MachineContext context) {
        for (int i = 0; i < 3; i++) {
            snapColumn(i, state.targetDigits[i]);
        }
        state.activeReserve = null;
        state.hasPushChance = false;
        state.allyJoined = false;
        state.currentSpinRevival = false;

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
        context.playSound(SlotSound.PACHINKO_WITHER_WIN, 0, () ->
                context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null));
    }

    private void finishMiss() {
        for (int i = 0; i < 3; i++) {
            snapColumn(i, state.targetDigits[i]);
        }
        state.activeReserve = null;
        state.hasPushChance = false;
        state.allyJoined = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;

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
        state.displayDigits[col] = ((int) Math.floor(next) % 9) + 1;
    }

    private void snapColumn(int col, int digit) {
        int clamped = Math.max(1, Math.min(9, digit));
        state.reelStopped[col] = true;
        state.displayDigits[col] = clamped;
        state.reelOffset[col] = clamped - 1.0;
    }

    private static int nextDigit(int current, int step) {
        int normalized = Math.max(1, Math.min(9, current));
        return ((normalized - 1 + step) % 9) + 1;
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
            };
        }

        state.activeReserve = active;
        state.skullStep = 1;
        state.skullTarget = Math.max(1, Math.min(3, active.skullCount()));
        state.currentWeapon = active.weapon();
        state.currentWitherAttack = active.witherAttack();
        state.currentAlly = active.ally();
        state.allyJoined = false;
        state.hasPushChance = active.hasPushChance();
        state.currentSpinRevival = active.revival();
        state.currentSpinRuleBreak = active.ruleBreak();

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
            int miss = nextDigit(d, 1 + rng.nextInt(8));
            state.targetDigits = new int[]{d, miss, d};
        } else {
            int d0 = 1 + rng.nextInt(9);
            int d2 = nextDigit(d0, 1 + rng.nextInt(8));
            int d1 = 1 + rng.nextInt(9);
            state.targetDigits = new int[]{d0, d1, d2};
        }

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
