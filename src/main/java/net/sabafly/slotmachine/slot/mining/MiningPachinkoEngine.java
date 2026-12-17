// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.mining;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.config.MessageService;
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
import net.sabafly.slotmachine.slot.pachinko.PachinkoBall;
import net.sabafly.slotmachine.slot.pachinko.PachinkoBallAnimator;
import net.sabafly.slotmachine.slot.pachinko.PachinkoState;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.random.RandomGenerator;

/**
 * Engine for P MINING RUSH (Minecraft Mining-themed Light-Middle LT 2-stage RUSH Pachinko).
 */
public class MiningPachinkoEngine implements SlotMachineEngine {
    private static final int LAUNCH_INTERVAL_TICKS = 9;

    private static final int STOP0_DUR_TICKS = 9;
    private static final int STOP2_DUR_TICKS = 9;
    private static final int STOP1_DUR_TICKS = 11;

    static final int ORE_MINE_TICKS = 16;
    static final int REACH_REVEAL_SHATTER_TICK = 22;
    static final int REACH_REVEAL_TICKS = 52;
    static final int REACH_REVEAL_FADE_START_TICK = 42;
    private static final int PSEUDO_CONTINUE_TICKS = 30;
    private static final int REACH_ANNOUNCE_TICKS = 30;
    private static final int REACH_ANNOUNCE_RUSH_TICKS = 20;
    static final int STRUCTURE_SP_TICKS = 100;
    static final int STRUCTURE_SP_RUSH_TICKS = 56;
    static final int STRUCTURE_SP_POST_DWELL_TICKS = 16;
    static final int STRUCTURE_SP_POST_DWELL_RUSH_TICKS = 10;
    static final int PUSH_CHANCE_TICKS = 70;
    static final int PUSH_CHARGE_MAX = 10;
    private static final int MISS_DWELL_TICKS = 16;
    private static final int MISS_DWELL_RUSH_TICKS = 7;
    private static final int MISS_DWELL_PUSH_TICKS = 28;
    private static final int MISS_DWELL_REVIVAL_TICKS = 22;
    private static final int TNT_REVIVAL_TICKS = 44;
    private static final int TNT_EXPLODE_TICK = 20;
    private static final int BONUS_JUDGE_TICKS = 44;
    static final int BONUS_JUDGE_REVEAL_TICK = 24;
    private static final int JACKPOT_INTRO_TICKS = 40;
    static final int BLACKOUT_SILENCE_TICKS = 24;
    static final int BLACKOUT_TOTAL_TICKS = 46;
    static final int SUDDEN_DROP_FLASH_TICKS = 5;
    static final int SUDDEN_DROP_TOTAL_TICKS = 26;
    static final int WARDEN_DARKNESS_PEAK_TICK = 24;
    static final int WARDEN_DARKNESS_TOTAL_TICKS = 40;
    static final int TORCH_SHAKE_END_TICK = 8;
    static final int TORCH_RELIGHT_TICK = 24;
    static final int TORCH_BLACKOUT_TOTAL_TICKS = 38;

    static final double HANDLE_OFFSET_RATIO = 0.36;
    static final double MECH_PIVOT_X = -0.49;
    static final double MECH_PIVOT_Y = 0.1390625;
    static final double HAND_PIVOT_X = 0.1290625;
    static final double HAND_PIVOT_Y = -0.17;
    static final double EDGE_PARTICLE_FORWARD = 0.03;
    private static final double[][] EDGE_SPAWN_POINTS = {
            {-0.36, 0.24},
            {0.26, 0.24},
            {-0.36, -0.18},
            {0.26, -0.18},
            {-0.05, 0.27},
            {-0.05, -0.21}
    };
    private static final int JACKPOT_ROUND_TIMEOUT_TICKS = 180;
    private static final int LT_PROMOTE_TICKS = 46;
    private static final int JACKPOT_END_TICKS = 26;
    private static final int RUSH_RESULT_TICKS = 66;
    private static final int RUSH_RESULT_TNT_TICK = 44;
    static final int YUTIME_ENTRY_TICKS = 44;

    private final Key typeId;
    private final IntSupplier ballsPerMedalSupplier;
    private final @Nullable MessageService messages;
    private final PachinkoBallAnimator animator = new PachinkoBallAnimator();
    private final MiningPachinkoState state;
    private final SlotStats stats;

    private int settingId;
    private boolean debug = false;
    private @Nullable DebugForce debugForce = null;
    private boolean pendingForcedReservePromote = false;
    private long lastLaunchTick = -LAUNCH_INTERVAL_TICKS;
    private long lastLeftWarnSoundTick = -40;

    private boolean prevInputLeft = false;
    private boolean prevInputRight = false;
    private boolean prevInputJump = false;
    private int edgeParticleCursor = 0;

    public enum DebugForce {
        RUSH_ENTRY_3R,
        GOLD_RUSH_6R,
        DIAMOND_LT_10R,
        SAKIBARE_HIT,
        PSEUDO3_HIT,
        TNT_REVIVAL_HIT,
        RESULT_TNT_REVIVAL,
        BLACKOUT_HIT,
        SUDDEN_DROP_HIT,
        WARDEN_DARKNESS_HIT,
        TORCH_BLACKOUT_HIT,
        RESERVE_PROMOTE_HIT,
        P_FLASH_HIT,
        COUNTDOWN_HIT,
        SEVEN_REWRITE_HIT,
        PUSH_MASH_HIT,
        RESERVE_STRIKE_HIT,
        YUTIME_TRIGGER
    }

    public record RenderSnapshot(
            MiningPachinkoState state,
            int settingId,
            List<PachinkoBall> balls,
            boolean denchuOpen,
            boolean attackerOpen
    ) {
    }

    public MiningPachinkoEngine(
            Key typeId,
            int settingId,
            MiningPachinkoState state,
            SlotStats stats,
            IntSupplier ballsPerMedalSupplier
    ) {
        this(typeId, settingId, state, stats, ballsPerMedalSupplier, null);
    }

    public MiningPachinkoEngine(
            Key typeId,
            int settingId,
            MiningPachinkoState state,
            SlotStats stats,
            IntSupplier ballsPerMedalSupplier,
            @Nullable MessageService messages
    ) {
        this.typeId = typeId;
        this.settingId = MiningPachinkoSpec.clampSetting(settingId);
        this.state = state;
        this.stats = stats;
        this.ballsPerMedalSupplier = ballsPerMedalSupplier;
        this.messages = messages;
        if ((state.coin > 0 || state.tray > 0 || state.payOut > 0) && state.lockedBallsPerMedal <= 0) {
            state.lockedBallsPerMedal = Math.max(1, ballsPerMedalSupplier.getAsInt());
        }
        if (stats.statsVersion < SlotStats.STATS_VERSION_BALL_UNITS) {
            if (stats.hasLegacyData()) {
                resetStats();
            }
            stats.statsVersion = SlotStats.STATS_VERSION_BALL_UNITS;
        }
    }

    public synchronized int getBallsPerMedal() {
        if (hasAnyBallBalance()) {
            if (state.lockedBallsPerMedal <= 0) {
                state.lockedBallsPerMedal = Math.max(1, ballsPerMedalSupplier.getAsInt());
            }
            return state.lockedBallsPerMedal;
        }
        state.lockedBallsPerMedal = 0;
        return Math.max(1, ballsPerMedalSupplier.getAsInt());
    }

