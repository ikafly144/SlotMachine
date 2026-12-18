// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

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
import net.sabafly.slotmachine.slot.OverlayMob;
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

    private static final int STOP0_DUR_TICKS = 10;
    private static final int STOP2_DUR_TICKS = 10;
    private static final int STOP1_DUR_TICKS = 12;

    private static final int REACH_ANNOUNCE_TICKS = 30;      // ~1.5s reach highlight before story
    private static final int REACH_ANNOUNCE_ST_TICKS = 20;   // ~1.0s in ST
    private static final int RESULT_DWELL_TICKS = 18;
    private static final int RESULT_DWELL_ST_TICKS = 6;
    private static final int RESULT_DWELL_ST_LAST_TICKS = 14;
    private static final int BLACKOUT_TICKS = 46;            // ~2.3s silent freeze -> eyes -> 10R burst
    private static final int SKULL_COLLECT_TICKS = 64;       // ~3.2s Wither Skeleton fight + skull drop
    private static final int EQUIP_ACQUIRE_TICKS = 48;
    private static final int EQUIP_ACQUIRE_ST_TICKS = 30;
    private static final int WITHER_SUMMON_TICKS = 44;
    private static final int WITHER_SUMMON_ST_TICKS = 22;
    private static final int BATTLE_CLASH_TICKS = 76;
    private static final int BATTLE_CLASH_ST_TICKS = 48;
    private static final int CUT_IN_TICKS = 24;              // ~1.2s dramatic full-width hero/ally cut-in
    private static final int PUSH_CHANCE_TICKS = 70;
    private static final int BATTLE_FINISHER_TICKS = 52;
    private static final int BATTLE_FINISHER_ST_TICKS = 34;
    private static final int BATTLE_DEFEAT_MISS_TICKS = 34;
    private static final int BATTLE_DEFEAT_REVIVAL_TICKS = 38;
    private static final int DEFEAT_COOLDOWN_TICKS = 28;     // ~1.4s dwell after defeat before next spin
    private static final int REVIVAL_TICKS = 48;
    private static final int STREAK_CUTIN_TICKS = 24;        // ~1.2s consecutive hit streak number cut-in
    private static final int JACKPOT_INTRO_TICKS = 44;
    private static final int ROUND_PROMOTE_TICKS = 42;       // ~2.1s 4R -> 10R promotion staging
    private static final int JACKPOT_ROUND_TIMEOUT_TICKS = 160;
    private static final int JACKPOT_END_TICKS = 32;
    private static final int ST_RESULT_TICKS = 70;           // ~3.5s RUSH end result screen
    private static final int ST_RESULT_REVIVAL_TICK = 52;    // ~2.6s trigger for rare result-screen Totem revival

    private final Key typeId;
    private final IntSupplier ballsPerMedalSupplier;
    private final @Nullable MessageService messages;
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
        PROMOTE_10R,
        TOTEM_REVIVAL,
        RULE_BREAK_10R,
        BLACKOUT_10R,
        ST_RESULT_REVIVAL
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
        this(typeId, settingId, state, stats, ballsPerMedalSupplier, null);
    }

    public PachinkoEngine(
            Key typeId,
            int settingId,
            PachinkoState state,
            SlotStats stats,
            IntSupplier ballsPerMedalSupplier,
            @Nullable MessageService messages
    ) {
        this.typeId = typeId;
        this.settingId = PachinkoSpec.clampSetting(settingId);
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
            PachinkoState.ShootLane next = state.shootLane.stepLeft();
            if (next != state.shootLane) {
                state.shootLane = next;
                context.playPlayerSound(Key.key("ui.button.click"), 0.7f, lanePitch(next));
                acted = true;
            }
        }
        if (right && !prevInputRight) {
            PachinkoState.ShootLane next = state.shootLane.stepRight();
            if (next != state.shootLane) {
                state.shootLane = next;
                context.playPlayerSound(Key.key("ui.button.click"), 0.7f, lanePitch(next));
                acted = true;
            }
        }

        if (jump && !prevInputJump && state.phase == PachinkoState.Phase.PUSH_CHANCE) {
            triggerPushReveal(context);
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

    private static float lanePitch(PachinkoState.ShootLane lane) {
        return switch (lane) {
            case LEFT -> 0.85f;
            case RIGHT -> 1.30f;
        };
    }

    private String overlayMsg(String key, String fallback) {
        return messages != null ? messages.getRaw(key) : fallback;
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

        // 1. Minimal top status banner (numeric/symbolic only)
        Component headerText;
        int headerBg;
        boolean isJackpot = isJackpotPhase();
        if (state.phase == PachinkoState.Phase.ST_RESULT) {
            headerText = null;
            headerBg = 0x00000000;
        } else if (isJackpot) {
            boolean isBig = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
            headerText = Component.text("R" + state.jackpotCurrentRound + "/"
                    + state.jackpotTotalRounds + "  +" + state.jackpotTotalPayout,
                    isBig ? NamedTextColor.AQUA : NamedTextColor.GOLD, TextDecoration.BOLD);
            headerBg = isBig ? 0xAA4C1D95 : 0xAA7F1D1D;
        } else if (state.mode == PachinkoState.Mode.ST) {
            String streakSuffix = overlayMsg("overlay.pachinko-streak-suffix", "連");
            String remPrefix = overlayMsg("overlay.pachinko-remaining-prefix", "残");
            String streak = state.rushStreak > 0 ? " [" + state.rushStreak + streakSuffix + "]" : "";
            if (state.stRemaining > 0 && state.stRemaining <= PachinkoSpec.ST_LAST_TENSION_SPINS) {
                boolean flash = ((tick / 3) % 2 == 0);
                headerText = Component.text("⚠ " + state.stRemaining + streak,
                        flash ? NamedTextColor.RED : NamedTextColor.GOLD, TextDecoration.BOLD);
                headerBg = flash ? 0xCC7F1D1D : 0xCC450A0A;
            } else {
                headerText = Component.text(remPrefix + state.stRemaining + streak,
                        NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD);
                headerBg = 0xAA3B0764;
            }
        } else {
            // Normal mode top header is omitted (covered by the data counter above the machine)
            headerText = null;
            headerBg = 0x00000000;
        }
        lines.add(new OverlayLine("header", -0.05, 0.44, 0.035, 0.21f, headerBg, true, headerText));

        // 2. Iconic minimal callouts ONLY (zero explanatory prose!)
        Component calloutText = null;
        int calloutBg = 0xCC000000;
        float calloutScale = 0.32f;
        double calloutUp = -0.06;

        if (state.leftShootWarningTicks > 0 && !isJackpot && state.mode == PachinkoState.Mode.NORMAL) {
            NamedTextColor warnCol = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.RED;
            calloutText = Component.text("<<<", warnCol, TextDecoration.BOLD);
            calloutBg = 0xDD7F1D1D;
            calloutScale = 0.36f;
            calloutUp = 0.04;
        } else {
            switch (state.phase) {
                case PUSH_CHANCE -> {
                    NamedTextColor col = ((tick / 4) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.WHITE;
                    calloutText = Component.text("PUSH", col, TextDecoration.BOLD);
                    calloutBg = 0xDDDC2626;
                    calloutScale = 0.34f;
                    calloutUp = -0.10;
                }
                case STREAK_CUTIN -> {
                    boolean highStreak = state.rushStreak >= 5;
                    NamedTextColor col = highStreak
                            ? (((tick / 2) % 2 == 0) ? NamedTextColor.AQUA : NamedTextColor.GOLD)
                            : NamedTextColor.GOLD;
                    calloutText = Component.text(state.rushStreak + overlayMsg("overlay.pachinko-streak-suffix", "連"), col, TextDecoration.BOLD);
                    calloutBg = highStreak ? 0xDD4C1D95 : 0xDD92400E;
                    calloutScale = 0.40f;
                    calloutUp = -0.14;
                }
                case ST_RESULT -> {
                    int streak = Math.max(1, state.rushStreak);
                    boolean runout = streak <= 1;
                    String payoutStr = String.format("%,d", state.rushTotalPayout);
                    calloutText = Component.text(streak + overlayMsg("overlay.pachinko-streak-suffix", "連"), runout ? NamedTextColor.GRAY : NamedTextColor.GOLD, TextDecoration.BOLD)
                            .append(Component.newline())
                            .append(Component.text("+" + payoutStr, runout ? NamedTextColor.WHITE : NamedTextColor.YELLOW, TextDecoration.BOLD));
                    calloutBg = runout ? 0xCC18181B : 0xCC4C1D95;
                    calloutScale = 0.32f;
                    calloutUp = 0.02;
                }
                case JACKPOT_INTRO -> {
                    boolean isBig = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
                    calloutText = Component.text(isBig ? "10R" : "4R", isBig ? NamedTextColor.AQUA : NamedTextColor.GOLD, TextDecoration.BOLD);
                    calloutBg = isBig ? 0xCC4C1D95 : 0xCCB45309;
                    calloutScale = 0.36f;
                    calloutUp = -0.12;
                }
                case ROUND_PROMOTE -> {
                    if (state.phaseTicks >= 16) {
                        NamedTextColor col = ((tick / 3) % 2 == 0) ? NamedTextColor.GOLD : NamedTextColor.AQUA;
                        calloutText = Component.text("10R", col, TextDecoration.BOLD);
                        calloutBg = 0xDD581C87;
                        calloutScale = 0.40f;
                        calloutUp = -0.06;
                    }
                }
                default -> {
                    // All story beats speak visually via graphics, ItemDisplay, virtual mobs, sounds, and particles!
                }
            }
        }
        boolean needRightShoot = (isJackpot || state.mode == PachinkoState.Mode.ST)
                && state.phase != PachinkoState.Phase.JACKPOT_END
                && state.phase != PachinkoState.Phase.ST_RESULT;
        if (calloutText == null && needRightShoot
                && state.shootLane == PachinkoState.ShootLane.LEFT) {
            NamedTextColor col = ((tick / 3) % 2 == 0) ? NamedTextColor.YELLOW : NamedTextColor.GOLD;
            calloutText = Component.text(">>>", col, TextDecoration.BOLD);
            calloutBg = 0xDD991B1B;
            calloutScale = 0.36f;
            calloutUp = 0.10;
        }
        lines.add(new OverlayLine("callout", -0.05, calloutUp, 0.055, calloutScale, calloutBg, true, calloutText));

        // 3. Compact bottom HUD (2 lanes: LEFT / RIGHT)
        String laneLabel = state.shootLane == PachinkoState.ShootLane.RIGHT
                ? overlayMsg("overlay.pachinko-lane-right", "右")
                : overlayMsg("overlay.pachinko-lane-left", "左");
        NamedTextColor laneColor = state.shootLane == PachinkoState.ShootLane.RIGHT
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
        float gentleSpin = (float) ((tick % 50) * (Math.PI * 2.0 / 50.0));

        switch (state.phase) {
            case SKULL_COLLECT -> {
                int count = Math.max(0, Math.min(3, state.skullStep));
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
            case CUT_IN -> {
                // Cut-in face is rendered on the map; keep only the weapon item stationary at bottom-right.
                items.add(new OverlayItem(
                        "weapon_hand",
                        0.34,
                        -0.22,
                        0.10,
                        0.21f,
                        (float) (Math.sin(tick * 0.25) * 0.20),
                        state.currentWeapon.itemKey(),
                        state.currentWeapon.glint()
                ));
            }
            case WITHER_SUMMON, BATTLE_CLASH, PUSH_CHANCE, BATTLE_FINISHER -> {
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
            case STREAK_CUTIN -> {
                if (state.rushStreak >= 5) {
                    items.add(new OverlayItem("streak_crest", -0.05, 0.24, 0.14, 0.28f, gentleSpin * 1.8f, "nether_star", true));
                }
            }
            case ST_RESULT -> {
                if (state.rushStreak >= 2) {
                    items.add(new OverlayItem("result_trophy", -0.05, 0.24, 0.13, 0.30f, gentleSpin, "nether_star", true));
                }
            }
            case JACKPOT_INTRO, ROUND_PROMOTE -> {
                boolean isBig = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
                items.add(new OverlayItem(
                        "trophy",
                        -0.05,
                        0.12,
                        0.13,
                        isBig ? 0.42f : 0.32f,
                        gentleSpin * (isBig ? 1.5f : 1.0f),
                        "nether_star",
                        true
                ));
            }
            case JACKPOT_ROUND -> {
                boolean isBig = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
                items.add(new OverlayItem(
                        "beacon_right",
                        0.34,
                        -0.22,
                        0.09,
                        0.21f,
                        gentleSpin,
                        "beacon",
                        true
                ));
                if (isBig) {
                    items.add(new OverlayItem(
                            "beacon_left",
                            -0.38,
                            -0.22,
                            0.09,
                            0.21f,
                            -gentleSpin,
                            "beacon",
                            true
                    ));
                    items.add(new OverlayItem(
                            "trophy_top",
                            -0.05,
                            0.24,
                            0.12,
                            0.24f,
                            gentleSpin * 1.6f,
                            "nether_star",
                            true
                    ));
                }
            }
            default -> {
            }
        }
        return items;
    }

    @Override
    public synchronized List<OverlayMob> getOverlayMobs(long tick) {
        List<OverlayMob> mobs = new ArrayList<>(2);

        // Wither Skeleton virtual mob in the front-right corner during SKULL_COLLECT combat!
        if (state.phase == PachinkoState.Phase.SKULL_COLLECT && state.phaseTicks < 38) {
            double hitShake = (state.phaseTicks >= 20 && state.phaseTicks <= 36 && (tick % 2 == 0)) ? 0.04 : 0.0;
            mobs.add(new OverlayMob(
                    "wskel_enemy",
                    0.32 + hitShake,
                    -0.34,
                    0.20,
                    35f,
                    0f,
                    0.18f,
                    "wither_skeleton"
            ));
        }

        // Scaled ally virtual mob stays anchored at the front-left corner (never swept during CUT_IN)
        if (state.allyJoined && state.currentAlly != PachinkoStaging.AllyType.NONE
                && state.currentAlly.entityKey() != null) {
            String key = state.currentAlly.entityKey();
            float baseScale = state.currentAlly.displayScale();

            if (state.phase == PachinkoState.Phase.BATTLE_CLASH
                    || state.phase == PachinkoState.Phase.CUT_IN
                    || state.phase == PachinkoState.Phase.PUSH_CHANCE
                    || state.phase == PachinkoState.Phase.BATTLE_FINISHER
                    || state.phase == PachinkoState.Phase.JACKPOT_INTRO
                    || state.phase == PachinkoState.Phase.ROUND_PROMOTE) {
                boolean activeStrike = state.phase == PachinkoState.Phase.BATTLE_FINISHER
                        || state.phase == PachinkoState.Phase.JACKPOT_INTRO
                        || state.phase == PachinkoState.Phase.ROUND_PROMOTE;
                double hop = activeStrike ? Math.abs(Math.sin(tick * 0.6)) * 0.06 : Math.sin(tick * 0.25) * 0.015;
                double forward = activeStrike ? 0.23 : 0.20;
                mobs.add(new OverlayMob(
                        "ally_mob",
                        -0.34,
                        -0.34 + hop,
                        forward,
                        -35f,
                        0f,
                        baseScale,
                        key
                ));
            }
        }

        return mobs;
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
        h = mixFp(h, state.shootLane.ordinal());
        h = mixFp(h, state.shooting ? 1L : 0L);
        h = mixFp(h, state.leftShootWarningTicks);
        h = mixFp(h, state.rightShootGuideTicks);
        h = mixFp(h, state.pushFlashTicks);
        h = mixFp(h, state.playerHp);
        h = mixFp(h, state.witherHp);
        h = mixFp(h, state.damageFlashTicks);
        h = mixFp(h, state.currentWeapon.ordinal());
        h = mixFp(h, state.currentCutIn.ordinal());
        h = mixFp(h, state.hesoReserves.size());
        h = mixFp(h, state.denchuReserves.size());
        for (int i = 0; i < 3; i++) {
            h = mixFp(h, state.displayDigits[i]);
            h = mixFp(h, Double.doubleToRawLongBits(state.reelOffset[i]));
        }
        List<PachinkoBall> balls = animator.getBalls();
        h = mixFp(h, balls.size());
        for (int i = 0; i < balls.size(); i++) {
            PachinkoBall b = balls.get(i);
            h = mixFp(h, Math.round(b.x));
            h = mixFp(h, Math.round(b.y));
        }
        // Windmill rotates continuously whenever board art is visible (not in silent blackout)
        if (state.phase != PachinkoState.Phase.BLACKOUT || state.phaseTicks >= 38) {
            h = mixFp(h, tick % 36L);
        }
        // Any active non-idle phase or warning/tension state may animate with tick
        if (state.phase != PachinkoState.Phase.IDLE
                || state.leftShootWarningTicks > 0
                || isAttackerOpen()
                || (state.mode == PachinkoState.Mode.ST && state.stRemaining > 0 && state.stRemaining <= PachinkoSpec.ST_LAST_TENSION_SPINS)) {
            h = mixFp(h, tick);
        }
        h = mixFp(h, debug ? 1L : 0L);
        if (debug) {
            h = mixFp(h, tick);
            h = mixFp(h, lastClickX);
            h = mixFp(h, lastClickY);
            h = mixFp(h, state.coin);
            h = mixFp(h, state.tray);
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
        return state.phase == PachinkoState.Phase.STREAK_CUTIN
                || state.phase == PachinkoState.Phase.JACKPOT_INTRO
                || state.phase == PachinkoState.Phase.ROUND_PROMOTE
                || state.phase == PachinkoState.Phase.JACKPOT_ROUND
                || state.phase == PachinkoState.Phase.JACKPOT_END;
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
        state.shooting = false;
        state.pausedByCancel = true;
        state.currentSpinConsumesSt = false;
        animator.clearBalls();
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.digestingReserveColor = null;
        state.skullStep = 0;
        state.skullTarget = 0;
        state.allyJoined = false;
        state.hasPushChance = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;
        state.currentSpinBlackout = false;
        state.currentSpinPromote = false;
        state.stResultRevival = false;
        state.doubleReach = false;
        state.pushFlashTicks = 0;
        state.leftShootWarningTicks = 0;
        state.playerHp = PachinkoState.MAX_PLAYER_HP;
        state.witherHp = PachinkoState.MAX_WITHER_HP;
        state.witherEffectTicks = 0;
        state.damageFlashTicks = 0;
        state.reelStopped = new boolean[]{true, true, true};
        state.reelStopping = new boolean[]{false, false, false};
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
        state.gamesSinceLastBonus = 0;
        state.shooting = false;
        state.shootLane = PachinkoState.ShootLane.LEFT;
        state.mode = PachinkoState.Mode.NORMAL;
        state.stRemaining = 0;
        state.rushStreak = 0;
        state.rushTotalPayout = 0;
        state.stResultRevival = false;
        state.lockedBallsPerMedal = 0;
        state.currentSpinConsumesSt = false;
        state.pausedByCancel = false;
        state.hesoReserves.clear();
        state.denchuReserves.clear();
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.digestingReserveColor = null;
        state.skullStep = 0;
        state.skullTarget = 0;
        state.allyJoined = false;
        state.hasPushChance = false;
        state.currentSpinRevival = false;
        state.currentSpinRuleBreak = false;
        state.currentSpinBlackout = false;
        state.currentSpinPromote = false;
        state.stResultRevival = false;
        state.doubleReach = false;
        state.pushFlashTicks = 0;
        state.leftShootWarningTicks = 0;
        state.playerHp = PachinkoState.MAX_PLAYER_HP;
        state.witherHp = PachinkoState.MAX_WITHER_HP;
        state.witherEffectTicks = 0;
        state.damageFlashTicks = 0;
        state.randomizeInitialReels(ThreadLocalRandom.current());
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
            debugForce = DebugForce.PROMOTE_10R;
        } else if (debugForce == DebugForce.PROMOTE_10R) {
            debugForce = DebugForce.TOTEM_REVIVAL;
        } else if (debugForce == DebugForce.TOTEM_REVIVAL) {
            debugForce = DebugForce.RULE_BREAK_10R;
        } else if (debugForce == DebugForce.RULE_BREAK_10R) {
            debugForce = DebugForce.BLACKOUT_10R;
        } else if (debugForce == DebugForce.BLACKOUT_10R) {
            debugForce = DebugForce.ST_RESULT_REVIVAL;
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
        return state.phase == PachinkoState.Phase.STREAK_CUTIN
                || state.phase == PachinkoState.Phase.JACKPOT_INTRO
                || state.phase == PachinkoState.Phase.ROUND_PROMOTE
                || state.phase == PachinkoState.Phase.JACKPOT_ROUND
                || state.phase == PachinkoState.Phase.JACKPOT_END;
    }

    public synchronized boolean isRushOrJackpot() {
        if (state.phase == PachinkoState.Phase.ST_RESULT) {
            return false;
        }
        return state.mode == PachinkoState.Mode.ST
                || state.phase == PachinkoState.Phase.STREAK_CUTIN
                || state.phase == PachinkoState.Phase.JACKPOT_INTRO
                || state.phase == PachinkoState.Phase.ROUND_PROMOTE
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
        if (state.rightShootGuideTicks > 0) state.rightShootGuideTicks--;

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
                boolean launchedInNormal = state.mode == PachinkoState.Mode.NORMAL && !isJackpotPhase();
                if (animator.launchBall(state.shootLane, settingId, denchuOpen, attackerOpen, rng, launchedInNormal)) {
                    if (launchedInNormal) {
                        stats.normalBallsSpent++;
                    }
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

        List<PachinkoBallAnimator.BallHit> hits = animator.stepTickHits();
        for (PachinkoBallAnimator.BallHit hit : hits) {
            handleBallHit(hit, rng, context);
        }

        advancePhase(rng, context);
    }

    @Override
    public synchronized void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context) {
        if (isAttack) return;

        PachinkoScreenRenderer.ButtonAction action = PachinkoScreenRenderer.hitTest(px, py);
        if (action == null) return;

        boolean acted = switch (action) {
            case PUSH_BUTTON -> {
                if (state.phase == PachinkoState.Phase.PUSH_CHANCE) {
                    triggerPushReveal(context);
                    yield true;
                }
                yield false;
            }
            case LEND_COINS -> {
                context.requestLend();
                yield true;
            }
            case WITHDRAW_MEDAL -> {
                context.requestWithdraw();
                yield true;
            }
            case CASHOUT -> {
                context.requestCashout();
                yield true;
            }
        };
        if (acted) {
            context.swingHand();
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

    private void handleBallHit(PachinkoBallAnimator.BallHit hit, RandomGenerator rng, MachineContext context) {
        switch (hit.type()) {
            case HESO -> {
                state.pausedByCancel = false;
                state.payOut += PachinkoSpec.HESO_PAYOUT;
                if (state.hesoReserves.size() < PachinkoSpec.MAX_RESERVES) {
                    PachinkoStaging.ReserveEntry entry = createReserveEntry(rng, state.mode == PachinkoState.Mode.ST)
                            .withCountedForRate(hit.launchedInNormal());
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
                state.pausedByCancel = false;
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
                    state.rushTotalPayout += PachinkoSpec.ATTACKER_PAYOUT;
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
        if (debugForce != null && debugForce != DebugForce.ST_RESULT_REVIVAL) {
            DebugForce f = debugForce;
            debugForce = null;
            return buildForcedReserve(f);
        }
        return PachinkoStaging.createReserve(rng, stMode);
    }

    private static PachinkoStaging.ReserveEntry buildForcedReserve(DebugForce f) {
        return switch (f) {
            case JACKPOT_4R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.SMALL_ROUNDS, true, false, false, false);
            case JACKPOT_10R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, false, false);
            case PROMOTE_10R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, false, true);
            case TOTEM_REVIVAL -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, true, false, false);
            case RULE_BREAK_10R -> PachinkoStaging.createForcedJackpot(PachinkoSpec.BIG_ROUNDS, true, false, true, false);
            case BLACKOUT_10R, ST_RESULT_REVIVAL -> PachinkoStaging.createForcedBlackout();
        };
    }

    private void advancePhase(RandomGenerator rng, MachineContext context) {
        boolean inSt = state.mode == PachinkoState.Mode.ST;
        switch (state.phase) {
            case IDLE -> {
                if (state.pausedByCancel) {
                    return;
                }
                if (!state.denchuReserves.isEmpty()) {
                    startDigitalSpin(state.denchuReserves.remove(0), true, rng);
                } else if (!state.hesoReserves.isEmpty()) {
                    PachinkoStaging.ReserveEntry entry = state.hesoReserves.remove(0);
                    startDigitalSpin(entry, entry.stDrawn(), rng);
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

                // Pseudo-continuous (疑似連): keep all 3 reels continuously spinning without stopping!
                if (state.skullStep < state.skullTarget) {
                    advanceColumn(0, 0.44);
                    advanceColumn(1, 0.54);
                    advanceColumn(2, 0.48);
                    if (state.phaseTicks >= 16) {
                        state.phase = PachinkoState.Phase.SKULL_COLLECT;
                        state.phaseTicks = 0;
                        context.spawnParticle("soul_fire_flame", 0.32, -0.25, 0.20, 12, 0.18, 0.03);
                    }
                    return;
                }

                boolean stLastZone = inSt && state.stRemaining > 0 && state.stRemaining <= PachinkoSpec.ST_LAST_TENSION_SPINS;
                if (stLastZone && state.phaseTicks == 1) {
                    context.playSound(SlotSound.PACHINKO_ST_HEARTBEAT);
                    if (state.stRemaining == 1) {
                        context.spawnParticle("soul_fire_flame", 0.0, 0.06, 0.18, 12, 0.24, 0.03);
                    }
                }
                int stop0Start = inSt ? (stLastZone ? 12 : 7) : 14;
                int stop2Start = inSt ? (stLastZone ? 22 : 13) : 26;
                int stop2End = stop2Start + STOP2_DUR_TICKS;
                int stop1Start = inSt ? (stLastZone ? 36 : 19) : 38;
                int stop1End = stop1Start + STOP1_DUR_TICKS;

                if (state.phaseTicks == stop0Start) {
                    beginSmoothStop(0, state.targetIndices[0], STOP0_DUR_TICKS);
                }
                if (state.phaseTicks == stop2Start) {
                    beginSmoothStop(2, state.targetIndices[2], STOP2_DUR_TICKS);
                }
                if (state.phaseTicks == stop1Start && !state.currentSpinReach) {
                    beginSmoothStop(1, state.targetIndices[1], STOP1_DUR_TICKS);
                }

                // Advance all 3 reels smoothly (decelerating if stopping, cruising if spinning)
                advanceColumn(0, 0.42);
                advanceColumn(1, state.reelStopped[2] ? 0.34 : 0.54);
                advanceColumn(2, 0.48);

                if (state.phaseTicks >= stop2End) {
                    if (state.currentSpinReach) {
                        snapColumnIndex(0, state.targetIndices[0]);
                        snapColumnIndex(2, state.targetIndices[2]);
                        state.phase = PachinkoState.Phase.REACH_ANNOUNCE;
                        state.phaseTicks = 0;
                        context.playSound(SlotSound.PACHINKO_REACH_ANNOUNCE);
                        context.spawnParticle("electric_spark", 0.0, 0.06, 0.16, 16, 0.28, 0.08);
                        return;
                    }
                }
                if (state.phaseTicks >= stop1End) {
                    snapColumnIndex(1, state.targetIndices[1]);
                    state.phase = PachinkoState.Phase.RESULT_DWELL;
                    state.phaseTicks = 0;
                }
            }
            case REACH_ANNOUNCE -> {
                state.phaseTicks++;
                scrollColumn(1, 0.22);
                int limit = inSt ? REACH_ANNOUNCE_ST_TICKS : REACH_ANNOUNCE_TICKS;
                if (state.phaseTicks == limit / 2) {
                    context.spawnParticle("end_rod", 0.0, 0.06, 0.16, 10, 0.26, 0.05);
                }
                if (state.phaseTicks >= limit) {
                    state.phase = PachinkoState.Phase.EQUIP_ACQUIRE;
                    state.phaseTicks = 0;
                    context.playSound(SlotSound.PACHINKO_REACH);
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
                boolean stLastZone = inSt && state.stRemaining > 0 && state.stRemaining <= PachinkoSpec.ST_LAST_TENSION_SPINS;
                int limit = inSt ? (stLastZone ? RESULT_DWELL_ST_LAST_TICKS : RESULT_DWELL_ST_TICKS) : RESULT_DWELL_TICKS;
                if (state.phaseTicks >= limit) {
                    finishMiss(rng, context);
                }
            }
            case SKULL_COLLECT -> {
                state.phaseTicks++;
                // All 3 reels stay spinning continuously throughout pseudo-continuous skull combat
                scrollColumn(0, 0.34);
                scrollColumn(1, 0.44);
                scrollColumn(2, 0.38);
                if (state.phaseTicks >= 18 && state.phaseTicks <= 36 && state.phaseTicks % 4 == 0) {
                    context.spawnParticle("soul_fire_flame", 0.32, -0.28, 0.20, 6, 0.14, 0.03);
                }
                if (state.phaseTicks == 20) {
                    context.playSound(SlotSound.PACHINKO_WSKEL_HURT);
                    context.spawnParticle("crit", 0.32, -0.26, 0.20, 12, 0.16, 0.06);
                } else if (state.phaseTicks == 36) {
                    context.playSound(SlotSound.PACHINKO_WSKEL_DEATH);
                    context.spawnParticle("soul_fire_flame", 0.32, -0.24, 0.20, 18, 0.20, 0.05);
                    context.spawnParticle("large_smoke", 0.32, -0.24, 0.20, 10, 0.18, 0.03);
                } else if (state.phaseTicks == 38) {
                    state.skullStep = Math.min(3, state.skullStep + 1);
                    state.pushFlashTicks = 5;
                    context.playSound(SlotSound.PACHINKO_PSEUDO_NEXT);
                    context.spawnParticle("end_rod", 0.0, 0.22, 0.14, 12, 0.20, 0.05);
                }
                if (state.phaseTicks >= SKULL_COLLECT_TICKS) {
                    state.phase = PachinkoState.Phase.SPINNING;
                    state.phaseTicks = 0;
                    state.reelStopped = new boolean[]{false, false, false};
                    state.reelStopping = new boolean[]{false, false, false};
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
                    context.spawnParticle("enchant", -0.34, -0.26, 0.20, 18, 0.18, 0.08);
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
                if (state.allyJoined && state.currentAlly != PachinkoStaging.AllyType.NONE && state.phaseTicks % 4 == 0) {
                    String auraKey = switch (state.currentCutIn) {
                        case BLUE -> "enchant";
                        case RED -> "flame";
                        case GOLD, RAINBOW -> "electric_spark";
                    };
                    context.spawnParticle(auraKey, -0.34, -0.26, 0.20, 8, 0.14, 0.04);
                    if (state.currentCutIn == PachinkoStaging.CutInColor.GOLD
                            || state.currentCutIn == PachinkoStaging.CutInColor.RAINBOW) {
                        context.spawnParticle("end_rod", -0.34, -0.24, 0.20, 4, 0.12, 0.03);
                    }
                }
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
                if (state.allyJoined && state.currentAlly != PachinkoStaging.AllyType.NONE && state.phaseTicks % 5 == 0) {
                    context.spawnParticle("end_rod", -0.34, -0.26, 0.22, 6, 0.14, 0.04);
                    context.spawnParticle("flame", -0.34, -0.28, 0.22, 4, 0.12, 0.02);
                }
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
                        state.allyJoined = false;
                        state.phase = PachinkoState.Phase.DEFEAT_COOLDOWN;
                        state.phaseTicks = 0;
                    }
                }
            }
            case DEFEAT_COOLDOWN -> {
                state.phaseTicks++;
                if (state.phaseTicks >= DEFEAT_COOLDOWN_TICKS) {
                    finishMiss(rng, context);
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
            case STREAK_CUTIN -> {
                state.phaseTicks++;
                if (state.phaseTicks == 1) {
                    context.spawnParticle("electric_spark", 0.0, 0.08, 0.20, 22, 0.30, 0.10);
                } else if (state.phaseTicks % 8 == 0) {
                    context.spawnParticle("firework", 0.0, 0.10, 0.20, 12, 0.28, 0.08);
                }
                if (state.phaseTicks >= STREAK_CUTIN_TICKS) {
                    startJackpotIntro(context);
                }
            }
            case JACKPOT_INTRO -> {
                state.phaseTicks++;
                boolean isBig = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
                if (state.phaseTicks % 10 == 0) {
                    if (isBig) {
                        context.spawnParticle("firework", 0.0, 0.14, 0.22, 24, 0.32, 0.12);
                        context.spawnParticle("end_rod", 0.0, 0.16, 0.20, 12, 0.28, 0.06);
                    } else {
                        context.spawnParticle("flame", 0.0, 0.12, 0.18, 12, 0.24, 0.05);
                        context.spawnParticle("firework", 0.0, 0.14, 0.20, 10, 0.24, 0.08);
                    }
                }
                if (state.phaseTicks >= JACKPOT_INTRO_TICKS) {
                    if (state.currentSpinPromote && state.currentSpinRounds >= PachinkoSpec.BIG_ROUNDS) {
                        state.currentSpinPromote = false;
                        state.phase = PachinkoState.Phase.ROUND_PROMOTE;
                        state.phaseTicks = 0;
                        context.playSound(SlotSound.PACHINKO_ROUND_PROMOTE);
                    } else {
                        beginJackpotRounds();
                    }
                }
            }
            case ROUND_PROMOTE -> {
                state.phaseTicks++;
                if (state.phaseTicks == 16) {
                    state.jackpotTotalRounds = PachinkoSpec.BIG_ROUNDS;
                    state.pushFlashTicks = 12;
                    context.spawnParticle("firework", 0.0, 0.14, 0.22, 32, 0.34, 0.14);
                    context.spawnParticle("end_rod", 0.0, 0.14, 0.20, 22, 0.30, 0.08);
                    context.spawnParticle("totem_of_undying", 0.0, 0.10, 0.22, 24, 0.28, 0.12);
                } else if (state.phaseTicks > 16 && state.phaseTicks % 8 == 0) {
                    context.spawnParticle("firework", 0.0, 0.14, 0.20, 14, 0.28, 0.10);
                }
                if (state.phaseTicks >= ROUND_PROMOTE_TICKS) {
                    beginJackpotRounds();
                }
            }
            case JACKPOT_ROUND -> {
                state.phaseTicks++;
                boolean isBig = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
                if (isBig) {
                    if (state.phaseTicks % 12 == 0) {
                        context.spawnParticle("firework", 0.0, 0.16, 0.20, 12, 0.30, 0.08);
                        context.spawnParticle("end_rod", 0.0, 0.18, 0.18, 8, 0.28, 0.05);
                    }
                } else if (state.phaseTicks % 20 == 0) {
                    context.spawnParticle("flame", 0.0, 0.16, 0.18, 8, 0.24, 0.04);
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
                        state.rightShootGuideTicks = 60;
                        context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null);
                    } else {
                        state.mode = PachinkoState.Mode.NORMAL;
                        state.stRemaining = 0;
                        state.rushStreak = 0;
                        state.rushTotalPayout = 0;
                    }
                    state.phase = PachinkoState.Phase.IDLE;
                    state.phaseTicks = 0;
                    state.jackpotTotalRounds = 0;
                    state.jackpotCurrentRound = 0;
                    state.jackpotRoundBalls = 0;
                }
            }
            case ST_RESULT -> {
                state.phaseTicks++;
                if (state.rushStreak >= 2 && state.phaseTicks % 14 == 0) {
                    context.spawnParticle("end_rod", 0.0, 0.12, 0.18, 8, 0.26, 0.04);
                }
                if (state.stResultRevival && state.phaseTicks >= ST_RESULT_REVIVAL_TICK) {
                    state.stResultRevival = false;
                    state.currentSpinJackpot = true;
                    state.currentSpinReach = true;
                    state.currentSpinRounds = PachinkoSpec.BIG_ROUNDS;
                    state.currentSpinEnterSt = true;
                    state.currentSpinPromote = false;
                    state.currentSpinRevival = false;
                    state.currentReachDigit = 7;
                    state.currentPayLine = PachinkoStaging.PayLine.CENTER;
                    state.targetIndices = PachinkoStaging.computeTargetIndices(
                            rng, true, true, 7, PachinkoStaging.PayLine.CENTER
                    );
                    state.doubleReach = PachinkoStaging.evaluateReachLines(
                            state.targetIndices[0], state.targetIndices[2]
                    ).size() >= 2;
                    state.phase = PachinkoState.Phase.REVIVAL;
                    state.phaseTicks = 0;
                    state.pushFlashTicks = 12;
                    state.playerHp = PachinkoState.MAX_PLAYER_HP;
                    state.witherEffectTicks = 0;
                    state.witherHp = 0;
                    context.playSound(SlotSound.PACHINKO_TOTEM_REVIVE);
                    context.spawnParticle("totem_of_undying", 0.0, 0.05, 0.22, 36, 0.30, 0.16);
                    return;
                }
                if (state.phaseTicks >= ST_RESULT_TICKS) {
                    state.mode = PachinkoState.Mode.NORMAL;
                    state.stRemaining = 0;
                    state.rushStreak = 0;
                    state.rushTotalPayout = 0;
                    state.stResultRevival = false;
                    state.phase = PachinkoState.Phase.IDLE;
                    state.phaseTicks = 0;
                }
            }
        }
    }

    private void beginJackpotRounds() {
        state.allyJoined = false;
        state.phase = PachinkoState.Phase.JACKPOT_ROUND;
        state.phaseTicks = 0;
        state.jackpotCurrentRound = 1;
        state.jackpotRoundBalls = 0;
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
        state.currentSpinRevival = false;
        state.currentSpinBlackout = false;
        state.witherEffectTicks = 0;
        state.leftShootWarningTicks = 0;
        state.rightShootGuideTicks = 60;

        long hitGames = state.gamesSinceLastBonus;
        boolean isRushHit = state.currentSpinRounds >= PachinkoSpec.BIG_ROUNDS || state.currentSpinEnterSt;
        boolean continuesChain = state.rushStreak >= 1;
        state.gamesSinceLastBonus = 0;
        stats.totalBonusCount++;
        if (isRushHit) {
            stats.totalBigBonusCount++;
        }
        stats.recordHit(hitGames, isRushHit, continuesChain);
        stats.recordSlumpPoint(stats.totalGameCount, getNetProfitMedals(), true);
        state.rushStreak++;
        boolean promote = state.currentSpinPromote && state.currentSpinRounds >= PachinkoSpec.BIG_ROUNDS;
        state.jackpotTotalRounds = promote ? PachinkoSpec.SMALL_ROUNDS : state.currentSpinRounds;
        state.jackpotCurrentRound = 0;
        state.jackpotRoundBalls = 0;
        state.jackpotTotalPayout = 0;
        state.jackpotEnterSt = state.currentSpinEnterSt;

        if (state.rushStreak >= 2) {
            state.phase = PachinkoState.Phase.STREAK_CUTIN;
            state.phaseTicks = 0;
            state.pushFlashTicks = 8;
            context.playSound(SlotSound.PACHINKO_CUT_IN);
            context.spawnParticle("firework", 0.0, 0.12, 0.22, 22, 0.30, 0.12);
        } else {
            startJackpotIntro(context);
        }
    }

    private void startJackpotIntro(MachineContext context) {
        state.phase = PachinkoState.Phase.JACKPOT_INTRO;
        state.phaseTicks = 0;
        boolean isBigDisplay = state.jackpotTotalRounds >= PachinkoSpec.BIG_ROUNDS;
        if (isBigDisplay) {
            context.spawnParticle("firework", 0.0, 0.12, 0.22, 30, 0.32, 0.14);
            context.spawnParticle("end_rod", 0.0, 0.12, 0.18, 20, 0.28, 0.07);
        } else {
            context.spawnParticle("flame", 0.0, 0.12, 0.20, 18, 0.26, 0.06);
            context.spawnParticle("firework", 0.0, 0.12, 0.20, 14, 0.26, 0.09);
        }
        context.playSound(SlotSound.PACHINKO_WITHER_WIN, 0, () ->
                context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null));
    }

    private void finishMiss(RandomGenerator rng, MachineContext context) {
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
        state.currentSpinPromote = false;
        state.stResultRevival = false;
        state.doubleReach = false;
        state.witherEffectTicks = 0;
        state.playerHp = PachinkoState.MAX_PLAYER_HP;
        state.witherHp = PachinkoState.MAX_WITHER_HP;

        boolean consumesSt = state.currentSpinConsumesSt;
        state.currentSpinConsumesSt = false;
        if (state.mode == PachinkoState.Mode.ST && consumesSt) {
            state.stRemaining--;
            if (state.stRemaining <= 0) {
                state.stRemaining = 0;
                boolean forcedRevive = (debugForce == DebugForce.ST_RESULT_REVIVAL);
                if (forcedRevive) {
                    debugForce = null;
                }
                state.stResultRevival = forcedRevive || rng.nextInt(100) < 3;
                state.phase = PachinkoState.Phase.ST_RESULT;
                state.phaseTicks = 0;
                context.playSound(state.rushStreak >= 2
                        ? SlotSound.PACHINKO_RUSH_END_CLEAR
                        : SlotSound.PACHINKO_RUSH_END_RUNOUT);
                return;
            }
        }
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
    }

    private void beginSmoothStop(int col, int targetStripIndex, int durationTicks) {
        int target = PachinkoStaging.wrapIndex(targetStripIndex);
        double start = wrapOffset(state.reelOffset[col]);
        double forward = wrapOffset(target - start);
        if (forward < 0.75) {
            forward += 9.0;
        }
        state.reelStopped[col] = false;
        state.reelStopping[col] = true;
        state.reelStopStartOffset[col] = start;
        state.reelStopTargetOffset[col] = start + forward;
        state.reelStopElapsed[col] = 0;
        state.reelStopDuration[col] = Math.max(1, durationTicks);
    }

    private void advanceColumn(int col, double cruiseSpeed) {
        if (state.reelStopped[col]) {
            return;
        }
        if (state.reelStopping[col]) {
            state.reelStopElapsed[col]++;
            int dur = Math.max(1, state.reelStopDuration[col]);
            if (state.reelStopElapsed[col] >= dur) {
                int targetIdx = PachinkoStaging.wrapIndex((int) Math.round(state.reelStopTargetOffset[col]));
                snapColumnIndex(col, targetIdx);
                return;
            }
            double t = (double) state.reelStopElapsed[col] / dur;
            // Subtle ease-out-back curve (decelerates smoothly with a crisp micro-settle)
            double c1 = 0.65;
            double c3 = c1 + 1.0;
            double tm1 = t - 1.0;
            double eased = 1.0 + c3 * tm1 * tm1 * tm1 + c1 * tm1 * tm1;
            double start = state.reelStopStartOffset[col];
            double delta = state.reelStopTargetOffset[col] - start;
            double next = wrapOffset(start + delta * eased);
            state.reelOffset[col] = next;
            int idx = ((int) Math.floor(next)) % 9;
            state.displayDigits[col] = PachinkoStaging.digitAt(col, idx);
            return;
        }
        scrollColumn(col, cruiseSpeed);
    }

    private static double wrapOffset(double v) {
        double m = v % 9.0;
        return m < 0 ? m + 9.0 : m;
    }

    private void scrollColumn(int col, double speed) {
        state.reelStopped[col] = false;
        state.reelStopping[col] = false;
        double next = wrapOffset(state.reelOffset[col] + speed);
        state.reelOffset[col] = next;
        int idx = ((int) Math.floor(next)) % 9;
        state.displayDigits[col] = PachinkoStaging.digitAt(col, idx);
    }

    private void snapColumnIndex(int col, int stripIndex) {
        int idx = PachinkoStaging.wrapIndex(stripIndex);
        state.reelStopped[col] = true;
        state.reelStopping[col] = false;
        state.reelOffset[col] = idx;
        state.displayDigits[col] = PachinkoStaging.digitAt(col, idx);
    }

    private void startDigitalSpin(PachinkoStaging.ReserveEntry entry, boolean consumesSt, RandomGenerator rng) {
        state.gameCount++;
        state.gamesSinceLastBonus++;
        stats.totalGameCount++;
        if (!consumesSt && entry.countedForRate()) {
            stats.normalGameCount++;
        }
        stats.recordSlumpPoint(stats.totalGameCount, getNetProfitMedals(), false);
        state.currentSpinConsumesSt = consumesSt;

        PachinkoStaging.ReserveEntry active = entry;
        if (debugForce != null && debugForce != DebugForce.ST_RESULT_REVIVAL) {
            DebugForce f = debugForce;
            debugForce = null;
            active = buildForcedReserve(f);
        }

        state.activeReserve = active;
        state.digestingReserveColor = active.color();
        state.skullStep = 0;
        state.skullTarget = Math.max(0, Math.min(3, active.skullCount()));
        state.currentWeapon = active.weapon();
        state.currentWitherAttack = active.witherAttack();
        state.currentAlly = active.ally();
        state.currentCutIn = active.cutIn();
        state.allyJoined = false;
        state.hasPushChance = active.hasPushChance();
        state.currentSpinRevival = active.revival();
        state.currentSpinRuleBreak = active.ruleBreak();
        state.currentSpinBlackout = active.blackout();
        state.currentSpinPromote = active.promoteTo10R();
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
        state.reelStopping = new boolean[]{false, false, false};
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
                && state.phase != PachinkoState.Phase.STREAK_CUTIN
                && state.phase != PachinkoState.Phase.JACKPOT_INTRO
                && state.phase != PachinkoState.Phase.ROUND_PROMOTE
                && state.phase != PachinkoState.Phase.JACKPOT_ROUND
                && state.phase != PachinkoState.Phase.ST_RESULT;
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
