// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.pachinko;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

public class PachinkoState {
    private static final Gson GSON = new Gson();

    public static final int MAX_PLAYER_HP = 20;
    public static final int MAX_WITHER_HP = 100;

    public enum Mode {
        NORMAL,
        ST
    }

    public enum ShootLane {
        LEFT,
        RIGHT;

        public ShootLane stepLeft() {
            return LEFT;
        }

        public ShootLane stepRight() {
            return RIGHT;
        }
    }

    public enum Phase {
        IDLE,
        SPINNING,
        REACH_ANNOUNCE,
        RESULT_DWELL,
        BLACKOUT,
        SKULL_COLLECT,
        EQUIP_ACQUIRE,
        WITHER_SUMMON,
        BATTLE_CLASH,
        CUT_IN,
        PUSH_CHANCE,
        BATTLE_FINISHER,
        BATTLE_DEFEAT,
        DEFEAT_COOLDOWN,
        REVIVAL,
        STREAK_CUTIN,
        JACKPOT_INTRO,
        ROUND_PROMOTE,
        JACKPOT_ROUND,
        JACKPOT_END,
        ST_RESULT
    }

    public long coin;
    public long tray;
    public long payOut;
    public long gameCount;
    public long gamesSinceLastBonus = 0L;

    public boolean shooting = false;
    public boolean seated = false;
    public ShootLane shootLane = ShootLane.LEFT;
    public Mode mode = Mode.NORMAL;
    public int stRemaining = 0;
    public int rushStreak = 0;
    public int rushTotalPayout = 0;
    public boolean stResultRevival = false;
    public int lockedBallsPerMedal = 0;
    public boolean currentSpinConsumesSt = false;
    public boolean pausedByCancel = false;

    public List<PachinkoStaging.ReserveEntry> hesoReserves = new ArrayList<>();
    public List<PachinkoStaging.ReserveEntry> denchuReserves = new ArrayList<>();

    public Phase phase = Phase.IDLE;
    public int phaseTicks = 0;
    public int[] displayDigits = {7, 7, 7};
    public int[] targetIndices = {6, 6, 7};
    public double[] reelOffset = {6.0, 6.0, 7.0};
    public boolean[] reelStopped = {true, true, true};
    public boolean[] reelStopping = {false, false, false};
    public double[] reelStopStartOffset = {6.0, 6.0, 7.0};
    public double[] reelStopTargetOffset = {6.0, 6.0, 7.0};
    public int[] reelStopElapsed = {0, 0, 0};
    public int[] reelStopDuration = {10, 12, 10};

    public @Nullable PachinkoStaging.ReserveEntry activeReserve = null;
    public @Nullable PachinkoStaging.ReserveColor digestingReserveColor = null;
    public int skullStep = 0;
    public int skullTarget = 0;
    public PachinkoStaging.WeaponTier currentWeapon = PachinkoStaging.WeaponTier.IRON_SWORD;
    public PachinkoStaging.WitherAttack currentWitherAttack = PachinkoStaging.WitherAttack.BLACK_SKULL;
    public PachinkoStaging.AllyType currentAlly = PachinkoStaging.AllyType.NONE;
    public PachinkoStaging.CutInColor currentCutIn = PachinkoStaging.CutInColor.BLUE;
    public boolean allyJoined = false;
    public boolean hasPushChance = false;
    public boolean currentSpinRevival = false;
    public boolean currentSpinRuleBreak = false;
    public boolean currentSpinBlackout = false;
    public boolean currentSpinPromote = false;
    public int currentReachDigit = 7;
    public PachinkoStaging.PayLine currentPayLine = PachinkoStaging.PayLine.CENTER;
    public boolean doubleReach = false;
    public int pushFlashTicks = 0;
    public int leftShootWarningTicks = 0;
    public int rightShootGuideTicks = 0;

    public int playerHp = MAX_PLAYER_HP;
    public int witherHp = MAX_WITHER_HP;
    public int witherEffectTicks = 0;
    public int damageFlashTicks = 0;

