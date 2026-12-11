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

    // Readable, dramatic pacing (20 ticks = 1.0 second)
    private static final int SPIN_NORMAL_TICKS = 54;       // ~2.7s
    private static final int SPIN_ST_TICKS = 34;           // ~1.7s
    private static final int RESULT_DWELL_TICKS = 18;      // ~0.9s pause after stop
    private static final int RESULT_DWELL_ST_TICKS = 10;   // ~0.5s in ST
    private static final int SKULL_COLLECT_TICKS = 34;     // ~1.7s
    private static final int EQUIP_ACQUIRE_TICKS = 48;     // ~2.4s (chest -> weapon)
    private static final int EQUIP_ACQUIRE_ST_TICKS = 30;  // ~1.5s
    private static final int WITHER_SUMMON_TICKS = 44;     // ~2.2s
    private static final int WITHER_SUMMON_ST_TICKS = 22;  // ~1.1s
    private static final int BATTLE_CLASH_TICKS = 76;      // ~3.8s (attack+HP dmg -> ally)
    private static final int BATTLE_CLASH_ST_TICKS = 48;   // ~2.4s
    private static final int PUSH_CHANCE_TICKS = 70;       // ~3.5s
    private static final int BATTLE_FINISHER_TICKS = 52;   // ~2.6s (post-PUSH clash)
    private static final int BATTLE_FINISHER_ST_TICKS = 34;// ~1.7s
    private static final int BATTLE_DEFEAT_MISS_TICKS = 34;// ~1.7s YOU DIED!
    private static final int BATTLE_DEFEAT_REVIVAL_TICKS = 38; // ~1.9s fake YOU DIED!
    private static final int REVIVAL_TICKS = 48;           // ~2.4s Totem pop
    private static final int JACKPOT_INTRO_TICKS = 44;     // ~2.2s
    private static final int JACKPOT_ROUND_TIMEOUT_TICKS = 160;
    private static final int JACKPOT_END_TICKS = 32;       // ~1.6s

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
        lines.add(new OverlayLine("header", -0.05, 0.44, 0.035, 0.22f, headerBg, true, headerText));

        // 2. Center / lower-center story callout
        Component calloutText = null;
        int calloutBg = 0xAA000000;
        float calloutScale = 0.27f;
        double calloutUp = -0.14;
        switch (state.phase) {
            case SKULL_COLLECT -> {
                calloutText = Component.text("ウィザースケルトンの頭 " + state.skullStep + "/3!",
                        NamedTextColor.GOLD, TextDecoration.BOLD);
                calloutBg = 0xCC451A03;
            }
            case EQUIP_ACQUIRE -> {
                int half = (state.mode == PachinkoState.Mode.ST ? EQUIP_ACQUIRE_ST_TICKS : EQUIP_ACQUIRE_TICKS) / 2;
                if (state.phaseTicks < half) {
                    String reachTag = state.doubleReach
                            ? " 【ダブルリーチ!!】"
                            : PachinkoStaging.reachDigitTag(state.currentReachDigit);
                    calloutText = Component.text("宝箱を開封中..." + reachTag,
                            NamedTextColor.YELLOW, TextDecoration.BOLD);
                    calloutBg = 0xCC3F2208;
                } else {
                    NamedTextColor col = weaponColor(state.currentWeapon);
                    String suffix = state.currentWeapon.isGuaranteed() ? " 【濃厚!!】" : "";
                    calloutText = Component.text("入手: " + state.currentWeapon.displayName() + suffix,
                            col, TextDecoration.BOLD);
                    calloutBg = 0xCC1E1B4B;
                }
            }
            case WITHER_SUMMON -> {
                String lineTag = state.doubleReach ? " [Wリーチ!]" : (" [" + state.currentPayLine.label() + "リーチ]");
                calloutText = Component.text("⚠ ウィザー召喚!!" + lineTag + " ⚠",
                        NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD);
                calloutBg = 0xCC2E1065;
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
                    String poison = state.witherEffectTicks > 0 ? " [衰弱!]" : "";
                    calloutText = Component.text("ウィザーの攻撃: " + state.currentWitherAttack.displayName() + poison,
                            col, TextDecoration.BOLD);
                    calloutBg = 0xCC450A0A;
                }
            }
            case PUSH_CHANCE -> {
                NamedTextColor col = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.WHITE;
                calloutText = Component.text("▶ 決着PUSH! [SPACE / クリック] ◀", col, TextDecoration.BOLD);
                calloutBg = 0xDDDC2626;
                calloutScale = 0.31f;
                calloutUp = -0.10;
            }
            case BATTLE_FINISHER -> {
                boolean win = state.currentSpinJackpot && !state.currentSpinRevival;
                if (win) {
                    String move = state.currentWeapon.isRanged() ? "必殺の一射!!" : "渾身のクリティカル斬撃!!";
                    calloutText = Component.text("★ " + state.currentWeapon.displayName() + " " + move + " ★",
                            NamedTextColor.GOLD, TextDecoration.BOLD);
                    calloutBg = 0xCCB45309;
                } else {
                    calloutText = Component.text("ウィザーの猛反撃!! 耐えろ!!",
                            NamedTextColor.RED, TextDecoration.BOLD);
                    calloutBg = 0xCC7F1D1D;
                }
            }
            case BATTLE_DEFEAT -> {
                calloutText = Component.text("YOU DIED!", NamedTextColor.RED, TextDecoration.BOLD)
                        .append(Component.newline())
                        .append(Component.text("ウィザーに倒されてしまった...", NamedTextColor.GRAY));
                calloutBg = 0xDD450A0A;
                calloutScale = 0.33f;
                calloutUp = -0.05;
            }
            case REVIVAL -> {
                calloutText = Component.text("★ 不死のトーテム発動!! ★", NamedTextColor.GOLD, TextDecoration.BOLD)
                        .append(Component.newline())
                        .append(Component.text("HP全回復＆逆転討伐!!", NamedTextColor.YELLOW, TextDecoration.BOLD));
                calloutBg = 0xCCB45309;
                calloutScale = 0.31f;
                calloutUp = -0.12;
            }
            case JACKPOT_INTRO -> {
                String prefix = state.currentSpinRuleBreak ? "★ 法則崩れ濃厚!! " : "★ ウィザー討伐成功!! ";
                calloutText = Component.text(prefix + "右打ち >> ★", NamedTextColor.GOLD, TextDecoration.BOLD);
                calloutBg = 0xCCB45309;
                calloutScale = 0.30f;
            }
            case JACKPOT_ROUND -> {
                calloutText = Component.text("ビーコン発動中 >> R" + state.jackpotCurrentRound
                        + "/" + state.jackpotTotalRounds, NamedTextColor.YELLOW, TextDecoration.BOLD);
                calloutBg = 0x997F1D1D;
                calloutScale = 0.24f;
            }
            default -> {
            }
        }
        lines.add(new OverlayLine("callout", -0.05, calloutUp, 0.055, calloutScale, calloutBg, true, calloutText));

        // 3. Bottom HUD
        String laneLabel = switch (state.shootLane) {
            case LEFT -> "左打ち";
            case CENTER -> "中打ち";
            case RIGHT -> "右打ち";
        };
        NamedTextColor laneColor = state.shootLane == PachinkoState.ShootLane.RIGHT
                ? NamedTextColor.RED
                : (state.shootLane == PachinkoState.ShootLane.CENTER ? NamedTextColor.GOLD : NamedTextColor.AQUA);
        long totalBalls = state.coin + state.tray;
        Component hudLine1 = Component.text("玉:" + totalBalls + " ", NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text("[" + laneLabel + "]", laneColor, TextDecoration.BOLD))
                .append(state.shooting
                        ? Component.text(" [発射中]", NamedTextColor.GREEN, TextDecoration.BOLD)
                        : Component.empty());
        Component hudLine2 = state.seated
                ? Component.text("[A/D]打ち分け [SPACE]発射 [SHIFT]離席", NamedTextColor.GRAY)
                : Component.text("台を右クリックで着席", NamedTextColor.GRAY);
        lines.add(new OverlayLine("hud", -0.05, -0.44, 0.04, 0.18f, 0x990F172A, true,
                hudLine1.append(Component.newline()).append(hudLine2)));

        return lines;
    }

    private static NamedTextColor weaponColor(PachinkoStaging.WeaponTier weapon) {
        return switch (weapon.tierRank()) {
            case 5 -> NamedTextColor.LIGHT_PURPLE;
            case 4 -> NamedTextColor.RED;
            case 3 -> NamedTextColor.AQUA;
            case 2 -> NamedTextColor.WHITE;
            default -> NamedTextColor.GRAY;
        };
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
                    // Chest in center before opening
                    items.add(new OverlayItem("chest", -0.05, 0.08, 0.10, 0.34f, 0f, "chest", false));
                } else {
                    // Newly acquired weapon pops prominently in center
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
            case WITHER_SUMMON, BATTLE_CLASH, PUSH_CHANCE, BATTLE_FINISHER -> {
                // First-person right-hand held weapon at bottom-right: never blocks the Wither!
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
                // Totem of Undying pops forward in center!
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
        state.doubleReach = false;
        state.pushFlashTicks = 0;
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
        state.doubleReach = false;
        state.pushFlashTicks = 0;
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
        if (state.pushFlashTicks > 0) state.pushFlashTicks--;
        if (state.damageFlashTicks > 0) state.damageFlashTicks--;
        if (state.witherEffectTicks > 0) state.witherEffectTicks--;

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
        state.pushFlashTicks = 10;
        context.playSound(SlotSound.PACHINKO_PUSH);
        startBattleFinisher(context);
    }

    private void startBattleFinisher(MachineContext context) {
        state.phase = PachinkoState.Phase.BATTLE_FINISHER;
        state.phaseTicks = 0;
        context.playSound(SlotSound.PACHINKO_FINISHER_STRIKE);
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
                scrollColumn(1, 0.14); // Slow corner spin during story
                int limit = inSt ? EQUIP_ACQUIRE_ST_TICKS : EQUIP_ACQUIRE_TICKS;
                if (state.phaseTicks == limit / 2) {
                    context.playSound(SlotSound.PACHINKO_CHEST_OPEN);
                }
                if (state.phaseTicks >= limit) {
                    state.phase = PachinkoState.Phase.WITHER_SUMMON;
                    state.phaseTicks = 0;
                    state.witherHp = 10;
                    context.playSound(SlotSound.PACHINKO_WITHER_SPAWN);
                }
            }
            case WITHER_SUMMON -> {
                state.phaseTicks++;
                scrollColumn(1, 0.12);
                int limit = inSt ? WITHER_SUMMON_ST_TICKS : WITHER_SUMMON_TICKS;
                state.witherHp = Math.min(PachinkoState.MAX_WITHER_HP,
                        (state.phaseTicks * PachinkoState.MAX_WITHER_HP) / Math.max(1, limit));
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
                }
                if (state.phaseTicks == allyTick && state.currentAlly != PachinkoStaging.AllyType.NONE) {
                    state.allyJoined = true;
                    context.playSound(SlotSound.PACHINKO_ALLY_JOIN);
                }
                // Counterattack chips Wither HP down smoothly in second half
                if (state.phaseTicks > allyTick && state.phaseTicks % 4 == 0) {
                    int chip = state.allyJoined ? 7 : 4;
                    state.witherHp = Math.max(30, state.witherHp - chip);
                }

                if (state.phaseTicks >= limit) {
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
                    }
                } else {
                    if (state.phaseTicks < limit / 2 && state.phaseTicks % 5 == 0) {
                        state.witherHp = Math.max(14, state.witherHp - 4);
                    } else if (state.phaseTicks == limit / 2) {
                        state.playerHp = 0;
                        state.damageFlashTicks = 12;
                        context.playSound(SlotSound.PACHINKO_DAMAGE);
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
        state.witherEffectTicks = 0;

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
            snapColumnIndex(i, state.targetIndices[i]);
        }
        state.activeReserve = null;
        state.digestingReserveColor = null;
        state.hasPushChance = false;
        state.allyJoined = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;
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
            };
        }

        state.activeReserve = active;
        state.digestingReserveColor = active.color();
        state.skullStep = 1;
        state.skullTarget = Math.max(1, Math.min(3, active.skullCount()));
        state.currentWeapon = active.weapon();
        state.currentWitherAttack = active.witherAttack();
        state.currentAlly = active.ally();
        state.allyJoined = false;
        state.hasPushChance = active.hasPushChance();
        state.currentSpinRevival = active.revival();
        state.currentSpinRuleBreak = active.ruleBreak();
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