    private boolean hasAnyBallBalance() {
        return state.coin > 0 || state.tray > 0 || state.payOut > 0 || animator.activeBallCount() > 0;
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
    public String trayCountMessageKey() {
        return "display.tray-count-balls";
    }

    @Override
    public synchronized boolean isSeatedClickButton(int px, int py) {
        MiningPachinkoRenderer.ButtonAction action = MiningPachinkoRenderer.hitTest(px, py);
        if (action == null) {
            return false;
        }
        return switch (action) {
            case LEND_COINS, WITHDRAW_MEDAL, CASHOUT -> true;
            case PUSH_BUTTON -> state.phase == MiningPachinkoState.Phase.PUSH_CHANCE;
        };
    }

    @Override
    public synchronized void onSeatChanged(boolean seated) {
        state.seated = seated;
        if (seated) {
            state.pausedByCancel = false;
        } else {
            state.shooting = false;
            prevInputLeft = false;
            prevInputRight = false;
            prevInputJump = false;
        }
    }

    @Override
    public synchronized void handleSeatInput(boolean left, boolean right, boolean jump, MachineContext context) {
        boolean acted = false;
        if (left && !prevInputLeft) {
            MiningPachinkoState.ShootLane next = state.shootLane.stepLeft();
            if (next != state.shootLane) {
                state.shootLane = next;
                context.playPlayerSound(Key.key("ui.button.click"), 0.7f, 0.85f);
                acted = true;
            }
        }
        if (right && !prevInputRight) {
            MiningPachinkoState.ShootLane next = state.shootLane.stepRight();
            if (next != state.shootLane) {
                state.shootLane = next;
                context.playPlayerSound(Key.key("ui.button.click"), 0.7f, 1.30f);
                acted = true;
            }
        }

        if (jump && !prevInputJump && state.phase == MiningPachinkoState.Phase.PUSH_CHANCE) {
            handlePushAction(context);
            acted = true;
        }

        if (jump) {
            state.pausedByCancel = false;
        }
        if (jump && (state.coin + state.tray) <= 0) {
            if (!prevInputJump) {
                context.playPlayerSound(Key.key("block.note_block.didgeridoo"), 0.9f, 1.0f);
            }
            state.shooting = false;
        } else {
            if (jump && !prevInputJump) {
                acted = true;
            }
            state.shooting = jump;
        }

        if (acted) {
            context.swingHand();
        }

        prevInputLeft = left;
        prevInputRight = right;
        prevInputJump = jump;
    }

    private String overlayMsg(String key, String fallback) {
        return messages != null ? messages.getRaw(key) : fallback;
    }

    @Override
    public synchronized List<OverlayLine> getOverlayLines(long tick) {
        List<OverlayLine> lines = new ArrayList<>(3);

        // 1. Top status banner (numeric/symbolic only)
        Component headerText;
        int headerBg;
        boolean isJackpot = isJackpotPhase();
        if (state.phase == MiningPachinkoState.Phase.RUSH_RESULT
                || state.phase == MiningPachinkoState.Phase.SUDDEN_EVENT) {
            headerText = null;
            headerBg = 0x00000000;
        } else if (isJackpot) {
            NamedTextColor col = switch (state.jackpotBonusType) {
                case DIAMOND_RUSH_10R -> NamedTextColor.AQUA;
                case NETHER_LT_10R -> NamedTextColor.LIGHT_PURPLE;
                case GOLD_RUSH_6R -> NamedTextColor.GOLD;
                default -> NamedTextColor.YELLOW;
            };
            headerText = Component.text("R" + state.jackpotCurrentRound + "/"
                    + state.jackpotTotalRounds + "  +" + state.jackpotTotalPayout, col, TextDecoration.BOLD);
            headerBg = state.jackpotBonusType == MiningPachinkoSpec.BonusType.NETHER_LT_10R ? 0xAA7F1D1D : 0xAA0C4A6E;
        } else if (state.mode == MiningPachinkoSpec.Mode.NETHER_LT) {
            String streakSuffix = overlayMsg("overlay.pachinko-streak-suffix", "連");
            String remPrefix = overlayMsg("overlay.pachinko-remaining-prefix", "残");
            String streak = state.rushStreak > 0 ? " [" + state.rushStreak + streakSuffix + "]" : "";
            boolean tension = state.stRemaining > 0 && state.stRemaining <= MiningPachinkoSpec.ST_LAST_TENSION_SPINS;
            boolean flash = ((tick / 3) % 2 == 0);
            headerText = Component.text(
                    (tension ? "⚠ LT " : "LT ") + remPrefix + state.stRemaining + streak,
                    tension && flash ? NamedTextColor.YELLOW : NamedTextColor.RED,
                    TextDecoration.BOLD
            );
            headerBg = tension && flash ? 0xCC991B1B : 0xBB450A0A;
        } else if (state.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
            String streakSuffix = overlayMsg("overlay.pachinko-streak-suffix", "連");
            String remPrefix = overlayMsg("overlay.pachinko-remaining-prefix", "残");
            String streak = state.rushStreak > 0 ? " [" + state.rushStreak + streakSuffix + "]" : "";
            String ytPrefix = state.yutimeActive ? "YT " : "";
            boolean tension = state.stRemaining > 0 && state.stRemaining <= MiningPachinkoSpec.ST_LAST_TENSION_SPINS;
            boolean flash = ((tick / 3) % 2 == 0);
            headerText = Component.text(
                    (tension ? "⚠ " : "") + ytPrefix + remPrefix + state.stRemaining + streak,
                    tension && flash ? NamedTextColor.RED : (state.yutimeActive ? NamedTextColor.GOLD : NamedTextColor.AQUA),
                    TextDecoration.BOLD
            );
            headerBg = tension && flash ? 0xCC7F1D1D : 0xAA0F172A;
        } else {
            // Normal mode top header is omitted (covered by the data counter above the machine)
            headerText = null;
            headerBg = 0x00000000;
        }
        lines.add(new OverlayLine("header", -0.05, 0.44, 0.035, 0.20f, headerBg, true, headerText));

        // 2. Iconic minimal callouts ONLY (zero explanatory prose)
        Component calloutText = null;
        int calloutBg = 0xCC000000;
        float calloutScale = 0.32f;
        double calloutUp = -0.04;

        if (state.phase == MiningPachinkoState.Phase.SUDDEN_EVENT) {
            // Sudden blackout/surprise events speak purely through visuals, 3D gimmick, and sound
        } else if (state.leftShootWarningTicks > 0 && !isJackpot && state.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
            NamedTextColor warnCol = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.RED;
            calloutText = Component.text("<<<", warnCol, TextDecoration.BOLD);
            calloutBg = 0xDD7F1D1D;
            calloutScale = 0.36f;
            calloutUp = 0.04;
        } else {
            switch (state.phase) {
                case PSEUDO_CONTINUE -> {
                    NamedTextColor col = state.pseudoStep >= 3 ? NamedTextColor.GOLD : NamedTextColor.AQUA;
                    calloutText = Component.text("×" + state.pseudoStep, col, TextDecoration.BOLD);
                    calloutBg = state.pseudoStep >= 3 ? 0xDD92400E : 0xCC0C4A6E;
                    calloutScale = 0.36f;
                    calloutUp = -0.08;
                }
                case PUSH_CHANCE -> {
                    NamedTextColor col = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.WHITE;
                    if (state.pushMashMode) {
                        int pct = Math.min(100, (state.pushCharge * 100) / PUSH_CHARGE_MAX);
                        NamedTextColor tierCol = switch (state.pushAuraTier) {
                            case 4 -> ((tick / 2) % 2 == 0) ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.AQUA;
                            case 3 -> NamedTextColor.GOLD;
                            case 2 -> NamedTextColor.RED;
                            case 1 -> NamedTextColor.GREEN;
                            default -> NamedTextColor.AQUA;
                        };
                        calloutText = Component.text("PUSH! " + pct + "%", tierCol, TextDecoration.BOLD);
                        calloutBg = state.pushAuraTier >= 3 ? 0xDD92400E : 0xDDDC2626;
                    } else {
                        calloutText = Component.text("PUSH", col, TextDecoration.BOLD);
                        calloutBg = 0xDDDC2626;
                    }
                    calloutScale = 0.35f;
                    calloutUp = -0.10;
                }
                case BONUS_JUDGE -> {
                    if (state.phaseTicks >= BONUS_JUDGE_REVEAL_TICK) {
                        boolean isDiamond = state.currentSpinBonus == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
                        calloutText = Component.text(
                                isDiamond ? "10R" : "6R",
                                isDiamond ? NamedTextColor.AQUA : NamedTextColor.GOLD,
                                TextDecoration.BOLD
                        );
                        calloutBg = isDiamond ? 0xDD0369A1 : 0xDD92400E;
                        calloutScale = 0.38f;
                        calloutUp = 0.0;
                    }
                }
                case LT_PROMOTE -> {
                    NamedTextColor col = ((tick / 2) % 2 == 0) ? NamedTextColor.RED : NamedTextColor.GOLD;
                    calloutText = Component.text("LT", col, TextDecoration.BOLD);
                    calloutBg = 0xDD7F1D1D;
                    calloutScale = 0.40f;
                    calloutUp = 0.02;
                }
                case YUTIME_ENTRY -> {
                    NamedTextColor col = ((tick / 2) % 2 == 0) ? NamedTextColor.GOLD : NamedTextColor.AQUA;
                    calloutText = Component.text("YUTIME", col, TextDecoration.BOLD);
                    calloutBg = 0xDD0C4A6E;
                    calloutScale = 0.36f;
                    calloutUp = 0.02;
                }
                case RUSH_RESULT -> {
                    int streak = Math.max(1, state.rushStreak);
                    String payoutStr = String.format("%,d", state.rushTotalPayout);
                    calloutText = Component.text(
                                    streak + overlayMsg("overlay.pachinko-streak-suffix", "連"),
                                    streak <= 1 ? NamedTextColor.GRAY : NamedTextColor.GOLD,
                                    TextDecoration.BOLD
                            )
                            .append(Component.newline())
                            .append(Component.text("+" + payoutStr, NamedTextColor.YELLOW, TextDecoration.BOLD));
                    calloutBg = streak <= 1 ? 0xCC18181B : 0xCC78350F;
                    calloutScale = 0.32f;
                    calloutUp = 0.02;
                }
                default -> {
                }
            }
        }
        boolean needRightShoot = (isJackpot || state.mode.isRush())
                && state.phase != MiningPachinkoState.Phase.JACKPOT_END
                && state.phase != MiningPachinkoState.Phase.RUSH_RESULT
                && state.phase != MiningPachinkoState.Phase.SUDDEN_EVENT;
        if (calloutText == null && needRightShoot
                && state.shootLane == MiningPachinkoState.ShootLane.LEFT) {
            NamedTextColor col = ((tick / 3) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.GOLD;
            calloutText = Component.text(">>>", col, TextDecoration.BOLD);
            calloutBg = 0xDD991B1B;
            calloutScale = 0.36f;
            calloutUp = 0.10;
        }
        lines.add(new OverlayLine("callout", -0.05, calloutUp, 0.055, calloutScale, calloutBg, true, calloutText));

        // 3. Bottom HUD
        String laneLabel = state.shootLane == MiningPachinkoState.ShootLane.RIGHT
                ? overlayMsg("overlay.pachinko-lane-right", "右")
                : overlayMsg("overlay.pachinko-lane-left", "左");
        NamedTextColor laneColor = state.shootLane == MiningPachinkoState.ShootLane.RIGHT
                ? NamedTextColor.RED : NamedTextColor.AQUA;
        Component hudLine1 = Component.text(overlayMsg("overlay.pachinko-balls-prefix", "玉:") + state.coin + " ", NamedTextColor.WHITE, TextDecoration.BOLD)
                .append(Component.text("[" + laneLabel + "]", laneColor, TextDecoration.BOLD))
                .append(state.shooting
                        ? Component.text(" ●", NamedTextColor.GREEN, TextDecoration.BOLD)
                        : Component.empty());
        Component hudLine2 = state.seated
                ? Component.text("[A/D] [SPACE] [SHIFT]", NamedTextColor.GRAY)
                : Component.text(overlayMsg("overlay.pachinko-seat-prompt", "右クリックで着席"), NamedTextColor.GRAY);
        lines.add(new OverlayLine("hud", -0.05, -0.44, 0.04, 0.18f, 0x880F172A, true,
                hudLine1.append(Component.newline()).append(hudLine2)));

        return lines;
    }

    @Override
    public synchronized List<OverlayItem> getOverlayItems(long tick) {
        List<OverlayItem> items = new ArrayList<>();
        float spinYaw = (float) ((tick % 40) * (Math.PI * 2.0 / 40.0));

        // 1. Luxury Top-Left Pickaxe Mechanism (pivots around handle at left edge; retreats once pickaxeDropTicks == 0)
        boolean swingingDown = state.pickaxeDropTicks > 0;
        boolean pseudoSwing = !swingingDown
                && state.phase == MiningPachinkoState.Phase.PSEUDO_CONTINUE
                && state.phaseTicks < 14;

        // Role separation: pickaxe_mech is a fixed luxury cabinet gimmick (Diamond in Normal, Netherite in RUSH/LT)
        String mechItemKey = state.mode.isRush()
                ? MiningPachinkoSpec.PickaxeTier.NETHERITE.itemKey()
                : MiningPachinkoSpec.PickaxeTier.DIAMOND.itemKey();
        boolean mechGlint = state.mode.isRush() || state.sakibareFlashTicks > 0 || state.pFlashTicks > 0 || state.reserveStrikeTicks > 0 || state.phase == MiningPachinkoState.Phase.YUTIME_ENTRY || swingingDown || pseudoSwing;

        double pz;
        float scale;
        float rollRadians;
        if (swingingDown) {
            // Crisp one-shot slam swinging around handle pivot into LCD (zero wobble), retreats when pickaxeDropTicks == 0
            pz = 0.12;
            scale = 0.58f;
            rollRadians = -1.05f;
        } else if (pseudoSwing) {
            // Mid-screen strike for pseudo-continue around handle pivot
            pz = 0.11;
            scale = 0.54f;
            rollRadians = -0.78f;
        } else if (state.sakibareFlashTicks > 0) {
            // Cocked alert pose near left edge with glint
            pz = 0.10;
            scale = 0.50f;
            rollRadians = 0.20f;
        } else {
            // Resting cleanly at left edge (~75 deg upright), handle-pivoted, zero wobble
            pz = 0.07;
            scale = 0.46f;
            rollRadians = 0.52f;
        }
        double[] mechCenter = handlePivotCenter(MECH_PIVOT_X, MECH_PIVOT_Y, scale, rollRadians);
        items.add(new OverlayItem("pickaxe_mech", mechCenter[0], mechCenter[1], pz, scale, 0f, rollRadians, mechItemKey, mechGlint));

        // 1b. 3D Hand Pickaxe inside LCD bottom-right, rotating cleanly around its handle end
        boolean fastDigging = state.phase == MiningPachinkoState.Phase.JACKPOT_ROUND;
        boolean digging = fastDigging
                || state.phase == MiningPachinkoState.Phase.MINING_SPIN
                || (state.phase == MiningPachinkoState.Phase.ORE_MINE && state.tunnelAdvanceTicks == 0)
                || (state.phase == MiningPachinkoState.Phase.STRUCTURE_SP && state.pickaxeDropTicks == 0)
                || state.phase == MiningPachinkoState.Phase.PSEUDO_CONTINUE;
        double digSpeed = fastDigging ? 1.55 : 0.90;
        double digWave = digging ? Math.sin(tick * digSpeed) : 0.0;
        float handScale = 0.22f;
        float handRoll = (float) (0.30 + (digging ? digWave * 0.58 : 0.0));
        double[] handCenter = handlePivotCenter(HAND_PIVOT_X, HAND_PIVOT_Y, handScale, handRoll);
        double hz = 0.05 + (digging ? Math.max(0.0, digWave) * 0.015 : 0.0);
        items.add(new OverlayItem("hand_pickaxe", handCenter[0], handCenter[1], hz, handScale, -0.30f, handRoll,
                state.currentPickaxe.itemKey(), state.currentPickaxe.glint()));

        // 2. TNT 3D display during TNT_REVIVAL fuse phase
        if (state.phase == MiningPachinkoState.Phase.TNT_REVIVAL && state.phaseTicks < TNT_EXPLODE_TICK) {
            float pulse = 0.30f + ((state.phaseTicks % 4 < 2) ? 0.08f : 0.0f);
            items.add(new OverlayItem("tnt_revival", -0.05, -0.04, 0.15, pulse, spinYaw, "tnt", state.phaseTicks % 4 < 2));
        }

        // 3. Reward ore 3D display during bonus judge / jackpot / LT promote / sudden event reveal
        if (state.phase == MiningPachinkoState.Phase.LT_PROMOTE
                || state.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                || (state.phase == MiningPachinkoState.Phase.BONUS_JUDGE && state.phaseTicks >= BONUS_JUDGE_REVEAL_TICK)
                || isSuddenEventRevealedJackpot()) {
            String oreKey = switch (state.jackpotBonusType != MiningPachinkoSpec.BonusType.NONE
                    ? state.jackpotBonusType : state.currentSpinBonus) {
                case NETHER_LT_10R -> "netherite_scrap";
                case DIAMOND_RUSH_10R -> "diamond";
                case GOLD_RUSH_6R -> "gold_ingot";
                default -> state.currentOre.itemKey();
            };
            items.add(new OverlayItem("bonus_ore", 0.22, -0.10, 0.13, 0.28f, -spinYaw, oreKey, true));
        }

        return items;
    }

    private boolean isSuddenEventRevealedJackpot() {
        if (state.phase != MiningPachinkoState.Phase.SUDDEN_EVENT || !state.currentSpinJackpot) {
            return false;
        }
        return switch (state.currentSuddenEvent) {
            case BLACKOUT -> state.phaseTicks >= BLACKOUT_SILENCE_TICKS;
            case SUDDEN_DROP -> state.phaseTicks >= SUDDEN_DROP_FLASH_TICKS;
            case WARDEN_DARKNESS -> state.phaseTicks >= WARDEN_DARKNESS_PEAK_TICK;
            case TORCH_BLACKOUT -> state.phaseTicks >= TORCH_RELIGHT_TICK;
            case NONE -> false;
        };
    }

    /**
     * Computes ItemDisplay entity center so a Minecraft pickaxe sprite (handle at bottom-left
     * {@code (-0.36*scale, -0.36*scale)}) rotates cleanly around fixed handle pivot {@code (pivotX, pivotY)}.
     */
    static double[] handlePivotCenter(double pivotX, double pivotY, float scale, float rollRadians) {
        double h = HANDLE_OFFSET_RATIO * scale;
        double c = Math.cos(rollRadians);
        double s = Math.sin(rollRadians);
        return new double[]{
                pivotX + h * (c - s),
                pivotY + h * (s + c)
        };
    }

    @Override
    public synchronized SlotStatus getStatus() {
        if (state.phase == MiningPachinkoState.Phase.IDLE
                && state.hesoReserves.isEmpty()
                && state.denchuReserves.isEmpty()
                && animator.activeBallCount() == 0
                && !state.shooting
                && state.payOut == 0) {
            return SlotStatus.IDLE;
        }
        return SlotStatus.PLAYING;
    }

    @Override
    public synchronized int getSettingId() {
        return settingId;
    }

    @Override
    public synchronized int setSettingId(int settingId) {
        this.settingId = MiningPachinkoSpec.clampSetting(settingId);
        return this.settingId;
    }

    @Override
    public synchronized void nextSetting() {
        this.settingId = (this.settingId % MiningPachinkoSpec.MAX_SETTING) + 1;
    }

    @Override
    public int getMaxSetting() {
        return MiningPachinkoSpec.MAX_SETTING;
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
        h = mixFp(h, settingId);
        h = mixFp(h, isDenchuOpen() ? 1L : 0L);
        h = mixFp(h, isAttackerOpen() ? 1L : 0L);
        h = mixFp(h, state.mode.ordinal());
        h = mixFp(h, state.phase.ordinal());
        h = mixFp(h, state.phaseTicks);
        h = mixFp(h, state.stRemaining);
        h = mixFp(h, state.rushStreak);
        h = mixFp(h, state.depthY);
        h = mixFp(h, state.activeBiome.ordinal());
        h = mixFp(h, state.shootLane.ordinal());
        h = mixFp(h, state.shooting ? 1L : 0L);
        h = mixFp(h, state.leftShootWarningTicks);
        h = mixFp(h, state.rightShootGuideTicks);
        h = mixFp(h, state.sakibareFlashTicks);
        h = mixFp(h, state.pickaxeDropTicks);
        h = mixFp(h, state.tntExplosionFlashTicks);
        h = mixFp(h, state.pushFlashTicks);
        h = mixFp(h, state.tunnelAdvanceTicks);
        h = mixFp(h, state.sceneRevealTicks);
        h = mixFp(h, state.reserveStrikeTicks);
        h = mixFp(h, state.digitRewriteFlashTicks);
        h = mixFp(h, state.pFlashTicks);
        h = mixFp(h, state.hesoReserves.size());
        h = mixFp(h, state.denchuReserves.size());
        for (int i = 0; i < 3; i++) {
            h = mixFp(h, state.displayDigits[i]);
            h = mixFp(h, Double.doubleToRawLongBits(state.reelOffset[i]));
        }
        List<net.sabafly.slotmachine.slot.pachinko.PachinkoBall> balls = animator.getBalls();
        h = mixFp(h, balls.size());
        for (int i = 0; i < balls.size(); i++) {
            net.sabafly.slotmachine.slot.pachinko.PachinkoBall b = balls.get(i);
            h = mixFp(h, Math.round(b.x));
            h = mixFp(h, Math.round(b.y));
        }
        // Windmill rotates continuously on board art
        h = mixFp(h, tick % 36L);
        if (state.phase != MiningPachinkoState.Phase.IDLE
                || state.leftShootWarningTicks > 0
                || state.sakibareFlashTicks > 0
                || isAttackerOpen()
                || state.mode.isRush()) {
            h = mixFp(h, tick);
        }
        h = mixFp(h, debug ? 1L : 0L);
        if (debug) {
            String flag = getDebugFlagName();
            h = mixFp(h, flag != null ? flag.hashCode() : 0L);
        }
        return h;
    }

    private static long mixFp(long h, long value) {
        h ^= value + 0x9E3779B97F4A7C15L + (h << 6) + (h >>> 2);
        return h;
    }

    private long currentHeldMedals() {
        return state.coin + state.tray + state.payOut + animator.activeBallCount();
    }

    @Override
    public boolean isBallCurrency() {
        return true;
    }

    @Override
    public int getDataCounterPageCount() {
        return 3;
    }

    @Override
    public synchronized long getGamesSinceLastBonus() {
        return state.gamesSinceLastBonus;
    }

    @Override
    public synchronized boolean isBonusActiveForChart() {
        return isJackpotPhase() || state.phase == MiningPachinkoState.Phase.BONUS_JUDGE;
    }

    @Override
    public synchronized long getNetProfitMedals() {
        return (stats.totalPayOut + currentHeldMedals()) - stats.totalPayIn - stats.baselineMedals;
    }

    @Override
    public synchronized void resetStats() {
        stats.reset(currentHeldMedals());
    }

    @Override
    public synchronized void addPayout(long amount) {
        if (amount > 0) {
            int rate = getBallsPerMedal();
            state.lockedBallsPerMedal = rate;
            state.payOut += amount;
        }
    }

    @Override
    public synchronized void addMedals(long medals) {
        if (medals > 0) {
            int rate = getBallsPerMedal();
            state.lockedBallsPerMedal = rate;
            state.payOut += medals * rate;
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

        long totalBalls = state.coin + state.tray;
        long trayDeducted = state.tray;
        long creditDeducted = state.coin;

        state.tray = 0;
        state.coin = 0;
        state.lockedBallsPerMedal = 0;
        if (totalBalls > 0) {
            stats.totalPayOut += totalBalls;
        }
        return new CashoutResult(totalBalls, creditDeducted, trayDeducted, state.gameCount);
    }

    @Override
    public synchronized void restoreCashedOutCoins(long creditAmount, long trayAmount) {
        long restoredBalls = Math.max(0L, creditAmount) + Math.max(0L, trayAmount);
        restoreCashedOutCoins(creditAmount, trayAmount, restoredBalls);
    }

    @Override
    public synchronized void restoreCashedOutCoins(long creditAmount, long trayAmount, long cashedOutMedals) {
        if (creditAmount > 0) {
            state.coin += creditAmount;
        }
        if (trayAmount > 0) {
            state.tray += trayAmount;
        }
        if (cashedOutMedals > 0) {
            stats.totalPayOut = Math.max(0L, stats.totalPayOut - cashedOutMedals);
        }
    }

    @Override
    public synchronized void cancelPlay() {
        boolean finishEndedRush = state.phase == MiningPachinkoState.Phase.RUSH_RESULT
                || (state.mode.isRush() && state.stRemaining <= 0);
        state.shooting = false;
        state.pausedByCancel = true;
        state.currentSpinConsumesSt = false;
        animator.clearBalls();
        state.pushMissDwell = false;
        state.phase = MiningPachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.digestingReserveColor = null;
        state.pseudoStep = 0;
        state.pseudoTarget = 0;
        state.currentSpinJackpot = false;
        state.currentSpinReach = false;
        state.currentSpinSakibare = false;
        state.currentSpinTntRevival = false;
        state.currentSpinHasPush = false;
        state.resultTntRevival = false;
        state.sakibareFlashTicks = 0;
        state.pickaxeDropTicks = 0;
        state.tntExplosionFlashTicks = 0;
        state.pushFlashTicks = 0;
        state.leftShootWarningTicks = 0;
        state.rightShootGuideTicks = 0;
        state.pushMissDwell = false;
        state.tunnelAdvanceTicks = 0;
        state.sceneRevealTicks = 0;
        state.doubleReach = false;
        resetSpinExcitementState();
        state.reelStopped = new boolean[]{true, true, true};
        state.reelStopping = new boolean[]{false, false, false};
        state.jackpotTotalRounds = 0;
        state.jackpotCurrentRound = 0;
        state.jackpotRoundBalls = 0;
        if (finishEndedRush) {
            state.mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
            state.stRemaining = 0;
            state.yutimeActive = false;
            state.yutimeNormalSpins = 0;
            state.rushStreak = 0;
            state.rushTotalPayout = 0;
            state.depthY = MiningPachinkoState.defaultDepthForMode(MiningPachinkoSpec.Mode.OVERWORLD_NORMAL);
        }
    }

    @Override
    public synchronized void resetRam() {
        animator.clearBalls();
        state.coin = 0;
        state.tray = 0;
        state.payOut = 0;
        state.gameCount = 0;
        state.gamesSinceLastBonus = 0;
        state.yutimeNormalSpins = 0;
        state.yutimeActive = false;
        state.shooting = false;
        state.shootLane = MiningPachinkoState.ShootLane.LEFT;
        state.mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
        state.stRemaining = 0;
        state.rushStreak = 0;
        state.rushTotalPayout = 0;
        state.resultTntRevival = false;
        state.lockedBallsPerMedal = 0;
        state.currentSpinConsumesSt = false;
        state.pausedByCancel = false;
        state.depthY = MiningPachinkoState.defaultDepthForMode(MiningPachinkoSpec.Mode.OVERWORLD_NORMAL);
        state.activeBiome = MiningPachinkoSpec.CaveBiome.NONE;
        state.biomeRemainingSpins = 0;
        state.hesoReserves.clear();
        state.denchuReserves.clear();
        state.phase = MiningPachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.digestingReserveColor = null;
        state.currentPickaxe = MiningPachinkoSpec.PickaxeTier.STONE;
        state.currentStructure = MiningPachinkoSpec.StructureReach.NONE;
        state.currentOre = MiningPachinkoSpec.OreResult.STONE;
        state.currentSpinBonus = MiningPachinkoSpec.BonusType.NONE;
        state.jackpotBonusType = MiningPachinkoSpec.BonusType.NONE;
        state.pseudoStep = 0;
        state.pseudoTarget = 0;
        state.sakibareFlashTicks = 0;
        state.pickaxeDropTicks = 0;
        state.tntExplosionFlashTicks = 0;
        state.pushFlashTicks = 0;
        state.leftShootWarningTicks = 0;
        state.rightShootGuideTicks = 0;
        state.pushMissDwell = false;
        state.tunnelAdvanceTicks = 0;
        state.sceneRevealTicks = 0;
        state.doubleReach = false;
        resetSpinExcitementState();
        state.randomizeInitialReels(ThreadLocalRandom.current());
        stats.reset(0L);
    }

    @Override
    public synchronized @Nullable String getDebugFlagName() {
        return debugForce != null ? debugForce.name() : null;
    }

    @Override
    public synchronized void nextDebugFlag() {
        DebugForce[] values = DebugForce.values();
        if (debugForce == null) {
            debugForce = values[0];
        } else {
            int idx = debugForce.ordinal() + 1;
            debugForce = idx < values.length ? values[idx] : null;
        }
    }

    public synchronized void setDebugForce(@Nullable DebugForce force) {
        this.debugForce = force;
    }

    @Override
    public synchronized void onLoad(MachineContext context) {
        if (state.mode == MiningPachinkoSpec.Mode.NETHER_LT
                || (isJackpotOrJudgePhase() && state.jackpotBonusType == MiningPachinkoSpec.BonusType.NETHER_LT_10R)) {
            startNetherLtBgm(context);
        } else if (state.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH || isJackpotOrJudgePhase()) {
            startDeepslateBgm(context);
        }
    }

    @Override
    public synchronized boolean needsHighFrameRate() {
        return false;
    }

    @Override
    public synchronized void tick(long tick, long nowMs, MachineContext context) {
        tickWithRandom(tick, ThreadLocalRandom.current(), context);
    }

    public synchronized void tickWithRandom(long tick, RandomGenerator rng, MachineContext context) {
        // 1. Drain payOut into upper tray / lower tray
        if (state.payOut > 0) {
            long transfer = Math.min(state.payOut, 5L);
            state.payOut -= transfer;
            long space = Math.max(0L, MiningPachinkoSpec.MAX_UPPER_TRAY - state.coin);
            long toUpper = Math.min(transfer, space);
            state.coin += toUpper;
            state.tray += (transfer - toUpper);
        }
        // Top up upper tray from lower tray
        if (state.coin < MiningPachinkoSpec.MAX_UPPER_TRAY && state.tray > 0) {
            long move = Math.min(state.tray, Math.min(5L, MiningPachinkoSpec.MAX_UPPER_TRAY - state.coin));
            state.tray -= move;
            state.coin += move;
        }

        // 2. Decrement visual timers
        if (state.sakibareFlashTicks > 0) state.sakibareFlashTicks--;
        if (state.pickaxeDropTicks > 0) state.pickaxeDropTicks--;
        if (state.tntExplosionFlashTicks > 0) state.tntExplosionFlashTicks--;
        if (state.pushFlashTicks > 0) state.pushFlashTicks--;
        if (state.leftShootWarningTicks > 0) state.leftShootWarningTicks--;
        if (state.rightShootGuideTicks > 0) state.rightShootGuideTicks--;
        if (state.tunnelAdvanceTicks > 0) state.tunnelAdvanceTicks--;
        if (state.sceneRevealTicks > 0) state.sceneRevealTicks--;
        if (state.reserveStrikeTicks > 0) state.reserveStrikeTicks--;
        if (state.digitRewriteFlashTicks > 0) state.digitRewriteFlashTicks--;
        if (state.pFlashTicks > 0) state.pFlashTicks--;

        // 3. Auto-launch ball while shooting
        if (state.shooting && (tick - lastLaunchTick) >= LAUNCH_INTERVAL_TICKS) {
            if (state.coin > 0 || state.tray > 0) {
                PachinkoState.ShootLane lane = state.shootLane == MiningPachinkoState.ShootLane.RIGHT
                        ? PachinkoState.ShootLane.RIGHT : PachinkoState.ShootLane.LEFT;
                boolean launchedInNormal = state.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL && !isJackpotPhase();
                if (animator.launchBall(lane, settingId, isDenchuOpen(), isAttackerOpen(), rng, launchedInNormal)) {
                    if (state.coin > 0) {
                        state.coin--;
                    } else {
                        state.tray--;
                    }
                    if (launchedInNormal) {
                        stats.normalBallsSpent++;
                    }
                    lastLaunchTick = tick;
                    context.playSound(SlotSound.PACHINKO_LAUNCH);

                    // Warn if shooting right during normal mode
                    if (state.shootLane == MiningPachinkoState.ShootLane.RIGHT
                            && state.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
                            && !isJackpotPhase()) {
                        state.leftShootWarningTicks = 30;
                        if (tick - lastLeftWarnSoundTick >= 40) {
                            context.playSound(SlotSound.PACHINKO_LEFT_WARN);
                            lastLeftWarnSoundTick = tick;
                        }
                    }
                }
            } else {
                state.shooting = false;
            }
        }

        // 4. Advance ball physics & handle pocket hits
        List<PachinkoBallAnimator.BallHit> hits = animator.stepTickHits();
        for (PachinkoBallAnimator.BallHit hit : hits) {
            handleBallHit(hit, rng, context);
        }

        // 5. Advance state machine
        advancePhase(rng, context);
    }

    private void handleBallHit(PachinkoBallAnimator.BallHit hit, RandomGenerator rng, MachineContext context) {
        switch (hit.type()) {
            case HESO -> {
                addBalls(MiningPachinkoSpec.HESO_PAYOUT);
                if (state.hesoReserves.size() < MiningPachinkoSpec.MAX_RESERVES) {
                    MiningPachinkoStaging.ReserveEntry entry = drawAndStageReserve(rng, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL)
                            .withCountedForRate(hit.launchedInNormal());
                    state.hesoReserves.add(entry);
                    context.playSound(entry.color().isHot() ? SlotSound.PACHINKO_RESERVE_HOT : SlotSound.PACHINKO_POCKET);
                    triggerSakibareIfPresent(entry, context);
                    maybeTriggerExplosionReservePromote(state.hesoReserves, rng, context);
                } else {
                    context.playSound(SlotSound.PACHINKO_POCKET);
                }
            }
            case DENCHU -> {
                addBalls(MiningPachinkoSpec.DENCHU_PAYOUT);
                if (isDenchuOpen() && state.denchuReserves.size() < MiningPachinkoSpec.MAX_RESERVES) {
                    MiningPachinkoStaging.ReserveEntry entry = drawAndStageReserve(rng, state.mode);
                    state.denchuReserves.add(entry);
                    context.playSound(entry.color().isHot() ? SlotSound.PACHINKO_RESERVE_HOT : SlotSound.PACHINKO_POCKET);
                    triggerSakibareIfPresent(entry, context);
                    maybeTriggerExplosionReservePromote(state.denchuReserves, rng, context);
                } else {
                    context.playSound(SlotSound.PACHINKO_POCKET);
                }
            }
            case ATTACKER -> {
                if (state.phase == MiningPachinkoState.Phase.JACKPOT_ROUND) {
                    addBalls(MiningPachinkoSpec.ATTACKER_PAYOUT);
                    state.jackpotRoundBalls++;
                    stats.totalBonusPayOut += MiningPachinkoSpec.ATTACKER_PAYOUT;
                    state.jackpotTotalPayout += MiningPachinkoSpec.ATTACKER_PAYOUT;
                    state.rushTotalPayout += MiningPachinkoSpec.ATTACKER_PAYOUT;
                    context.playSound(SlotSound.PACHINKO_ATTACKER);
                    context.playSound((state.jackpotRoundBalls % 2 == 1)
                            ? SlotSound.MINING_XP_PICKUP
                            : SlotSound.MINING_ITEM_PICKUP);
                    if (state.jackpotRoundBalls >= MiningPachinkoSpec.ATTACKER_BALLS_PER_ROUND) {
                        advanceJackpotRound(context);
                    }
                }
            }
            case OUT -> {
            }
        }
    }

    private void triggerSakibareIfPresent(MiningPachinkoStaging.ReserveEntry entry, MachineContext context) {
        if (!entry.sakibare()) {
            return;
        }
        state.sakibareFlashTicks = 30;
        state.pickaxeDropTicks = 18;
        context.playSound(SlotSound.MINING_SAKIBARE);
        spawnEdgeParticle(context, "flame", 12, 0.12, 0.03);
        spawnEdgeParticle(context, "electric_spark", 12, 0.14, 0.04);
        spawnEdgeParticle(context, "crit", 12, 0.14, 0.04);
        spawnEdgeParticle(context, "campfire_cosy_smoke", 6, 0.10, 0.02);
    }

    private void maybeTriggerExplosionReservePromote(
            List<MiningPachinkoStaging.ReserveEntry> reserves,
            RandomGenerator rng,
            MachineContext context
    ) {
        if (reserves.isEmpty()) {
            pendingForcedReservePromote = false;
            return;
        }
        int idx = reserves.size() - 1;
        MiningPachinkoStaging.ReserveEntry entry = reserves.get(idx);
        boolean forced = pendingForcedReservePromote;
        pendingForcedReservePromote = false;

        if (!forced && entry.sakibare()) {
            return;
        }

        MiningPachinkoStaging.ReserveColor jackpotCap = entry.bonusType() == MiningPachinkoSpec.BonusType.NETHER_LT_10R
                ? MiningPachinkoStaging.ReserveColor.RAINBOW
                : MiningPachinkoStaging.ReserveColor.GOLD;
        if ((forced || entry.jackpot()) && entry.color().ordinal() >= jackpotCap.ordinal()) {
            return;
        }

        boolean trigger;
        if (forced) {
            trigger = true;
        } else if (entry.jackpot()) {
            trigger = rng.nextDouble() < 0.22;
        } else {
            trigger = rng.nextDouble() < 0.035;
        }
        if (!trigger) {
            return;
        }

        // Explosion sound + flash signals a reserve-promotion chance (may promote 1-2 tiers or gase on miss)
        state.tntExplosionFlashTicks = Math.max(state.tntExplosionFlashTicks, 10);
        context.playSound(SlotSound.MINING_RESERVE_PROMOTE_EXPLODE);
        spawnEdgeParticle(context, "explosion", 4, 0.14, 0.02);
        spawnEdgeParticle(context, "flame", 10, 0.12, 0.03);

        MiningPachinkoStaging.ReserveColor promoted = entry.color();
        if (forced || entry.jackpot()) {
            int steps = (forced || rng.nextDouble() < 0.55) ? 2 : 1;
            promoted = entry.color().promote(steps, jackpotCap);
        } else if (rng.nextDouble() < 0.55) {
            // Miss promotion: 55% upgrades 1 step (capped at GREEN, rare RED), 45% gase (no color change)
            MiningPachinkoStaging.ReserveColor cap = rng.nextDouble() < 0.15
                    ? MiningPachinkoStaging.ReserveColor.RED
                    : MiningPachinkoStaging.ReserveColor.GREEN;
            promoted = entry.color().promote(1, cap);
        }

        if (promoted != entry.color()) {
            reserves.set(idx, entry.withColor(promoted));
            if (promoted.isHot() && !entry.color().isHot()) {
                context.playSound(SlotSound.PACHINKO_RESERVE_HOT);
            }
        }
    }

    private MiningPachinkoStaging.ReserveEntry drawAndStageReserve(RandomGenerator rng, MiningPachinkoSpec.Mode drawMode) {
        if (debugForce != null) {
            DebugForce f = debugForce;
            if (f != DebugForce.RESULT_TNT_REVIVAL) {
                debugForce = null;
                return buildForcedReserve(f, drawMode);
            }
            if (drawMode.isRush()) {
                return buildForcedReserve(f, drawMode);
            }
        }
        MiningPachinkoSpec.SpinResult result = MiningPachinkoSpec.drawSpin(rng, drawMode);
        return MiningPachinkoStaging.buildReserveEntry(rng, result, drawMode);
    }

    private MiningPachinkoStaging.ReserveEntry buildForcedReserve(DebugForce force, MiningPachinkoSpec.Mode drawMode) {
        return switch (force) {
            case RUSH_ENTRY_3R -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R,
                    MiningPachinkoStaging.ReserveColor.RED, false, 2,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.LUSH_CAVE,
                    MiningPachinkoSpec.StructureReach.RUINED_PORTAL, MiningPachinkoSpec.OreResult.DIAMOND,
                    true, false, 7, drawMode
            );
            case GOLD_RUSH_6R -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, MiningPachinkoSpec.BonusType.GOLD_RUSH_6R,
                    MiningPachinkoStaging.ReserveColor.GOLD, false, 1,
                    MiningPachinkoSpec.PickaxeTier.GOLDEN, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.MINESHAFT, MiningPachinkoSpec.OreResult.GOLD,
                    true, false, 5, MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
            );
            case DIAMOND_LT_10R -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R,
                    MiningPachinkoStaging.ReserveColor.RAINBOW, true, 3,
                    MiningPachinkoSpec.PickaxeTier.NETHERITE, MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE,
                    MiningPachinkoSpec.StructureReach.ANCIENT_CITY, MiningPachinkoSpec.OreResult.DIAMOND,
                    true, false, 7, MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
            );
            case SAKIBARE_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, drawMode == MiningPachinkoSpec.Mode.NETHER_LT
                            ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                            : (drawMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                            ? MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                            : MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R),
                    MiningPachinkoStaging.ReserveColor.RED, true, 2,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.AMETHYST_GEODE,
                    MiningPachinkoSpec.StructureReach.ANCIENT_CITY, MiningPachinkoSpec.OreResult.DIAMOND,
                    true, false, 7, drawMode
            );
            case PSEUDO3_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R,
                    MiningPachinkoStaging.ReserveColor.GOLD, false, 3,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.LUSH_CAVE,
                    MiningPachinkoSpec.StructureReach.ANCIENT_CITY, MiningPachinkoSpec.OreResult.DIAMOND,
                    true, false, 7, drawMode
            );
            case TNT_REVIVAL_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, drawMode == MiningPachinkoSpec.Mode.NETHER_LT
                            ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                            : (drawMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                            ? MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                            : MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R),
                    MiningPachinkoStaging.ReserveColor.RED, false, 2,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.MINESHAFT, MiningPachinkoSpec.OreResult.DIAMOND,
                    false, true, 7, drawMode
            );
            case RESULT_TNT_REVIVAL -> new MiningPachinkoStaging.ReserveEntry(
                    false, false, MiningPachinkoSpec.BonusType.NONE,
                    MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                    MiningPachinkoSpec.PickaxeTier.IRON, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                    false, false, 3, drawMode
            );
            case BLACKOUT_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, drawMode == MiningPachinkoSpec.Mode.NETHER_LT
                            ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                            : (drawMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                            ? MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                            : MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R),
                    MiningPachinkoStaging.ReserveColor.RAINBOW, false, 0,
                    MiningPachinkoSpec.PickaxeTier.NETHERITE, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.DIAMOND,
                    false, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.BLACKOUT
            );
            case SUDDEN_DROP_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, drawMode == MiningPachinkoSpec.Mode.NETHER_LT
                            ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                            : (drawMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                            ? MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                            : MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R),
                    MiningPachinkoStaging.ReserveColor.GOLD, false, 0,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.DIAMOND,
                    false, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.SUDDEN_DROP
            );
            case WARDEN_DARKNESS_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, drawMode == MiningPachinkoSpec.Mode.NETHER_LT
                            ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                            : (drawMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                            ? MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                            : MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R),
                    MiningPachinkoStaging.ReserveColor.RED, false, 0,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.DIAMOND,
                    false, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.WARDEN_DARKNESS
            );
            case TORCH_BLACKOUT_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, drawMode == MiningPachinkoSpec.Mode.NETHER_LT
                            ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                            : (drawMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                            ? MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                            : MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R),
                    MiningPachinkoStaging.ReserveColor.GOLD, false, 0,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.DIAMOND,
                    false, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.TORCH_BLACKOUT
            );
            case RESERVE_PROMOTE_HIT -> {
                pendingForcedReservePromote = true;
                yield new MiningPachinkoStaging.ReserveEntry(
                        true, true, drawMode == MiningPachinkoSpec.Mode.NETHER_LT
                                ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                                : (drawMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                                ? MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                                : MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R),
                        MiningPachinkoStaging.ReserveColor.BLUE, false, 0,
                        MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                        MiningPachinkoSpec.StructureReach.MINESHAFT, MiningPachinkoSpec.OreResult.GOLD,
                        false, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.NONE
                );
            }
            case P_FLASH_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, forcedBonusForMode(drawMode),
                    MiningPachinkoStaging.ReserveColor.GOLD, false, 1,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.ANCIENT_CITY, MiningPachinkoSpec.OreResult.DIAMOND,
                    false, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.NONE,
                    false, false, null, false, false, false, true
            );
            case COUNTDOWN_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, forcedBonusForMode(drawMode),
                    MiningPachinkoStaging.ReserveColor.RED, false, 1,
                    MiningPachinkoSpec.PickaxeTier.GOLDEN, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.RUINED_PORTAL, MiningPachinkoSpec.OreResult.DIAMOND,
                    true, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.NONE,
                    true, true, null, false, false, false, false
            );
            case SEVEN_REWRITE_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, forcedBonusForMode(drawMode),
                    MiningPachinkoStaging.ReserveColor.RED, false, 1,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.MINESHAFT, MiningPachinkoSpec.OreResult.DIAMOND,
                    false, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.NONE,
                    false, false, null, true, true, false, false
            );
            case PUSH_MASH_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, forcedBonusForMode(drawMode),
                    MiningPachinkoStaging.ReserveColor.GOLD, false, 1,
                    MiningPachinkoSpec.PickaxeTier.GOLDEN, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.ANCIENT_CITY, MiningPachinkoSpec.OreResult.DIAMOND,
                    true, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.NONE,
                    false, false, null, false, false, true, true
            );
            case RESERVE_STRIKE_HIT -> new MiningPachinkoStaging.ReserveEntry(
                    true, true, forcedBonusForMode(drawMode),
                    MiningPachinkoStaging.ReserveColor.BLUE, false, 1,
                    MiningPachinkoSpec.PickaxeTier.DIAMOND, MiningPachinkoSpec.CaveBiome.NONE,
                    MiningPachinkoSpec.StructureReach.RUINED_PORTAL, MiningPachinkoSpec.OreResult.DIAMOND,
                    false, false, 7, drawMode, false, MiningPachinkoSpec.SuddenEvent.NONE,
                    false, false, MiningPachinkoStaging.ReserveColor.GOLD, false, false, false, false
            );
            case YUTIME_TRIGGER -> {
                if (state.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
                    state.yutimeNormalSpins = MiningPachinkoSpec.YUTIME_TRIGGER_SPINS - 1;
                }
                yield new MiningPachinkoStaging.ReserveEntry(
                        false, false, MiningPachinkoSpec.BonusType.NONE,
                        MiningPachinkoStaging.ReserveColor.WHITE, false, 0,
                        MiningPachinkoSpec.PickaxeTier.STONE, MiningPachinkoSpec.CaveBiome.NONE,
                        MiningPachinkoSpec.StructureReach.NONE, MiningPachinkoSpec.OreResult.STONE,
                        false, false, 3, MiningPachinkoSpec.Mode.OVERWORLD_NORMAL
                );
            }
        };
    }

    private static MiningPachinkoSpec.BonusType forcedBonusForMode(MiningPachinkoSpec.Mode drawMode) {
        return drawMode == MiningPachinkoSpec.Mode.NETHER_LT
                ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                : (drawMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                ? MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                : MiningPachinkoSpec.BonusType.RUSH_ENTRY_3R);
    }

    private void resetSpinExcitementState() {
        state.countdownActive = false;
        state.countdownValue = 0;
        state.countdownReachesZero = false;
        state.countdownStepTicks = 0;
        state.reserveStrikePending = false;
        state.reserveStrikeTicks = 0;
        state.reserveStrikeTargetColor = null;
        state.digitRewriteToSeven = false;
        state.digitRewriteTriggered = false;
        state.digitRewriteFlashTicks = 0;
        state.multiLineUpgrade = false;
        state.multiLineUpgradeTriggered = false;
        state.pFlashPending = false;
        state.pFlashTicks = 0;
        state.pushMashMode = false;
        state.pushCharge = 0;
        state.pushAuraTier = 0;
        state.pushMaxAuraTier = 2;
    }

    private void addBalls(long amount) {
        if (amount <= 0) return;
        int rate = getBallsPerMedal();
        state.lockedBallsPerMedal = rate;
        state.payOut += amount;
    }

    private void advancePhase(RandomGenerator rng, MachineContext context) {
        state.phaseTicks++;
        switch (state.phase) {
            case IDLE -> {
                if (!state.pausedByCancel) {
                    tryStartNextSpin(rng, context);
                }
            }
            case MINING_SPIN -> advanceMiningSpin(rng, context);
            case SUDDEN_EVENT -> advanceSuddenEvent(context);
            case ORE_MINE -> advanceOreMine(context);
            case PSEUDO_CONTINUE -> advancePseudoContinue(context);
            case REACH_ANNOUNCE -> advanceReachAnnounce(context);
            case STRUCTURE_SP -> advanceStructureSp(context);
            case PUSH_CHANCE -> advancePushChance(context);
            case REACH_REVEAL -> advanceReachReveal(context);
            case MISS_DWELL -> advanceMissDwell(rng, context);
            case TNT_REVIVAL -> advanceTntRevival(context);
            case BONUS_JUDGE -> advanceBonusJudge(context);
            case JACKPOT_INTRO -> {
                if (state.phaseTicks >= JACKPOT_INTRO_TICKS) {
                    enterJackpotRound();
                }
            }
            case JACKPOT_ROUND -> {
                // Fast continuous tunnel digging while digesting jackpot rounds
                if (state.phaseTicks % 7 == 1) {
                    startTunnelAdvance(5);
                    context.playSound(SlotSound.MINING_BLOCK_BREAK);
                    context.playSound(((state.phaseTicks / 7) % 2 == 0)
                            ? SlotSound.MINING_ITEM_PICKUP
                            : SlotSound.MINING_XP_DROP);
                    spawnBlockParticles(context, 6);
                    if (state.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
                        state.depthY = Math.max(-59, Math.min(-10, state.depthY + ((state.phaseTicks % 14 == 1) ? -1 : 1)));
                    }
                }
                if (state.phaseTicks >= JACKPOT_ROUND_TIMEOUT_TICKS) {
                    // Auto-complete round if player stopped shooting
                    int rem = Math.max(0, MiningPachinkoSpec.ATTACKER_BALLS_PER_ROUND - state.jackpotRoundBalls);
                    if (rem > 0) {
                        int payout = rem * MiningPachinkoSpec.ATTACKER_PAYOUT;
                        addBalls(payout);
                        stats.totalBonusPayOut += payout;
                        state.jackpotTotalPayout += payout;
                        state.rushTotalPayout += payout;
                        state.jackpotRoundBalls = MiningPachinkoSpec.ATTACKER_BALLS_PER_ROUND;
                    }
                    advanceJackpotRound(context);
                }
            }
            case LT_PROMOTE -> {
                if (state.phaseTicks == 1) {
                    context.playSound(SlotSound.MINING_DIAMOND_LT_PROMOTE);
                    spawnEdgeParticle(context, "portal", 16, 0.16, 0.06);
                    spawnEdgeParticle(context, "portal", 16, 0.16, 0.06);
                }
                if (state.phaseTicks >= LT_PROMOTE_TICKS) {
                    finishJackpot(context);
                }
            }
            case JACKPOT_END -> {
                if (state.phaseTicks >= JACKPOT_END_TICKS) {
                    state.phase = MiningPachinkoState.Phase.IDLE;
                    state.phaseTicks = 0;
                    state.activeReserve = null;
                    state.digestingReserveColor = null;
                }
            }
            case RUSH_RESULT -> advanceRushResult(context);
            case YUTIME_ENTRY -> advanceYutimeEntry(context);
        }
    }

    private void tryStartNextSpin(RandomGenerator rng, MachineContext context) {
        MiningPachinkoStaging.ReserveEntry next = null;
        boolean consumesSt = false;
        if (!state.denchuReserves.isEmpty()) {
            next = state.denchuReserves.removeFirst();
            consumesSt = state.mode.isRush() && state.stRemaining > 0;
        } else if (!state.hesoReserves.isEmpty()) {
            next = state.hesoReserves.removeFirst();
            consumesSt = false;
        }
        if (next == null) {
            return;
        }
        boolean countedForRate = next.countedForRate();

        if (debugForce != null) {
            DebugForce f = debugForce;
            if (f != DebugForce.RESULT_TNT_REVIVAL) {
                debugForce = null;
                next = buildForcedReserve(f, state.mode);
                triggerSakibareIfPresent(next, context);
            } else if (state.mode.isRush()) {
                next = buildForcedReserve(f, state.mode);
            }
        }

        state.gameCount++;
        state.gamesSinceLastBonus++;
        state.currentSpinConsumesSt = consumesSt;
        state.activeReserve = next;
        state.digestingReserveColor = next.color();
        state.currentSpinJackpot = next.jackpot();
        state.currentSpinReach = next.reach();
        MiningPachinkoSpec.BonusType resolvedBonus = next.bonusType();
        MiningPachinkoSpec.OreResult resolvedOre = next.ore();
        int resolvedReachDigit = next.reachDigit();
        if (state.mode == MiningPachinkoSpec.Mode.NETHER_LT && next.jackpot()) {
            resolvedBonus = MiningPachinkoSpec.BonusType.NETHER_LT_10R;
            resolvedOre = MiningPachinkoSpec.OreResult.ANCIENT_DEBRIS;
            resolvedReachDigit = 7;
        }
        state.currentSpinBonus = resolvedBonus;
        state.currentSpinSakibare = next.sakibare();
        state.currentSpinTntRevival = next.tntRevival();
        state.currentSpinHasPush = next.hasPushChance();
        state.currentSuddenEvent = next.suddenEvent() != null ? next.suddenEvent() : MiningPachinkoSpec.SuddenEvent.NONE;
        state.suddenEventTriggered = false;
        state.currentReachDigit = resolvedReachDigit;
        state.currentStructure = next.structure();
        state.currentOre = resolvedOre;
        state.pseudoStep = 0;
        state.pseudoTarget = next.pseudoCount();
        state.currentPickaxe = next.pseudoCount() >= 2
                ? MiningPachinkoSpec.PickaxeTier.IRON
                : next.pickaxe();

        // Initialize excitement features for this spin
        resetSpinExcitementState();
        if (next.countdown()) {
            state.countdownActive = true;
            state.countdownValue = 3;
            state.countdownReachesZero = next.countdownZero();
            state.countdownStepTicks = 0;
        }
        if (next.inSpinPromoteTo() != null
                && (state.digestingReserveColor == null
                || next.inSpinPromoteTo().ordinal() > state.digestingReserveColor.ordinal())) {
            state.reserveStrikePending = true;
            state.reserveStrikeTargetColor = next.inSpinPromoteTo();
        }
        state.digitRewriteToSeven = next.digitRewriteToSeven();
        state.multiLineUpgrade = next.multiLineUpgrade();
        state.pFlashPending = next.pFlash() && state.currentSpinJackpot;
        state.pushMashMode = next.pushMashMode();
        state.pushMaxAuraTier = state.currentSpinJackpot
                ? ((resolvedBonus == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R
                || resolvedBonus == MiningPachinkoSpec.BonusType.NETHER_LT_10R
                || state.pFlashPending) ? 4 : 3)
                : ((next.sakibare() || next.color().isHot()) ? 2 : 1);
        if (state.digitRewriteToSeven && state.currentReachDigit == 7) {
            // Start on a non-7 digit so the lightning rewrite to 7 is dramatic
            state.currentReachDigit = (resolvedBonus == MiningPachinkoSpec.BonusType.NORMAL_3R) ? 4 : 3;
        }

        // Update depth Y & cave biome zone
        if (state.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
            if (next.triggerBiome() != MiningPachinkoSpec.CaveBiome.NONE) {
                state.activeBiome = next.triggerBiome();
                state.biomeRemainingSpins = MiningPachinkoStaging.defaultBiomeSpins(next.triggerBiome());
                state.sceneRevealTicks = 18;
                state.sceneRevealDuration = 18;
                context.playSound(SlotSound.MINING_BIOME_CHANGE);
                spawnBiomeEntryParticles(next.triggerBiome(), context);
            } else if (state.biomeRemainingSpins > 0) {
                state.biomeRemainingSpins--;
                if (state.biomeRemainingSpins == 0) {
                    state.activeBiome = MiningPachinkoSpec.CaveBiome.NONE;
                }
            }
            // Gently vary stone layer depth Y in [4..54]
            state.depthY = Math.max(4, Math.min(54, state.depthY + rng.nextInt(-6, 5)));
        } else if (state.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
            state.activeBiome = MiningPachinkoSpec.CaveBiome.NONE;
            state.biomeRemainingSpins = 0;
            state.depthY = Math.max(-59, Math.min(-10, state.depthY + rng.nextInt(-5, 5)));
        } else {
            state.activeBiome = MiningPachinkoSpec.CaveBiome.NONE;
            state.biomeRemainingSpins = 0;
            state.depthY = 15;
        }

        // Prepare target reels (supports 3 paylines: CENTER, DIAG_DOWN, DIAG_UP)
        int[] targets;
        if (state.currentSpinReach) {
            boolean directWin = state.currentSpinJackpot && !state.currentSpinTntRevival;
            targets = MiningPachinkoStaging.pickReachTargetIndices(rng, state.currentReachDigit, directWin);
            state.doubleReach = MiningPachinkoStaging.evaluateReachLines(targets[0], targets[2]).size() >= 2;
        } else {
            targets = MiningPachinkoStaging.pickRandomNonWinIndices(rng);
            state.doubleReach = false;
        }
        state.targetIndices = targets;
        state.reelStopped = new boolean[]{false, false, false};
        state.reelStopping = new boolean[]{false, false, false};
        state.reelStopElapsed = new int[]{0, 0, 0};
        state.reelStopDuration = new int[]{STOP0_DUR_TICKS, STOP1_DUR_TICKS, STOP2_DUR_TICKS};

        state.phase = MiningPachinkoState.Phase.MINING_SPIN;
        state.phaseTicks = 0;
        stats.totalGameCount++;
        if (!consumesSt && state.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL && countedForRate) {
            stats.normalGameCount++;
        }
        stats.recordSlumpPoint(state.gameCount, getNetProfitMedals(), false);

        if (state.mode.isRush() && state.stRemaining > 0 && state.stRemaining <= MiningPachinkoSpec.ST_LAST_TENSION_SPINS) {
            context.playSound(SlotSound.PACHINKO_ST_HEARTBEAT);
        }
    }

    private void advanceMiningSpin(RandomGenerator rng, MachineContext context) {
        // Digging sound pulse & block debris particles every 6 ticks
        if (state.phaseTicks % 6 == 3) {
            context.playSound(SlotSound.MINING_DIG_HIT);
            spawnBlockParticles(context, 5);
        }

        boolean fast = state.mode == MiningPachinkoSpec.Mode.NETHER_LT;
        int stop0Tick = fast ? 6 : 10;
        int stop2Tick = fast ? 12 : 18;
        int stop1Tick = fast ? 18 : 26;

        // Smooth reel cruise & ease-out-back deceleration (matching PachinkoEngine QoL)
        double cruiseSpeed = fast ? 0.45 : 0.34;
        for (int col = 0; col < 3; col++) {
            advanceColumn(col, cruiseSpeed);
        }

        // Advance Countdown premonition & In-spin Pickaxe Reserve Strike
        advanceCountdown(context);
        if (state.reserveStrikePending && state.phaseTicks == (fast ? 5 : 8)) {
            triggerInSpinReserveStrike(context);
        }

        // Check sudden blackout / surprise event trigger
        if (state.currentSuddenEvent != MiningPachinkoSpec.SuddenEvent.NONE && !state.suddenEventTriggered) {
            int triggerTick = switch (state.currentSuddenEvent) {
                case BLACKOUT, SUDDEN_DROP -> fast ? 4 : 6;
                case WARDEN_DARKNESS -> fast ? 5 : 8;
                case TORCH_BLACKOUT -> fast ? 6 : 10;
                case NONE -> 6;
            };
            if (state.phaseTicks >= triggerTick) {
                state.suddenEventTriggered = true;
                state.phase = MiningPachinkoState.Phase.SUDDEN_EVENT;
                state.phaseTicks = 0;
                switch (state.currentSuddenEvent) {
                    case BLACKOUT -> context.playSound(SlotSound.MINING_BLACKOUT_DROP);
                    case SUDDEN_DROP -> context.playSound(SlotSound.MINING_BLACKOUT_DROP);
                    case WARDEN_DARKNESS -> context.playSound(SlotSound.MINING_WARDEN_DARKNESS);
                    case TORCH_BLACKOUT -> context.playSound(SlotSound.MINING_TORCH_OUT);
                    case NONE -> {
                    }
                }
                return;
            }
        }

        // Check pseudo-continuous trigger (疑似連) before final stop
        if (state.pseudoStep < state.pseudoTarget && state.phaseTicks == (fast ? 10 : 16)) {
            state.pseudoStep++;
            state.currentPickaxe = state.currentPickaxe.upgrade();
            if (state.mode == MiningPachinkoSpec.Mode.OVERWORLD_NORMAL) {
                state.depthY = Math.max(0, state.depthY - 10);
            }
            state.pickaxeDropTicks = 14;
            startTunnelAdvance(8);
            state.phase = MiningPachinkoState.Phase.PSEUDO_CONTINUE;
            state.phaseTicks = 0;
            context.playSound(SlotSound.MINING_PSEUDO_NEXT);
            spawnBlockParticles(context, 10);
            spawnEdgeParticle(context, "campfire_cosy_smoke", 6, 0.10, 0.02);
            spawnEdgeParticle(context, "crit", 8, 0.14, 0.04);
            return;
        }

        if (state.phaseTicks >= stop0Tick && !state.reelStopped[0] && !state.reelStopping[0]) {
            beginStopReel(0, state.targetIndices[0], fast ? 6 : STOP0_DUR_TICKS);
        }
        if (state.phaseTicks >= stop2Tick && !state.reelStopped[2] && !state.reelStopping[2]) {
            beginStopReel(2, state.targetIndices[2], fast ? 6 : STOP2_DUR_TICKS);
        }

        // If reach, hold middle reel and enter REACH_ANNOUNCE once left & right stopped
        if (state.currentSpinReach && state.reelStopped[0] && state.reelStopped[2]) {
            context.playSound(SlotSound.PACHINKO_REACH_ANNOUNCE);
            spawnEdgeParticle(context, "electric_spark", 10, 0.14, 0.04);
            state.phase = MiningPachinkoState.Phase.REACH_ANNOUNCE;
            state.phaseTicks = 0;
            return;
        }

        if (!state.currentSpinReach && state.phaseTicks >= stop1Tick && !state.reelStopped[1] && !state.reelStopping[1]) {
            beginStopReel(1, state.targetIndices[1], fast ? 7 : STOP1_DUR_TICKS);
        }

        if (state.reelStopped[0] && state.reelStopped[1] && state.reelStopped[2]) {
            context.playSound(SlotSound.MINING_BLOCK_BREAK);
            startTunnelAdvance(8);
            spawnBlockParticles(context, 10);
            state.pushMissDwell = false;
            if (state.currentOre != MiningPachinkoSpec.OreResult.STONE) {
                // Wall broke: step forward to the revealed ore first, then mine & collect it
                state.phase = MiningPachinkoState.Phase.ORE_MINE;
                state.phaseTicks = 0;
            } else {
                if (state.mode.isRush()) {
                    context.playSound(SlotSound.MINING_ITEM_PICKUP);
                    context.playSound(SlotSound.MINING_XP_DROP);
                }
                state.phase = MiningPachinkoState.Phase.MISS_DWELL;
                state.phaseTicks = 0;
            }
        }
    }

    private void advanceOreMine(MachineContext context) {
        if (state.tunnelAdvanceTicks > 0) {
            // Finish stepping 1 block forward so the newly uncovered ore settles before mining begins
            state.phaseTicks = 0;
            return;
        }
        if (state.phaseTicks == 4 || state.phaseTicks == 10) {
            context.playSound(SlotSound.MINING_DIG_HIT);
            spawnBlockParticles(context, 6);
        }
        if (state.phaseTicks >= ORE_MINE_TICKS) {
            context.playSound(SlotSound.MINING_BLOCK_BREAK);
            context.playSound(SlotSound.MINING_ITEM_PICKUP);
            context.playSound(SlotSound.MINING_XP_PICKUP);
            spawnEdgeParticle(context, "crit", 8, 0.14, 0.04);
            // Ore has been mined and collected: clear it so the next block zooming in is clean stone/deepslate
            state.currentOre = MiningPachinkoSpec.OreResult.STONE;
            startTunnelAdvance(8);
            state.phase = MiningPachinkoState.Phase.MISS_DWELL;
            state.phaseTicks = 0;
        }
    }

    private void advanceColumn(int col, double cruiseSpeed) {
        if (state.reelStopped[col]) {
            return;
        }
        if (state.reelStopping[col]) {
            state.reelStopElapsed[col]++;
            int dur = Math.max(1, state.reelStopDuration[col]);
            if (state.reelStopElapsed[col] >= dur) {
                state.reelStopping[col] = false;
                state.reelStopped[col] = true;
                state.reelOffset[col] = state.targetIndices[col];
                state.displayDigits[col] = MiningPachinkoStaging.digitAt(col, state.targetIndices[col]);
                return;
            }
            double t = (double) state.reelStopElapsed[col] / dur;
            // Ease-out-back deceleration matching PachinkoEngine for silky stop feel
            double c1 = 0.65;
            double c3 = c1 + 1.0;
            double tm1 = t - 1.0;
            double eased = 1.0 + c3 * tm1 * tm1 * tm1 + c1 * tm1 * tm1;
            double next = wrapReelOffset(state.reelStopStartOffset[col]
                    + (state.reelStopTargetOffset[col] - state.reelStopStartOffset[col]) * eased);
            state.reelOffset[col] = next;
            state.displayDigits[col] = MiningPachinkoStaging.digitAt(col, (int) Math.floor(next));
            return;
        }
        double next = wrapReelOffset(state.reelOffset[col] + cruiseSpeed);
        state.reelOffset[col] = next;
        state.displayDigits[col] = MiningPachinkoStaging.digitAt(col, (int) Math.floor(next));
    }

    private static double wrapReelOffset(double v) {
        double m = v % MiningPachinkoStaging.REEL_LEN;
        return m < 0 ? m + MiningPachinkoStaging.REEL_LEN : m;
    }

    private void startTunnelAdvance(int durationTicks) {
        state.tunnelAdvanceDuration = Math.max(2, durationTicks);
        state.tunnelAdvanceTicks = state.tunnelAdvanceDuration;
    }

    private String currentBlockParticleKey() {
        return switch (state.mode) {
            case NETHER_LT -> "block:netherrack";
            case DEEPSLATE_RUSH -> "block:deepslate";
            case OVERWORLD_NORMAL -> "block:stone";
        };
    }

    private void spawnEdgeParticle(MachineContext context, String particleKey, int count, double spread, double speed) {
        double[] pt = EDGE_SPAWN_POINTS[Math.floorMod(edgeParticleCursor++, EDGE_SPAWN_POINTS.length)];
        context.spawnParticle(particleKey, pt[0], pt[1], EDGE_PARTICLE_FORWARD, count, spread, speed);
    }

    private void spawnBlockParticles(MachineContext context, int count) {
        spawnEdgeParticle(context, currentBlockParticleKey(), count, 0.12, 0.05);
    }

    private void beginStopReel(int col, int targetIdx, int durTicks) {
        double cur = state.reelOffset[col];
        double target = targetIdx;
        while (target <= cur + 1.0) {
            target += MiningPachinkoStaging.REEL_LEN;
        }
        state.reelStopping[col] = true;
        state.reelStopStartOffset[col] = cur;
        state.reelStopTargetOffset[col] = target;
        state.reelStopElapsed[col] = 0;
        state.reelStopDuration[col] = Math.max(2, durTicks);
    }

    private void lockWinningReelsForSuddenEvent() {
        int d = state.currentReachDigit;
        state.applyStoppedReelIndices(new int[]{
                MiningPachinkoStaging.findIndexOfDigit(0, d),
                MiningPachinkoStaging.findIndexOfDigit(1, d),
                MiningPachinkoStaging.findIndexOfDigit(2, d)
        });
    }

    private void advanceSuddenEvent(MachineContext context) {
        switch (state.currentSuddenEvent) {
            case BLACKOUT -> {
                if (state.phaseTicks == BLACKOUT_SILENCE_TICKS) {
                    state.pickaxeDropTicks = 18;
                    state.tntExplosionFlashTicks = 16;
                    lockWinningReelsForSuddenEvent();
                    context.playSound(SlotSound.MINING_BLACKOUT_REVEAL);
                    spawnEdgeParticle(context, "electric_spark", 16, 0.16, 0.05);
                    spawnEdgeParticle(context, "end_rod", 14, 0.16, 0.05);
                    spawnEdgeParticle(context, "flame", 12, 0.14, 0.04);
                }
                if (state.phaseTicks >= BLACKOUT_TOTAL_TICKS) {
                    enterJackpotSequence(context);
                }
            }
            case SUDDEN_DROP -> {
                if (state.phaseTicks == SUDDEN_DROP_FLASH_TICKS) {
                    state.pickaxeDropTicks = 18;
                    state.tntExplosionFlashTicks = 12;
                    lockWinningReelsForSuddenEvent();
                    context.playSound(SlotSound.MINING_PICKAXE_DROP);
                    spawnEdgeParticle(context, "crit", 16, 0.16, 0.05);
                    spawnEdgeParticle(context, "electric_spark", 14, 0.15, 0.05);
                }
                if (state.phaseTicks >= SUDDEN_DROP_TOTAL_TICKS) {
                    enterJackpotSequence(context);
                }
            }
            case WARDEN_DARKNESS -> {
                if (state.phaseTicks == 1 || state.phaseTicks == 10 || state.phaseTicks == 18) {
                    spawnEdgeParticle(context, "sculk_soul", 8, 0.14, 0.03);
                }
                if (state.phaseTicks == WARDEN_DARKNESS_PEAK_TICK) {
                    if (state.currentSpinJackpot) {
                        state.pickaxeDropTicks = 16;
                        state.tntExplosionFlashTicks = 14;
                        lockWinningReelsForSuddenEvent();
                        context.playSound(SlotSound.MINING_BLACKOUT_REVEAL);
                        spawnEdgeParticle(context, "electric_spark", 14, 0.16, 0.05);
                        spawnEdgeParticle(context, "sculk_soul", 12, 0.15, 0.04);
                    } else {
                        state.applyStoppedReelIndices(state.targetIndices);
                        spawnEdgeParticle(context, "campfire_cosy_smoke", 6, 0.12, 0.02);
                    }
                }
                if (state.phaseTicks >= WARDEN_DARKNESS_TOTAL_TICKS) {
                    if (state.currentSpinJackpot) {
                        enterJackpotSequence(context);
                    } else {
                        state.phase = MiningPachinkoState.Phase.MISS_DWELL;
                        state.phaseTicks = 0;
                    }
                }
            }
            case TORCH_BLACKOUT -> {
                if (state.phaseTicks == 1) {
                    spawnBlockParticles(context, 12);
                }
                if (state.phaseTicks == TORCH_RELIGHT_TICK) {
                    context.playSound(SlotSound.MINING_TORCH_RELIGHT);
                    if (state.currentSpinJackpot) {
                        state.tntExplosionFlashTicks = 10;
                        lockWinningReelsForSuddenEvent();
                        context.playSound(SlotSound.MINING_LEVEL_UP);
                        context.playSound(SlotSound.MINING_XP_PICKUP);
                        spawnEdgeParticle(context, "flame", 12, 0.14, 0.04);
                        spawnEdgeParticle(context, "electric_spark", 14, 0.15, 0.05);
                    } else {
                        state.applyStoppedReelIndices(state.targetIndices);
                        spawnEdgeParticle(context, "campfire_cosy_smoke", 6, 0.12, 0.02);
                    }
                }
                if (state.phaseTicks >= TORCH_BLACKOUT_TOTAL_TICKS) {
                    if (state.currentSpinJackpot) {
                        enterJackpotSequence(context);
                    } else {
                        state.phase = MiningPachinkoState.Phase.MISS_DWELL;
                        state.phaseTicks = 0;
                    }
                }
            }
            case NONE -> {
                state.phase = MiningPachinkoState.Phase.IDLE;
                state.phaseTicks = 0;
            }
        }
    }

    private void advancePseudoContinue(MachineContext context) {
        if (state.phaseTicks >= PSEUDO_CONTINUE_TICKS) {
            // Reset reels for next pseudo spin
            state.reelStopped = new boolean[]{false, false, false};
            state.reelStopping = new boolean[]{false, false, false};
            state.phase = MiningPachinkoState.Phase.MINING_SPIN;
            state.phaseTicks = 0;
        }
    }

    private void spawnBiomeEntryParticles(MiningPachinkoSpec.CaveBiome biome, MachineContext context) {
        switch (biome) {
            case DRIPSTONE_CAVE -> {
                spawnEdgeParticle(context, "campfire_cosy_smoke", 10, 0.14, 0.03);
                spawnBlockParticles(context, 8);
            }
            case LUSH_CAVE -> {
                spawnEdgeParticle(context, "happy_villager", 14, 0.15, 0.04);
            }
            case AMETHYST_GEODE -> {
                spawnEdgeParticle(context, "end_rod", 14, 0.15, 0.04);
                spawnEdgeParticle(context, "enchant", 10, 0.14, 0.04);
            }
            case NONE -> {
            }
        }
    }

    private void advanceCountdown(MachineContext context) {
        if (!state.countdownActive) {
            return;
        }
        int stepDur = state.mode == MiningPachinkoSpec.Mode.NETHER_LT ? 5 : 8;
        if (state.countdownStepTicks == 0 && state.countdownValue == 3) {
            context.playSound(SlotSound.MINING_COUNTDOWN_TICK);
        }
        state.countdownStepTicks++;
        if (state.countdownStepTicks < stepDur) {
            return;
        }
        state.countdownStepTicks = 0;
        if (state.countdownValue > 1) {
            state.countdownValue--;
            context.playSound(SlotSound.MINING_COUNTDOWN_TICK);
        } else if (state.countdownValue == 1) {
            if (state.countdownReachesZero) {
                state.countdownValue = 0;
                context.playSound(SlotSound.MINING_LEVEL_UP);
                spawnEdgeParticle(context, "electric_spark", 12, 0.14, 0.04);
                spawnEdgeParticle(context, "end_rod", 10, 0.14, 0.04);
                if (state.currentPickaxe.ordinal() < MiningPachinkoSpec.PickaxeTier.DIAMOND.ordinal()) {
                    state.currentPickaxe = state.currentPickaxe.upgrade();
                }
            } else {
                // Fake countdown fades out before reaching 0
                state.countdownActive = false;
                state.countdownValue = 0;
            }
        } else {
            // Hold "0!" briefly then clear
            state.countdownActive = false;
        }
    }

    private void triggerInSpinReserveStrike(MachineContext context) {
        if (!state.reserveStrikePending) {
            return;
        }
        state.reserveStrikePending = false;
        state.reserveStrikeTicks = 16;
        state.pickaxeDropTicks = Math.max(state.pickaxeDropTicks, 12);
        context.playSound(SlotSound.MINING_RESERVE_HIT);
        spawnEdgeParticle(context, "crit", 12, 0.14, 0.04);
        spawnEdgeParticle(context, "electric_spark", 10, 0.14, 0.04);
        if (state.reserveStrikeTargetColor != null
                && (state.digestingReserveColor == null
                || state.reserveStrikeTargetColor.ordinal() > state.digestingReserveColor.ordinal())) {
            boolean wasHot = state.digestingReserveColor != null && state.digestingReserveColor.isHot();
            state.digestingReserveColor = state.reserveStrikeTargetColor;
            if (state.reserveStrikeTargetColor.isHot() && !wasHot) {
                context.playSound(SlotSound.PACHINKO_RESERVE_HOT);
            }
        }
    }

    private void triggerSevenRewrite(RandomGenerator rng, MachineContext context) {
        if (!state.digitRewriteToSeven || state.digitRewriteTriggered) {
            return;
        }
        state.digitRewriteTriggered = true;
        state.digitRewriteFlashTicks = 16;
        state.currentReachDigit = 7;
        boolean directWin = state.currentSpinJackpot && !state.currentSpinTntRevival;
        int[] updated = state.multiLineUpgradeTriggered
                ? MiningPachinkoStaging.pickMultiLineReachIndices(rng, 7, directWin)
                : MiningPachinkoStaging.pickReachTargetIndices(rng, 7, directWin);
        state.targetIndices = updated;
        lockOuterReels(updated[0], updated[2]);
        context.playSound(SlotSound.MINING_LINE_UPGRADE);
        spawnEdgeParticle(context, "electric_spark", 14, 0.15, 0.05);
        spawnEdgeParticle(context, "end_rod", 12, 0.15, 0.04);
    }

    private void triggerMultiLineUpgrade(RandomGenerator rng, MachineContext context) {
        if (!state.multiLineUpgrade || state.multiLineUpgradeTriggered) {
            return;
        }
        state.multiLineUpgradeTriggered = true;
        state.digitRewriteFlashTicks = Math.max(state.digitRewriteFlashTicks, 14);
        state.doubleReach = true;
        boolean directWin = state.currentSpinJackpot && !state.currentSpinTntRevival;
        int[] updated = MiningPachinkoStaging.pickMultiLineReachIndices(rng, state.currentReachDigit, directWin);
        state.targetIndices = updated;
        lockOuterReels(updated[0], updated[2]);
        context.playSound(SlotSound.MINING_LINE_UPGRADE);
        spawnEdgeParticle(context, "electric_spark", 12, 0.15, 0.05);
    }

    private void lockOuterReels(int i0, int i2) {
        int c0 = MiningPachinkoStaging.wrapIndex(i0);
        int c2 = MiningPachinkoStaging.wrapIndex(i2);
        state.reelOffset[0] = c0;
        state.reelOffset[2] = c2;
        state.displayDigits[0] = MiningPachinkoStaging.digitAt(0, c0);
        state.displayDigits[2] = MiningPachinkoStaging.digitAt(2, c2);
        state.reelStopped[0] = true;
        state.reelStopped[2] = true;
    }

    private void triggerPFlash(MachineContext context) {
        if (!state.pFlashPending || !state.currentSpinJackpot) {
            return;
        }
        state.pFlashPending = false;
        state.pFlashTicks = 36;
        state.pickaxeDropTicks = Math.max(state.pickaxeDropTicks, 18);
        state.digestingReserveColor = MiningPachinkoStaging.ReserveColor.RAINBOW;
        context.playSound(SlotSound.MINING_P_FLASH);
        spawnEdgeParticle(context, "end_rod", 16, 0.16, 0.05);
        spawnEdgeParticle(context, "electric_spark", 16, 0.16, 0.05);
        spawnEdgeParticle(context, "flame", 12, 0.14, 0.04);
        spawnEdgeParticle(context, "happy_villager", 12, 0.14, 0.04);
    }

    private void advanceReachAnnounce(MachineContext context) {
        state.reelOffset[1] = wrapReelOffset(state.reelOffset[1] + 0.36);
        advanceCountdown(context);
        if (state.reserveStrikePending && state.phaseTicks == 6) {
            triggerInSpinReserveStrike(context);
        }
        if (state.digitRewriteToSeven && !state.digitRewriteTriggered && state.phaseTicks == 12) {
            triggerSevenRewrite(ThreadLocalRandom.current(), context);
        }
        if (state.currentStructure == MiningPachinkoSpec.StructureReach.NONE) {
            if (state.multiLineUpgrade && !state.multiLineUpgradeTriggered && state.phaseTicks == 16) {
                triggerMultiLineUpgrade(ThreadLocalRandom.current(), context);
            }
            if (state.pFlashPending && state.phaseTicks == 10) {
                triggerPFlash(context);
            }
        }
        int dur = state.mode.isRush() ? REACH_ANNOUNCE_RUSH_TICKS : REACH_ANNOUNCE_TICKS;
        if (state.phaseTicks >= dur) {
            if (state.currentStructure != MiningPachinkoSpec.StructureReach.NONE) {
                // Slam pickaxe mechanism first, then hold until it retreats before advancing the structure scene
                state.pickaxeDropTicks = 16;
                state.sceneRevealTicks = 0;
                context.playSound(SlotSound.MINING_PICKAXE_DROP);
                spawnEdgeParticle(context, "campfire_cosy_smoke", 6, 0.12, 0.02);
                state.phase = MiningPachinkoState.Phase.STRUCTURE_SP;
                state.phaseTicks = 0;
            } else {
                resolveReachOutcome(context, false);
            }
        }
    }

    private void advanceStructureSp(MachineContext context) {
        state.reelOffset[1] = wrapReelOffset(state.reelOffset[1] + 0.30);
        if (state.pickaxeDropTicks > 0 && state.phaseTicks <= 1) {
            // Impact beat before SP begins: keep scene paused while mechanism slams and retreats to top-left
            state.phaseTicks = 0;
            return;
        }
        if (state.phaseTicks == 1) {
            // Mechanism has cleanly retreated: now emerge the structure scene unobstructed
            state.sceneRevealTicks = 16;
            state.sceneRevealDuration = 16;
            if (state.currentStructure == MiningPachinkoSpec.StructureReach.RUINED_PORTAL) {
                spawnEdgeParticle(context, "portal", 14, 0.14, 0.04);
            } else if (state.currentStructure == MiningPachinkoSpec.StructureReach.ANCIENT_CITY) {
                spawnEdgeParticle(context, "sculk_soul", 10, 0.14, 0.03);
            } else {
                spawnBlockParticles(context, 8);
            }
        }
        boolean rush = state.mode.isRush();
        int stageDur = rush ? STRUCTURE_SP_RUSH_TICKS : STRUCTURE_SP_TICKS;
        int postDwell = rush ? STRUCTURE_SP_POST_DWELL_RUSH_TICKS : STRUCTURE_SP_POST_DWELL_TICKS;
        int totalDur = stageDur + postDwell;
        int stage2Tick = rush ? 18 : 33;
        int stage3Tick = rush ? 38 : 69;

        if (state.phaseTicks == stage2Tick) {
            // Act 2: Breach / shockwave / obstacle destruction
            context.playSound(SlotSound.MINING_BLOCK_BREAK);
            startTunnelAdvance(7);
            spawnEdgeParticle(context, state.currentStructure == MiningPachinkoSpec.StructureReach.RUINED_PORTAL
                    ? "portal" : "crit", 10, 0.14, 0.04);
            if (state.digitRewriteToSeven && !state.digitRewriteTriggered) {
                triggerSevenRewrite(ThreadLocalRandom.current(), context);
            }
            if (state.multiLineUpgrade && !state.multiLineUpgradeTriggered) {
                triggerMultiLineUpgrade(ThreadLocalRandom.current(), context);
            }
        } else if (state.phaseTicks == stage3Tick) {
            // Act 3: Climax / heartbeat / bezel glow
            context.playSound(SlotSound.MINING_PSEUDO_NEXT);
            spawnEdgeParticle(context, state.currentStructure == MiningPachinkoSpec.StructureReach.ANCIENT_CITY
                    ? "sculk_soul" : "electric_spark", 12, 0.14, 0.04);
            if (state.pFlashPending && !state.currentSpinHasPush) {
                triggerPFlash(context);
            }
        } else if (state.phaseTicks > stage3Tick && state.phaseTicks < stageDur && (state.phaseTicks - stage3Tick) % 10 == 4) {
            context.playSound(SlotSound.PACHINKO_ST_HEARTBEAT);
            spawnEdgeParticle(context, "electric_spark", 6, 0.14, 0.03);
        } else if (state.phaseTicks < stageDur && state.phaseTicks % 10 == 5) {
            context.playSound(SlotSound.MINING_DIG_HIT);
            spawnBlockParticles(context, 5);
        } else if (state.phaseTicks == stageDur + (postDwell / 2)) {
            // Tension beat during post-structure dwell before outcome / PUSH
            spawnEdgeParticle(context, "electric_spark", 8, 0.14, 0.03);
        }

        if (state.phaseTicks >= totalDur) {
            if (state.currentSpinHasPush) {
                state.phase = MiningPachinkoState.Phase.PUSH_CHANCE;
                state.phaseTicks = 0;
                state.pushCharge = 0;
                state.pushAuraTier = 0;
                context.playSound(SlotSound.PACHINKO_PUSH);
            } else {
                if (state.pFlashPending) {
                    triggerPFlash(context);
                }
                resolveReachOutcome(context, false);
            }
        }
    }

    private void advancePushChance(MachineContext context) {
        state.reelOffset[1] = wrapReelOffset(state.reelOffset[1] + 0.24);
        if (state.pushMashMode && state.shooting && state.phaseTicks % 4 == 0) {
            chargePushAura(1, context);
            if (state.phase != MiningPachinkoState.Phase.PUSH_CHANCE) {
                return;
            }
        }
        if (state.phaseTicks >= PUSH_CHANCE_TICKS) {
            triggerPushReveal(context);
        }
    }

    private void handlePushAction(MachineContext context) {
        if (state.phase != MiningPachinkoState.Phase.PUSH_CHANCE) {
            return;
        }
        if (!state.pushMashMode) {
            triggerPushReveal(context);
            return;
        }
        chargePushAura(2, context);
    }

    private void chargePushAura(int delta, MachineContext context) {
        if (state.phase != MiningPachinkoState.Phase.PUSH_CHANCE) {
            return;
        }
        int prevTier = state.pushAuraTier;
        state.pushCharge = Math.min(PUSH_CHARGE_MAX, state.pushCharge + Math.max(1, delta));
        int scaledTier = (state.pushCharge * state.pushMaxAuraTier) / PUSH_CHARGE_MAX;
        state.pushAuraTier = Math.max(prevTier, Math.min(state.pushMaxAuraTier, scaledTier));
        context.playSound(state.pushAuraTier > prevTier ? SlotSound.MINING_XP_PICKUP : SlotSound.MINING_DIG_HIT);
        spawnEdgeParticle(context, state.pushAuraTier >= 3 ? "end_rod" : "electric_spark", 6, 0.14, 0.04);

        if (state.pushAuraTier >= 3 && prevTier < 3
                && state.currentPickaxe.ordinal() < MiningPachinkoSpec.PickaxeTier.DIAMOND.ordinal()) {
            state.currentPickaxe = MiningPachinkoSpec.PickaxeTier.DIAMOND;
            context.playSound(SlotSound.MINING_LEVEL_UP);
        }
        if (state.pushAuraTier >= 4 && state.currentSpinJackpot && state.pFlashTicks == 0) {
            state.pFlashPending = true;
            triggerPFlash(context);
        }
        if (state.pushCharge >= PUSH_CHARGE_MAX) {
            triggerPushReveal(context);
        }
    }

    private void triggerPushReveal(MachineContext context) {
        if (state.phase != MiningPachinkoState.Phase.PUSH_CHANCE) {
            return;
        }
        state.pushFlashTicks = 12;
        if (state.pFlashPending) {
            triggerPFlash(context);
        }
        resolveReachOutcome(context, true);
    }

    private void resolveReachOutcome(MachineContext context, boolean fromPush) {
        boolean directWin = state.currentSpinJackpot && !state.currentSpinTntRevival;
        if (directWin) {
            int i1 = MiningPachinkoStaging.findIndexOfDigit(1, state.currentReachDigit);
            state.applyStoppedReelIndices(new int[]{state.targetIndices[0], i1, state.targetIndices[2]});
            state.revealDigit = state.currentReachDigit;
        } else {
            state.applyStoppedReelIndices(state.targetIndices);
            state.revealDigit = MiningPachinkoStaging.digitAt(1, state.targetIndices[1]);
        }
        state.revealWin = directWin;
        state.pushMissDwell = !directWin && fromPush;

        // Begin dramatic pre-shatter zoom/shake/crack-strain buildup before block breaks at REACH_REVEAL_SHATTER_TICK
        context.playSound(SlotSound.MINING_CRACK_STRAIN);
        spawnBlockParticles(context, 6);
        state.phase = MiningPachinkoState.Phase.REACH_REVEAL;
        state.phaseTicks = 0;
    }

    private void advanceReachReveal(MachineContext context) {
        if (state.phaseTicks == 4 || state.phaseTicks == 11 || state.phaseTicks == 17) {
            context.playSound(SlotSound.MINING_CRACK_STRAIN);
            spawnBlockParticles(context, 6);
            if (state.revealWin || (state.digestingReserveColor != null && state.digestingReserveColor.isHot())) {
                spawnEdgeParticle(context, "electric_spark", 8, 0.14, 0.04);
            }
        } else if (state.phaseTicks == REACH_REVEAL_SHATTER_TICK) {
            // Shatter the front block/target and unleash light flood + giant outcome digit!
            context.playSound(SlotSound.MINING_BLOCK_BREAK);
            startTunnelAdvance(10);
            spawnBlockParticles(context, 14);
            if (state.revealWin) {
                context.playSound(SlotSound.MINING_ITEM_PICKUP);
                context.playSound(SlotSound.MINING_XP_PICKUP);
                context.playSound(SlotSound.MINING_LEVEL_UP);
                spawnEdgeParticle(context, "electric_spark", 14, 0.16, 0.05);
                spawnEdgeParticle(context, "flame", 12, 0.14, 0.04);
                spawnEdgeParticle(context, "end_rod", 12, 0.16, 0.05);
            } else {
                spawnEdgeParticle(context, "campfire_cosy_smoke", 6, 0.12, 0.02);
            }
        } else if (state.phaseTicks == REACH_REVEAL_FADE_START_TICK) {
            // Giant digit converges back into locked 3x3 reels
            context.playSound(state.revealWin ? SlotSound.PACHINKO_RESERVE_HOT : SlotSound.PACHINKO_POCKET);
        }
        if (state.phaseTicks >= REACH_REVEAL_TICKS) {
            if (state.revealWin) {
                enterJackpotSequence(context);
            } else {
                state.phase = MiningPachinkoState.Phase.MISS_DWELL;
                state.phaseTicks = 0;
            }
        }
    }

    private void advanceMissDwell(RandomGenerator rng, MachineContext context) {
        int dur;
        if (state.currentSpinJackpot && state.currentSpinTntRevival) {
            dur = MISS_DWELL_REVIVAL_TICKS;
        } else if (state.pushMissDwell) {
            dur = MISS_DWELL_PUSH_TICKS;
        } else {
            dur = state.mode.isRush() ? MISS_DWELL_RUSH_TICKS : MISS_DWELL_TICKS;
        }
        if (state.phaseTicks < dur) {
            return;
        }

        // Trigger TNT explosion revival!
        if (state.currentSpinJackpot && state.currentSpinTntRevival) {
            state.phase = MiningPachinkoState.Phase.TNT_REVIVAL;
            state.phaseTicks = 0;
            context.playSound(SlotSound.MINING_TNT_PRIMED);
            return;
        }

        // Regular miss: count normal spins toward Yutime (遊タイム) ceiling
        if (!state.mode.isRush()) {
            state.yutimeNormalSpins++;
            if (state.yutimeNormalSpins >= MiningPachinkoSpec.YUTIME_TRIGGER_SPINS) {
                // Commit Yutime ST grant immediately so CANCEL_GAME during YUTIME_ENTRY cannot discard it
                state.mode = MiningPachinkoSpec.Mode.DEEPSLATE_RUSH;
                state.stRemaining = MiningPachinkoSpec.YUTIME_ST_SPINS;
                state.yutimeActive = true;
                state.yutimeNormalSpins = 0;
                state.rushStreak = 0;
                state.rushTotalPayout = 0;
                state.depthY = MiningPachinkoState.defaultDepthForMode(MiningPachinkoSpec.Mode.DEEPSLATE_RUSH);
                state.activeBiome = MiningPachinkoSpec.CaveBiome.NONE;
                state.biomeRemainingSpins = 0;
                state.rightShootGuideTicks = 60;
                state.phase = MiningPachinkoState.Phase.YUTIME_ENTRY;
                state.phaseTicks = 0;
                state.pickaxeDropTicks = 18;
                state.tntExplosionFlashTicks = 12;
                state.activeReserve = null;
                state.digestingReserveColor = null;
                context.playSound(SlotSound.MINING_YUTIME_TRIGGER);
                spawnEdgeParticle(context, "portal", 14, 0.16, 0.05);
                spawnEdgeParticle(context, "end_rod", 14, 0.16, 0.05);
                spawnEdgeParticle(context, "electric_spark", 12, 0.14, 0.04);
                return;
            }
        }

        // Regular miss: consume ST spin if applicable
        if (state.currentSpinConsumesSt && state.mode.isRush()) {
            state.currentSpinConsumesSt = false;
            state.stRemaining = Math.max(0, state.stRemaining - 1);
            if (state.stRemaining == 0) {
                // Rare result-screen TNT revival (~4% or forced)
                boolean forceResultRevive = debugForce == DebugForce.RESULT_TNT_REVIVAL;
                if (forceResultRevive) {
                    debugForce = null;
                }
                state.resultTntRevival = forceResultRevive || rng.nextInt(100) < MiningPachinkoSpec.RESULT_TNT_REVIVAL_PERCENT;
                state.phase = MiningPachinkoState.Phase.RUSH_RESULT;
                state.phaseTicks = 0;
                context.playSound(state.rushStreak <= 1 ? SlotSound.PACHINKO_RUSH_END_RUNOUT : SlotSound.PACHINKO_RUSH_END_CLEAR);
                return;
            }
        }

        state.phase = MiningPachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.digestingReserveColor = null;
    }

    private void advanceTntRevival(MachineContext context) {
        if (state.phaseTicks == TNT_EXPLODE_TICK) {
            state.tntExplosionFlashTicks = 18;
            state.pickaxeDropTicks = 16;
            context.playSound(SlotSound.MINING_TNT_EXPLODE);
            startTunnelAdvance(10);
            spawnBlockParticles(context, 12);
            spawnEdgeParticle(context, "explosion_emitter", 2, 0.08, 0.02);
            spawnEdgeParticle(context, "large_smoke", 10, 0.14, 0.03);
            spawnEdgeParticle(context, "flame", 14, 0.16, 0.05);
            int d = state.currentReachDigit;
            state.applyStoppedReelIndices(new int[]{
                    MiningPachinkoStaging.findIndexOfDigit(0, d),
                    MiningPachinkoStaging.findIndexOfDigit(1, d),
                    MiningPachinkoStaging.findIndexOfDigit(2, d)
            });
        }
        if (state.phaseTicks >= TNT_REVIVAL_TICKS) {
            enterJackpotSequence(context);
        }
    }

    private void advanceRushResult(MachineContext context) {
        if (state.resultTntRevival && state.phaseTicks == RUSH_RESULT_TNT_TICK) {
            state.resultTntRevival = false;
            state.currentSpinJackpot = true;
            state.currentSpinTntRevival = true;
            state.currentReachDigit = 7;
            state.currentSpinBonus = state.mode == MiningPachinkoSpec.Mode.NETHER_LT
                    ? MiningPachinkoSpec.BonusType.NETHER_LT_10R
                    : MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
            state.phase = MiningPachinkoState.Phase.TNT_REVIVAL;
            state.phaseTicks = 0;
            context.playSound(SlotSound.MINING_TNT_PRIMED);
            return;
        }
        if (state.phaseTicks >= RUSH_RESULT_TICKS) {
            state.mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
            state.stRemaining = 0;
            state.yutimeActive = false;
            state.yutimeNormalSpins = 0;
            state.rushStreak = 0;
            state.rushTotalPayout = 0;
            state.depthY = MiningPachinkoState.defaultDepthForMode(MiningPachinkoSpec.Mode.OVERWORLD_NORMAL);
            state.phase = MiningPachinkoState.Phase.IDLE;
            state.phaseTicks = 0;
            state.activeReserve = null;
            state.digestingReserveColor = null;
        }
    }

    private void advanceYutimeEntry(MachineContext context) {
        if (state.phaseTicks == 16) {
            startTunnelAdvance(10);
            spawnBlockParticles(context, 12);
        }
        if (state.phaseTicks >= YUTIME_ENTRY_TICKS) {
            startDeepslateBgm(context);
            state.phase = MiningPachinkoState.Phase.IDLE;
            state.phaseTicks = 0;
        }
    }

    private void enterJackpotSequence(MachineContext context) {
        MiningPachinkoSpec.BonusType bonus = state.currentSpinBonus;
        if (bonus == MiningPachinkoSpec.BonusType.NONE) {
            bonus = MiningPachinkoSpec.BonusType.NORMAL_3R;
        }
        state.jackpotBonusType = bonus;
        state.jackpotTotalRounds = bonus.rounds();
        state.jackpotCurrentRound = 0;
        state.jackpotRoundBalls = 0;
        state.jackpotTotalPayout = 0;
        long hitGames = state.gamesSinceLastBonus;
        boolean continuesChain = state.mode.isRush();
        boolean isRushHit = bonus.nextMode().isRush() || state.mode.isRush();
        state.gamesSinceLastBonus = 0;
        state.yutimeNormalSpins = 0;
        state.yutimeActive = false;
        state.pickaxeDropTicks = 16;
        state.rightShootGuideTicks = 60;

        // Record HIT / RUSH stats for top data counter
        stats.totalBonusCount++;
        if (isRushHit) {
            stats.totalBigBonusCount++;
        }
        stats.recordHit(hitGames, isRushHit, continuesChain);
        stats.recordSlumpPoint(state.gameCount, getNetProfitMedals(), true);

        if (state.mode.isRush() || bonus.nextMode().isRush()) {
            state.rushStreak++;
        } else {
            state.rushStreak = 1;
            state.rushTotalPayout = 0;
        }

        // Explosive fanfare impact on bonus entry
        state.tntExplosionFlashTicks = Math.max(state.tntExplosionFlashTicks, 12);
        context.playSound(SlotSound.MINING_BONUS_EXPLODE);
        spawnEdgeParticle(context, "explosion", 5, 0.16, 0.02);

        // Gold Rush vs Diamond Rush judge staging during Deepslate RUSH
        if (bonus == MiningPachinkoSpec.BonusType.GOLD_RUSH_6R
                || bonus == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R) {
            state.phase = MiningPachinkoState.Phase.BONUS_JUDGE;
            state.phaseTicks = 0;
            context.playSound(SlotSound.MINING_PICKAXE_DROP);
        } else {
            state.phase = MiningPachinkoState.Phase.JACKPOT_INTRO;
            state.phaseTicks = 0;
            context.playSound(bonus == MiningPachinkoSpec.BonusType.NETHER_LT_10R
                    ? SlotSound.MINING_DIAMOND_LT_PROMOTE
                    : SlotSound.MINING_GOLD_WIN);
        }

        // Start upbeat BGM immediately during Jackpot digestion (Gold Rush / Diamond Rush / Nether LT / 3R)
        if (bonus == MiningPachinkoSpec.BonusType.NETHER_LT_10R) {
            startNetherLtBgm(context);
        } else {
            startDeepslateBgm(context);
        }
    }

    private void advanceBonusJudge(MachineContext context) {
        if (state.phaseTicks == BONUS_JUDGE_REVEAL_TICK) {
            boolean isDiamond = state.jackpotBonusType == MiningPachinkoSpec.BonusType.DIAMOND_RUSH_10R;
            context.playSound(isDiamond ? SlotSound.MINING_DIAMOND_LT_PROMOTE : SlotSound.MINING_GOLD_WIN);
            spawnEdgeParticle(context, isDiamond ? "portal" : "flame", 14, 0.14, 0.04);
        }
        if (state.phaseTicks >= BONUS_JUDGE_TICKS) {
            state.phase = MiningPachinkoState.Phase.JACKPOT_INTRO;
            state.phaseTicks = 0;
        }
    }

    private void enterJackpotRound() {
        state.jackpotCurrentRound = 1;
        state.jackpotRoundBalls = 0;
        state.phase = MiningPachinkoState.Phase.JACKPOT_ROUND;
        state.phaseTicks = 0;
    }

    private void advanceJackpotRound(MachineContext context) {
        if (state.jackpotCurrentRound < state.jackpotTotalRounds) {
            state.jackpotCurrentRound++;
            state.jackpotRoundBalls = 0;
            state.phaseTicks = 0;
            context.playSound(SlotSound.MINING_LEVEL_UP);
            spawnEdgeParticle(context, "happy_villager", 8, 0.14, 0.04);
        } else if (state.jackpotBonusType.promotesToLt()) {
            state.phase = MiningPachinkoState.Phase.LT_PROMOTE;
            state.phaseTicks = 0;
        } else {
            finishJackpot(context);
        }
    }

    private void finishJackpot(MachineContext context) {
        MiningPachinkoSpec.Mode nextMode = state.jackpotBonusType.nextMode();
        state.mode = nextMode;
        state.stRemaining = MiningPachinkoSpec.stSpinsFor(nextMode);
        state.depthY = MiningPachinkoState.defaultDepthForMode(nextMode);
        if (nextMode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH) {
            state.rightShootGuideTicks = 60;
            startDeepslateBgm(context);
        } else if (nextMode == MiningPachinkoSpec.Mode.NETHER_LT) {
            state.rightShootGuideTicks = 60;
            startNetherLtBgm(context);
        } else {
            state.rushStreak = 0;
            state.rushTotalPayout = 0;
        }
        state.phase = MiningPachinkoState.Phase.JACKPOT_END;
        state.phaseTicks = 0;
    }

    private boolean isJackpotOrJudgePhase() {
        return isJackpotPhase() || state.phase == MiningPachinkoState.Phase.BONUS_JUDGE;
    }

    private void startDeepslateBgm(MachineContext context) {
        context.startBgmLoop(
                SlotSound.MINING_DEEPSLATE_RUSH_BGM,
                0,
                () -> state.mode == MiningPachinkoSpec.Mode.DEEPSLATE_RUSH
                        || (isJackpotOrJudgePhase() && state.jackpotBonusType != MiningPachinkoSpec.BonusType.NETHER_LT_10R),
                null
        );
    }

    private void startNetherLtBgm(MachineContext context) {
        context.startBgmLoop(
                SlotSound.MINING_NETHER_LT_BGM,
                0,
                () -> state.mode == MiningPachinkoSpec.Mode.NETHER_LT
                        || (isJackpotOrJudgePhase() && state.jackpotBonusType == MiningPachinkoSpec.BonusType.NETHER_LT_10R),
                null
        );
    }

    @Override
    public synchronized void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context) {
        if (isAttack) {
            return;
        }
        MiningPachinkoRenderer.ButtonAction action = MiningPachinkoRenderer.hitTest(px, py);
        if (action == null) {
            return;
        }
        switch (action) {
            case PUSH_BUTTON -> handlePushAction(context);
            case LEND_COINS -> context.requestLend();
            case WITHDRAW_MEDAL -> context.requestWithdraw();
            case CASHOUT -> context.requestCashout();
        }
    }

    public synchronized boolean isJackpotPhase() {
        return state.phase == MiningPachinkoState.Phase.JACKPOT_INTRO
                || state.phase == MiningPachinkoState.Phase.JACKPOT_ROUND
                || state.phase == MiningPachinkoState.Phase.LT_PROMOTE
                || state.phase == MiningPachinkoState.Phase.JACKPOT_END;
    }

    public synchronized boolean isDenchuOpen() {
        return state.mode.isRush()
                && !isJackpotPhase()
                && state.phase != MiningPachinkoState.Phase.BONUS_JUDGE
                && state.phase != MiningPachinkoState.Phase.RUSH_RESULT
                && state.phase != MiningPachinkoState.Phase.YUTIME_ENTRY;
    }

    public synchronized boolean isAttackerOpen() {
        return state.phase == MiningPachinkoState.Phase.JACKPOT_ROUND;
    }

    public synchronized MiningPachinkoState getStateSnapshot() {
        return state.copy();
    }

    public synchronized RenderSnapshot getRenderSnapshot() {
        return new RenderSnapshot(
                state.copy(),
                settingId,
                animator.getBalls(),
                isDenchuOpen(),
                isAttackerOpen()
        );
    }

    @Override
    public synchronized String serializeState() {
        return state.toJson();
    }

    @Override
    public synchronized MachineSnapshot snapshot() {
        return new MachineSnapshot(
                settingId,
                state.coin + animator.activeBallCount(),
                state.tray,
                state.payOut,
                state.gameCount,
                serializeState(),
                stats.copy()
        );
    }
}
