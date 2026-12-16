// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.mining;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

/**
 * Persistent state for P MINING RUSH.
 */
public class MiningPachinkoState {
    private static final Gson GSON = new Gson();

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
        MINING_SPIN,
        SUDDEN_EVENT,
        ORE_MINE,
        PSEUDO_CONTINUE,
        REACH_ANNOUNCE,
        STRUCTURE_SP,
        PUSH_CHANCE,
        REACH_REVEAL,
        MISS_DWELL,
        TNT_REVIVAL,
        BONUS_JUDGE,
        JACKPOT_INTRO,
        JACKPOT_ROUND,
        LT_PROMOTE,
        JACKPOT_END,
        RUSH_RESULT,
        YUTIME_ENTRY
    }

    public long coin;
    public long tray;
    public long payOut;
    public long gameCount;
    public long gamesSinceLastBonus = 0L;
    public int yutimeNormalSpins = 0;
    public boolean yutimeActive = false;

    public boolean shooting = false;
    public boolean seated = false;
    public ShootLane shootLane = ShootLane.LEFT;
    public MiningPachinkoSpec.Mode mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
    public int stRemaining = 0;
    public int rushStreak = 0;
    public int rushTotalPayout = 0;
    public boolean resultTntRevival = false;
    public int lockedBallsPerMedal = 0;
    public boolean currentSpinConsumesSt = false;
    public boolean pausedByCancel = false;

    // Mining world depth & cave biome chance zone
    public int depthY = 40;
    public MiningPachinkoSpec.CaveBiome activeBiome = MiningPachinkoSpec.CaveBiome.NONE;
    public int biomeRemainingSpins = 0;

    // Reserves (max 4 each)
    public List<MiningPachinkoStaging.ReserveEntry> hesoReserves = new ArrayList<>();
    public List<MiningPachinkoStaging.ReserveEntry> denchuReserves = new ArrayList<>();

    // Phase & reel state
    public Phase phase = Phase.IDLE;
    public int phaseTicks = 0;
    public int[] displayDigits = {1, 5, 3};
    public int[] targetIndices = {0, 4, 2};
    public double[] reelOffset = {0.0, 4.0, 2.0};
    public boolean[] reelStopped = {true, true, true};
    public boolean[] reelStopping = {false, false, false};
    public double[] reelStopStartOffset = {0.0, 4.0, 2.0};
    public double[] reelStopTargetOffset = {0.0, 4.0, 2.0};
    public int[] reelStopElapsed = {0, 0, 0};
    public int[] reelStopDuration = {10, 12, 10};

    // Active spin staging fields
    public @Nullable MiningPachinkoStaging.ReserveEntry activeReserve = null;
    public @Nullable MiningPachinkoStaging.ReserveColor digestingReserveColor = null;
    public MiningPachinkoSpec.PickaxeTier currentPickaxe = MiningPachinkoSpec.PickaxeTier.STONE;
    public MiningPachinkoSpec.StructureReach currentStructure = MiningPachinkoSpec.StructureReach.NONE;
    public MiningPachinkoSpec.OreResult currentOre = MiningPachinkoSpec.OreResult.STONE;
    public MiningPachinkoSpec.BonusType currentSpinBonus = MiningPachinkoSpec.BonusType.NONE;
    public boolean currentSpinJackpot = false;
    public boolean currentSpinReach = false;
    public boolean currentSpinSakibare = false;
    public boolean currentSpinTntRevival = false;
    public boolean currentSpinHasPush = false;
    public MiningPachinkoSpec.SuddenEvent currentSuddenEvent = MiningPachinkoSpec.SuddenEvent.NONE;
    public boolean suddenEventTriggered = false;
    public int currentReachDigit = 7;
    public int revealDigit = 7;
    public boolean revealWin = false;

    // Pseudo-continuous (疑似連)
    public int pseudoStep = 0;
    public int pseudoTarget = 0;

    // Visual feedback & camera timers
    public int sakibareFlashTicks = 0;
    public int pickaxeDropTicks = 0;
    public int tntExplosionFlashTicks = 0;
    public int pushFlashTicks = 0;
    public int leftShootWarningTicks = 0;
    public int rightShootGuideTicks = 0;
    public boolean pushMissDwell = false;
    public int tunnelAdvanceTicks = 0;
    public int tunnelAdvanceDuration = 10;
    public int sceneRevealTicks = 0;
    public int sceneRevealDuration = 14;
    public boolean doubleReach = false;

    // Excitement features (Countdown, In-Spin Reserve Strike, 7-Rewrite/Multi-Line, PUSH Mash Aura, P-Flash)
    public boolean countdownActive = false;
    public int countdownValue = 0;
    public boolean countdownReachesZero = false;
    public int countdownStepTicks = 0;
    public boolean reserveStrikePending = false;
    public int reserveStrikeTicks = 0;
    public @Nullable MiningPachinkoStaging.ReserveColor reserveStrikeTargetColor = null;
    public boolean digitRewriteToSeven = false;
    public boolean digitRewriteTriggered = false;
    public int digitRewriteFlashTicks = 0;
    public boolean multiLineUpgrade = false;
    public boolean multiLineUpgradeTriggered = false;
    public boolean pFlashPending = false;
    public int pFlashTicks = 0;
    public boolean pushMashMode = false;
    public int pushCharge = 0;
    public int pushAuraTier = 0;
    public int pushMaxAuraTier = 2;

    // Jackpot round tracking
    public MiningPachinkoSpec.BonusType jackpotBonusType = MiningPachinkoSpec.BonusType.NONE;
    public int jackpotTotalRounds = 0;
    public int jackpotCurrentRound = 0;
    public int jackpotRoundBalls = 0;
    public int jackpotTotalPayout = 0;

    public MiningPachinkoState copy() {
        MiningPachinkoState c = new MiningPachinkoState();
        c.coin = coin;
        c.tray = tray;
        c.payOut = payOut;
        c.gameCount = gameCount;
        c.gamesSinceLastBonus = gamesSinceLastBonus;
        c.yutimeNormalSpins = yutimeNormalSpins;
        c.yutimeActive = yutimeActive;
        c.shooting = shooting;
        c.seated = seated;
        c.shootLane = shootLane;
        c.mode = mode;
        c.stRemaining = stRemaining;
        c.rushStreak = rushStreak;
        c.rushTotalPayout = rushTotalPayout;
        c.resultTntRevival = resultTntRevival;
        c.lockedBallsPerMedal = lockedBallsPerMedal;
        c.currentSpinConsumesSt = currentSpinConsumesSt;
        c.pausedByCancel = pausedByCancel;
        c.depthY = depthY;
        c.activeBiome = activeBiome;
        c.biomeRemainingSpins = biomeRemainingSpins;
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
        c.currentPickaxe = currentPickaxe;
        c.currentStructure = currentStructure;
        c.currentOre = currentOre;
        c.currentSpinBonus = currentSpinBonus;
        c.currentSpinJackpot = currentSpinJackpot;
        c.currentSpinReach = currentSpinReach;
        c.currentSpinSakibare = currentSpinSakibare;
        c.currentSpinTntRevival = currentSpinTntRevival;
        c.currentSpinHasPush = currentSpinHasPush;
        c.currentSuddenEvent = currentSuddenEvent;
        c.suddenEventTriggered = suddenEventTriggered;
        c.currentReachDigit = currentReachDigit;
        c.revealDigit = revealDigit;
        c.revealWin = revealWin;
        c.pseudoStep = pseudoStep;
        c.pseudoTarget = pseudoTarget;
        c.sakibareFlashTicks = sakibareFlashTicks;
        c.pickaxeDropTicks = pickaxeDropTicks;
        c.tntExplosionFlashTicks = tntExplosionFlashTicks;
        c.pushFlashTicks = pushFlashTicks;
        c.leftShootWarningTicks = leftShootWarningTicks;
        c.rightShootGuideTicks = rightShootGuideTicks;
        c.pushMissDwell = pushMissDwell;
        c.tunnelAdvanceTicks = tunnelAdvanceTicks;
        c.tunnelAdvanceDuration = tunnelAdvanceDuration;
        c.sceneRevealTicks = sceneRevealTicks;
        c.sceneRevealDuration = sceneRevealDuration;
        c.doubleReach = doubleReach;
        c.countdownActive = countdownActive;
        c.countdownValue = countdownValue;
        c.countdownReachesZero = countdownReachesZero;
        c.countdownStepTicks = countdownStepTicks;
        c.reserveStrikePending = reserveStrikePending;
        c.reserveStrikeTicks = reserveStrikeTicks;
        c.reserveStrikeTargetColor = reserveStrikeTargetColor;
        c.digitRewriteToSeven = digitRewriteToSeven;
        c.digitRewriteTriggered = digitRewriteTriggered;
        c.digitRewriteFlashTicks = digitRewriteFlashTicks;
        c.multiLineUpgrade = multiLineUpgrade;
        c.multiLineUpgradeTriggered = multiLineUpgradeTriggered;
        c.pFlashPending = pFlashPending;
        c.pFlashTicks = pFlashTicks;
        c.pushMashMode = pushMashMode;
        c.pushCharge = pushCharge;
        c.pushAuraTier = pushAuraTier;
        c.pushMaxAuraTier = pushMaxAuraTier;
        c.jackpotBonusType = jackpotBonusType;
        c.jackpotTotalRounds = jackpotTotalRounds;
        c.jackpotCurrentRound = jackpotCurrentRound;
        c.jackpotRoundBalls = jackpotRoundBalls;
        c.jackpotTotalPayout = jackpotTotalPayout;
        return c;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static MiningPachinkoState fromState(
            long coin,
            long tray,
            long payOut,
            long gameCount,
            @Nullable String stateJson
    ) {
        MiningPachinkoState parsed = fromJson(stateJson);
        parsed.coin = Math.max(0L, coin);
        parsed.tray = Math.max(0L, tray);
        parsed.payOut = Math.max(0L, payOut);
        parsed.gameCount = Math.max(0L, gameCount);
        parsed.sanitize();
        return parsed;
    }

    public void randomizeInitialReels(RandomGenerator rng) {
        applyStoppedReelIndices(MiningPachinkoStaging.pickRandomNonWinIndices(rng));
    }

    public void applyStoppedReelIndices(int[] indices) {
        int c0 = MiningPachinkoStaging.wrapIndex(indices[0]);
        int c1 = MiningPachinkoStaging.wrapIndex(indices[1]);
        int c2 = MiningPachinkoStaging.wrapIndex(indices[2]);
        this.targetIndices = new int[]{c0, c1, c2};
        this.reelOffset = new double[]{c0, c1, c2};
        this.reelStopStartOffset = new double[]{c0, c1, c2};
        this.reelStopTargetOffset = new double[]{c0, c1, c2};
        this.displayDigits = new int[]{
                MiningPachinkoStaging.digitAt(0, c0),
                MiningPachinkoStaging.digitAt(1, c1),
                MiningPachinkoStaging.digitAt(2, c2)
        };
        this.reelStopped = new boolean[]{true, true, true};
        this.reelStopping = new boolean[]{false, false, false};
    }

    private static MiningPachinkoState createRandomizedDefault() {
        MiningPachinkoState state = new MiningPachinkoState();
        state.randomizeInitialReels(ThreadLocalRandom.current());
        return state;
    }

    public static MiningPachinkoState fromJson(@Nullable String json) {
        if (json == null || json.isBlank()) {
            return createRandomizedDefault();
        }
        try {
            MiningPachinkoState parsed = GSON.fromJson(json, MiningPachinkoState.class);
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
        if (mode == null) mode = MiningPachinkoSpec.Mode.OVERWORLD_NORMAL;
        if (phase == null) phase = Phase.IDLE;
        if (activeBiome == null) activeBiome = MiningPachinkoSpec.CaveBiome.NONE;
        if (currentPickaxe == null) currentPickaxe = MiningPachinkoSpec.PickaxeTier.STONE;
        if (currentStructure == null) currentStructure = MiningPachinkoSpec.StructureReach.NONE;
        if (currentOre == null) currentOre = MiningPachinkoSpec.OreResult.STONE;
        if (currentSpinBonus == null) currentSpinBonus = MiningPachinkoSpec.BonusType.NONE;
        if (currentSuddenEvent == null) currentSuddenEvent = MiningPachinkoSpec.SuddenEvent.NONE;
        if (phase == Phase.SUDDEN_EVENT && currentSuddenEvent == MiningPachinkoSpec.SuddenEvent.NONE) {
            phase = Phase.IDLE;
        }
        if (jackpotBonusType == null) jackpotBonusType = MiningPachinkoSpec.BonusType.NONE;
        if (hesoReserves == null) hesoReserves = new ArrayList<>();
        if (denchuReserves == null) denchuReserves = new ArrayList<>();
        hesoReserves = sanitizeReserveList(hesoReserves);
        denchuReserves = sanitizeReserveList(denchuReserves);
        if (displayDigits == null || displayDigits.length != 3) displayDigits = new int[]{1, 5, 3};
        if (targetIndices == null || targetIndices.length != 3) targetIndices = new int[]{0, 4, 2};
        if (reelOffset == null || reelOffset.length != 3) reelOffset = new double[]{0.0, 4.0, 2.0};
        if (reelStopped == null || reelStopped.length != 3) reelStopped = new boolean[]{true, true, true};
        if (reelStopping == null || reelStopping.length != 3) reelStopping = new boolean[]{false, false, false};
        if (reelStopStartOffset == null || reelStopStartOffset.length != 3) reelStopStartOffset = new double[]{0.0, 4.0, 2.0};
        if (reelStopTargetOffset == null || reelStopTargetOffset.length != 3) reelStopTargetOffset = new double[]{0.0, 4.0, 2.0};
        if (reelStopElapsed == null || reelStopElapsed.length != 3) reelStopElapsed = new int[]{0, 0, 0};
        if (reelStopDuration == null || reelStopDuration.length != 3) reelStopDuration = new int[]{10, 12, 10};
        if (currentReachDigit < 1 || currentReachDigit > 9) currentReachDigit = 7;
        if (revealDigit < 1 || revealDigit > 9) revealDigit = 7;
        if (pseudoStep < 0) pseudoStep = 0;
        if (pseudoTarget < 0 || pseudoTarget > 3) pseudoTarget = 0;
        if (biomeRemainingSpins < 0) biomeRemainingSpins = 0;
        if (biomeRemainingSpins == 0) activeBiome = MiningPachinkoSpec.CaveBiome.NONE;
        if (sakibareFlashTicks < 0) sakibareFlashTicks = 0;
        if (pickaxeDropTicks < 0) pickaxeDropTicks = 0;
        if (tntExplosionFlashTicks < 0) tntExplosionFlashTicks = 0;
        if (pushFlashTicks < 0) pushFlashTicks = 0;
        if (leftShootWarningTicks < 0) leftShootWarningTicks = 0;
        if (rightShootGuideTicks < 0) rightShootGuideTicks = 0;
        if (tunnelAdvanceTicks < 0) tunnelAdvanceTicks = 0;
        if (tunnelAdvanceDuration <= 0) tunnelAdvanceDuration = 10;
        if (sceneRevealTicks < 0) sceneRevealTicks = 0;
        if (sceneRevealDuration <= 0) sceneRevealDuration = 14;
        if (countdownValue < 0 || countdownValue > 3) countdownValue = 0;
        if (countdownStepTicks < 0) countdownStepTicks = 0;
        if (reserveStrikeTicks < 0) reserveStrikeTicks = 0;
        if (digitRewriteFlashTicks < 0) digitRewriteFlashTicks = 0;
        if (pFlashTicks < 0) pFlashTicks = 0;
        if (pushCharge < 0) pushCharge = 0;
        if (pushAuraTier < 0 || pushAuraTier > 4) pushAuraTier = 0;
        if (pushMaxAuraTier < 0 || pushMaxAuraTier > 4) pushMaxAuraTier = 2;
        if (rushStreak < 0) rushStreak = 0;
        if (rushTotalPayout < 0) rushTotalPayout = 0;
        if (stRemaining < 0) stRemaining = 0;
        if (lockedBallsPerMedal < 0) lockedBallsPerMedal = 0;
        if (coin < 0) coin = 0;
        if (tray < 0) tray = 0;
        if (payOut < 0) payOut = 0;
        if (gameCount < 0) gameCount = 0;
        if (gamesSinceLastBonus < 0) gamesSinceLastBonus = 0;
        if (yutimeNormalSpins < 0) yutimeNormalSpins = 0;
        if (!mode.isRush()) yutimeActive = false;
        if (depthY < -64 || depthY > 128) depthY = defaultDepthForMode(mode);
        if (activeReserve != null) {
            activeReserve = sanitizeReserve(activeReserve);
        }
    }

    public static int defaultDepthForMode(MiningPachinkoSpec.Mode mode) {
        return switch (mode) {
            case OVERWORLD_NORMAL -> 40;
            case DEEPSLATE_RUSH -> -42;
            case NETHER_LT -> 15;
        };
    }

    private static List<MiningPachinkoStaging.ReserveEntry> sanitizeReserveList(List<MiningPachinkoStaging.ReserveEntry> list) {
        List<MiningPachinkoStaging.ReserveEntry> cleaned = new ArrayList<>(Math.min(list.size(), MiningPachinkoSpec.MAX_RESERVES));
        for (MiningPachinkoStaging.ReserveEntry entry : list) {
            if (entry != null && cleaned.size() < MiningPachinkoSpec.MAX_RESERVES) {
                cleaned.add(sanitizeReserve(entry));
            }
        }
        return cleaned;
    }

    private static MiningPachinkoStaging.ReserveEntry sanitizeReserve(MiningPachinkoStaging.ReserveEntry e) {
        MiningPachinkoSpec.BonusType bonus = e.bonusType() != null ? e.bonusType() : MiningPachinkoSpec.BonusType.NONE;
        MiningPachinkoStaging.ReserveColor col = e.color() != null ? e.color() : MiningPachinkoStaging.ReserveColor.WHITE;
        MiningPachinkoSpec.PickaxeTier pickaxe = e.pickaxe() != null ? e.pickaxe() : MiningPachinkoSpec.PickaxeTier.STONE;
        MiningPachinkoSpec.CaveBiome biome = e.triggerBiome() != null ? e.triggerBiome() : MiningPachinkoSpec.CaveBiome.NONE;
        MiningPachinkoSpec.StructureReach structure = e.structure() != null ? e.structure() : MiningPachinkoSpec.StructureReach.NONE;
        MiningPachinkoSpec.OreResult ore = e.ore() != null ? e.ore() : MiningPachinkoSpec.OreResult.STONE;
        int digit = (e.reachDigit() >= 1 && e.reachDigit() <= 9) ? e.reachDigit() : 7;
        int pseudo = Math.max(0, Math.min(3, e.pseudoCount()));
        return new MiningPachinkoStaging.ReserveEntry(
                e.jackpot(),
                e.reach(),
                bonus,
                col,
                e.sakibare(),
                pseudo,
                pickaxe,
                biome,
                structure,
                ore,
                e.hasPushChance(),
                e.tntRevival(),
                digit,
                e.drawnMode() != null ? e.drawnMode() : MiningPachinkoSpec.Mode.OVERWORLD_NORMAL,
                e.countedForRate(),
                e.suddenEvent() != null ? e.suddenEvent() : MiningPachinkoSpec.SuddenEvent.NONE,
                e.countdown(),
                e.countdownZero(),
                e.inSpinPromoteTo(),
                e.digitRewriteToSeven(),
                e.multiLineUpgrade(),
                e.pushMashMode(),
                e.pFlash()
        );
    }
}