    public boolean currentSpinJackpot = false;
    public boolean currentSpinReach = false;
    public int currentSpinRounds = 0;
    public boolean currentSpinEnterSt = false;

    public int jackpotTotalRounds = 0;
    public int jackpotCurrentRound = 0;
    public int jackpotRoundBalls = 0;
    public int jackpotTotalPayout = 0;
    public boolean jackpotEnterSt = false;

    public boolean isStoryBattlePhase() {
        return phase == Phase.EQUIP_ACQUIRE
                || phase == Phase.WITHER_SUMMON
                || phase == Phase.BATTLE_CLASH
                || phase == Phase.CUT_IN
                || phase == Phase.PUSH_CHANCE
                || phase == Phase.BATTLE_FINISHER
                || phase == Phase.BATTLE_DEFEAT
                || phase == Phase.REVIVAL;
    }

    public PachinkoState copy() {
        PachinkoState c = new PachinkoState();
        c.coin = coin;
        c.tray = tray;
        c.payOut = payOut;
        c.gameCount = gameCount;
        c.gamesSinceLastBonus = gamesSinceLastBonus;
        c.shooting = shooting;
        c.seated = seated;
        c.shootLane = shootLane;
        c.mode = mode;
        c.stRemaining = stRemaining;
        c.rushStreak = rushStreak;
        c.rushTotalPayout = rushTotalPayout;
        c.stResultRevival = stResultRevival;
        c.lockedBallsPerMedal = lockedBallsPerMedal;
        c.currentSpinConsumesSt = currentSpinConsumesSt;
        c.pausedByCancel = pausedByCancel;
        c.hesoReserves = new ArrayList<>(hesoReserves);
        c.denchuReserves = new ArrayList<>(denchuReserves);
        c.phase = phase;
        c.phaseTicks = phaseTicks;
        c.displayDigits = displayDigits.clone();
        c.targetIndices = targetIndices.clone();
        c.reelOffset = reelOffset.clone();
        c.reelStopped = reelStopped.clone();
        c.reelStopping = reelStopping.clone();
        c.reelStopStartOffset = reelStopStartOffset.clone();
        c.reelStopTargetOffset = reelStopTargetOffset.clone();
        c.reelStopElapsed = reelStopElapsed.clone();
        c.reelStopDuration = reelStopDuration.clone();
        c.activeReserve = activeReserve;
        c.digestingReserveColor = digestingReserveColor;
        c.skullStep = skullStep;
        c.skullTarget = skullTarget;
        c.currentWeapon = currentWeapon;
        c.currentWitherAttack = currentWitherAttack;
        c.currentAlly = currentAlly;
        c.currentCutIn = currentCutIn;
        c.allyJoined = allyJoined;
        c.hasPushChance = hasPushChance;
        c.currentSpinRevival = currentSpinRevival;
        c.currentSpinRuleBreak = currentSpinRuleBreak;
        c.currentSpinBlackout = currentSpinBlackout;
        c.currentSpinPromote = currentSpinPromote;
        c.currentReachDigit = currentReachDigit;
        c.currentPayLine = currentPayLine;
        c.doubleReach = doubleReach;
        c.pushFlashTicks = pushFlashTicks;
        c.leftShootWarningTicks = leftShootWarningTicks;
        c.rightShootGuideTicks = rightShootGuideTicks;
        c.playerHp = playerHp;
        c.witherHp = witherHp;
        c.witherEffectTicks = witherEffectTicks;
        c.damageFlashTicks = damageFlashTicks;
        c.currentSpinJackpot = currentSpinJackpot;
        c.currentSpinReach = currentSpinReach;
        c.currentSpinRounds = currentSpinRounds;
        c.currentSpinEnterSt = currentSpinEnterSt;
        c.jackpotTotalRounds = jackpotTotalRounds;
        c.jackpotCurrentRound = jackpotCurrentRound;
        c.jackpotRoundBalls = jackpotRoundBalls;
        c.jackpotTotalPayout = jackpotTotalPayout;
        c.jackpotEnterSt = jackpotEnterSt;
        return c;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public String toStateJson() {
        return toJson();
    }

    public static PachinkoState fromState(long coin, long tray, long payOut, long gameCount, @Nullable String stateJson) {
        PachinkoState parsed = fromJson(stateJson);
        parsed.coin = Math.max(0L, coin);
        parsed.tray = Math.max(0L, tray);
        parsed.payOut = Math.max(0L, payOut);
        parsed.gameCount = Math.max(0L, gameCount);
        parsed.sanitize();
        return parsed;
    }

    public void randomizeInitialReels(RandomGenerator rng) {
        applyStoppedReelIndices(PachinkoStaging.pickRandomNonWinIndices(rng));
    }

    public void applyStoppedReelIndices(int[] indices) {
        int c0 = PachinkoStaging.wrapIndex(indices[0]);
        int c1 = PachinkoStaging.wrapIndex(indices[1]);
        int c2 = PachinkoStaging.wrapIndex(indices[2]);
        this.targetIndices = new int[]{c0, c1, c2};
        this.reelOffset = new double[]{c0, c1, c2};
        this.reelStopStartOffset = new double[]{c0, c1, c2};
        this.reelStopTargetOffset = new double[]{c0, c1, c2};
        this.displayDigits = new int[]{
                PachinkoStaging.digitAt(0, c0),
                PachinkoStaging.digitAt(1, c1),
                PachinkoStaging.digitAt(2, c2)
        };
        this.reelStopped = new boolean[]{true, true, true};
        this.reelStopping = new boolean[]{false, false, false};
    }

    private static PachinkoState createRandomizedDefault() {
        PachinkoState state = new PachinkoState();
        state.randomizeInitialReels(ThreadLocalRandom.current());
        return state;
    }

    public static PachinkoState fromJson(@Nullable String json) {
        if (json == null || json.isBlank()) {
            return createRandomizedDefault();
        }
        try {
            PachinkoState parsed = GSON.fromJson(json, PachinkoState.class);
            if (parsed == null) {
                return createRandomizedDefault();
            }
            parsed.sanitize();
            return parsed;
        } catch (JsonSyntaxException e) {
            return createRandomizedDefault();
        }
    }

    public void sanitize() {
        if (shootLane == null) shootLane = ShootLane.LEFT;
        if (mode == null) mode = Mode.NORMAL;
        if (phase == null) phase = Phase.IDLE;
        if (hesoReserves == null) hesoReserves = new ArrayList<>();
        if (denchuReserves == null) denchuReserves = new ArrayList<>();
        hesoReserves = sanitizeReserveList(hesoReserves);
        denchuReserves = sanitizeReserveList(denchuReserves);
        if (displayDigits == null || displayDigits.length != 3) displayDigits = new int[]{7, 7, 7};
        if (targetIndices == null || targetIndices.length != 3) targetIndices = new int[]{6, 6, 7};
        if (reelOffset == null || reelOffset.length != 3) reelOffset = new double[]{6.0, 6.0, 7.0};
        if (reelStopped == null || reelStopped.length != 3) reelStopped = new boolean[]{true, true, true};
        if (reelStopping == null || reelStopping.length != 3) reelStopping = new boolean[]{false, false, false};
        if (reelStopStartOffset == null || reelStopStartOffset.length != 3) reelStopStartOffset = new double[]{6.0, 6.0, 7.0};
        if (reelStopTargetOffset == null || reelStopTargetOffset.length != 3) reelStopTargetOffset = new double[]{6.0, 6.0, 7.0};
        if (reelStopElapsed == null || reelStopElapsed.length != 3) reelStopElapsed = new int[]{0, 0, 0};
        if (reelStopDuration == null || reelStopDuration.length != 3) reelStopDuration = new int[]{10, 12, 10};
        if (currentWeapon == null) currentWeapon = PachinkoStaging.WeaponTier.IRON_SWORD;
        if (currentWitherAttack == null) currentWitherAttack = PachinkoStaging.WitherAttack.BLACK_SKULL;
        if (currentAlly == null) currentAlly = PachinkoStaging.AllyType.NONE;
        if (currentCutIn == null) currentCutIn = PachinkoStaging.CutInColor.BLUE;
        if (currentPayLine == null) currentPayLine = PachinkoStaging.PayLine.CENTER;
        if (currentReachDigit < 1 || currentReachDigit > 9) currentReachDigit = 7;
        if (skullStep < 0) skullStep = 0;
        if (skullTarget < 0) skullTarget = 0;
        if (rushStreak < 0) rushStreak = 0;
        if (rushTotalPayout < 0) rushTotalPayout = 0;
        if (stRemaining < 0) stRemaining = 0;
        if (lockedBallsPerMedal < 0) lockedBallsPerMedal = 0;
        if (playerHp < 0 || playerHp > MAX_PLAYER_HP) playerHp = MAX_PLAYER_HP;
        if (witherHp < 0 || witherHp > MAX_WITHER_HP) witherHp = MAX_WITHER_HP;
        if (witherEffectTicks < 0) witherEffectTicks = 0;
        if (damageFlashTicks < 0) damageFlashTicks = 0;
        if (leftShootWarningTicks < 0) leftShootWarningTicks = 0;
        if (rightShootGuideTicks < 0) rightShootGuideTicks = 0;
        if (coin < 0) coin = 0;
        if (tray < 0) tray = 0;
        if (payOut < 0) payOut = 0;
        if (gameCount < 0) gameCount = 0;
        if (gamesSinceLastBonus < 0) gamesSinceLastBonus = 0;
        if (activeReserve != null) {
            activeReserve = sanitizeReserve(activeReserve);
        }
    }

    private static List<PachinkoStaging.ReserveEntry> sanitizeReserveList(List<PachinkoStaging.ReserveEntry> list) {
        List<PachinkoStaging.ReserveEntry> cleaned = new ArrayList<>(Math.min(list.size(), PachinkoSpec.MAX_RESERVES));
        for (PachinkoStaging.ReserveEntry entry : list) {
            if (entry != null && cleaned.size() < PachinkoSpec.MAX_RESERVES) {
                cleaned.add(sanitizeReserve(entry));
            }
        }
        return cleaned;
    }

    private static PachinkoStaging.ReserveEntry sanitizeReserve(PachinkoStaging.ReserveEntry e) {
        PachinkoStaging.ReserveColor col = e.color() != null ? e.color() : PachinkoStaging.ReserveColor.WHITE;
        PachinkoStaging.WeaponTier wp = e.weapon() != null ? e.weapon() : PachinkoStaging.WeaponTier.IRON_SWORD;
        PachinkoStaging.WitherAttack atk = e.witherAttack() != null ? e.witherAttack() : PachinkoStaging.WitherAttack.BLACK_SKULL;
        PachinkoStaging.AllyType ally = e.ally() != null ? e.ally() : PachinkoStaging.AllyType.NONE;
        PachinkoStaging.PayLine line = e.payLine() != null ? e.payLine() : PachinkoStaging.PayLine.CENTER;
        PachinkoStaging.CutInColor cutIn = e.cutIn() != null ? e.cutIn() : PachinkoStaging.CutInColor.BLUE;
        int digit = (e.reachDigit() >= 1 && e.reachDigit() <= 9) ? e.reachDigit() : 7;
        int skulls = Math.max(0, Math.min(3, e.skullCount()));
        return new PachinkoStaging.ReserveEntry(
                e.jackpot(), e.reach(), e.rounds(), e.enterSt(),
                col, skulls, wp, atk, ally, e.hasPushChance(), e.revival(), e.ruleBreak(),
                digit, line, cutIn, e.blackout(), e.promoteTo10R(), e.stDrawn(), e.countedForRate()
        );
    }
}
