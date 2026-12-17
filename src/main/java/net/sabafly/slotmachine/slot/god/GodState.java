// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import net.sabafly.slotmachine.slot.SlotStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * Persistent state for Smaslot Million God - Kamigami no Kiseki (スマスロ ミリオンゴッド-神々の軌跡-).
 */
public class GodState {
    private static final Gson GSON = new Gson();

    public enum Phase {
        NORMAL,
        GAIA,
        Z_ZONE,
        Z_GAME,
        GG,
        G_ZONE,
        SGG,
        SGG_RETRY;

        public static Phase parseCompat(@Nullable String name) {
            if (name == null || name.isBlank()) {
                return NORMAL;
            }
            if ("G_STOP".equals(name)) {
                return Z_ZONE;
            }
            try {
                return Phase.valueOf(name);
            } catch (IllegalArgumentException ignored) {
                return NORMAL;
            }
        }
    }

    public long coin;
    public long tray;
    public long payOut;
    public long gameCount;

    public int gamesSinceLastGg;
    public int ceilingTargetGames = GodSpec.CEILING_GAMES;
    public Phase phase = Phase.NORMAL;
    public GodMode mode = GodMode.LOW_A;
    public GodSpec.BackMode backMode = GodSpec.BackMode.BACK_NORMAL;
    public GodSpec.GaiaMode gaiaMode = GodSpec.GaiaMode.GAIA_LOW;
    public GodStage stage = GodStage.APOLLO;

    // Gaia Bell cycle & Gaia stage
    public int gaiaBellCount;
    public int gaiaBellQuota = 7;
    public int gaiaRemainingGames;

    // Pre-announcement (本前兆)
    public int prequelRemainingGames;
    public boolean prequelToZZone;
    public int prequelLoopRate;
    public int prequelStockBonus;

    // GG / G-ZONE / Zeus mode
    public int ggRemainingGames;
    public int ggStockCount;
    public int ggLoopRate;
    public int ggSetCount;
    public long ggTotalCoins;
    public boolean zeusMode;
    public boolean ggStockAddedThisSet;
    public int gZoneRemaining;

    // Z-ZONE & Z-GAME
    public int zZoneRemaining;
    public int zZoneYellowStreak;
    public boolean zZoneAnyYellow;
    public int zGameStockEarned;

    // Planetary SGG & 3G retry
    public int sggRemaining;
    public int sggSetCount;
    public int sggContinueStocks;
    public int sggRetryRemaining;
    public int sggTargetGames;

    public int penaltyRemaining;
    public boolean replay;
    public String history = ""; // up to 5 chars: Y, B, W (white7 Gaia bell), G, R, N

    public int[] lcdDigits = {1, 2, 3};
    public @Nullable int[] savedReelIndices;

    // In-flight spin state for chunk unload/reload persistence
    public SlotStatus savedStatus = SlotStatus.IDLE;
    public GodFlag savedCurrentFlag = GodFlag.MISS;
    public @Nullable int[] savedNaviOrder;
    public boolean savedShowNavi;
    public int[] savedStopSequence = {-1, -1, -1};
    public int savedStopCount;
    public boolean savedSpinTriggeredPenalty;
    public boolean[] savedReelRunning = {false, false, false};
    public int savedFreezeTicks;
    public GodEngine.EffectType savedActiveEffect = GodEngine.EffectType.NONE;
    public boolean savedDoorOpen;
    public GodEngine.PlannedOutcome savedPlannedOutcome = GodEngine.PlannedOutcome.NONE;
    public int savedPlannedWinDigit;
    public int savedPlannedCeilingLoopRate;
    public boolean savedPlannedConsumeStock = true;
    public boolean savedPlannedGaiaWinNeedsNavi;
    public long savedWaitUntilMs;

    public GodState() {
    }

    public void pushHistory(char code) {
        String updated = history + code;
        if (updated.length() > GodSpec.HISTORY_SIZE) {
            updated = updated.substring(updated.length() - GodSpec.HISTORY_SIZE);
        }
        history = updated;
    }

    /**
     * Count trailing streak matching target ('Y' or 'B'), treating White 7 ('W') as a wildcard for both!
     */
    public int countTrailingHistory(char code) {
        int count = 0;
        for (int i = history.length() - 1; i >= 0; i--) {
            char c = history.charAt(i);
            if (c == code || ((code == 'Y' || code == 'B') && c == 'W')) {
                count++;
            } else {
                break;
            }
        }
        return count;
    }

    /**
     * Count White 7 ('W') icons inside the current uninterrupted streak of target ('Y' or 'B').
     */
    public int countTrailingWhiteInStreak(char code) {
        int whites = 0;
        for (int i = history.length() - 1; i >= 0; i--) {
            char c = history.charAt(i);
            if (c == 'W') {
                whites++;
            } else if (c != code) {
                break;
            }
        }
        return whites;
    }

    public GodState copy() {
        GodState c = new GodState();
        c.coin = coin;
        c.tray = tray;
        c.payOut = payOut;
        c.gameCount = gameCount;
        c.gamesSinceLastGg = gamesSinceLastGg;
        c.ceilingTargetGames = ceilingTargetGames;
        c.phase = phase;
        c.mode = mode;
        c.backMode = backMode;
        c.gaiaMode = gaiaMode;
        c.stage = stage;
        c.gaiaBellCount = gaiaBellCount;
        c.gaiaBellQuota = gaiaBellQuota;
        c.gaiaRemainingGames = gaiaRemainingGames;
        c.prequelRemainingGames = prequelRemainingGames;
        c.prequelToZZone = prequelToZZone;
        c.prequelLoopRate = prequelLoopRate;
        c.prequelStockBonus = prequelStockBonus;
        c.ggRemainingGames = ggRemainingGames;
        c.ggStockCount = ggStockCount;
        c.ggLoopRate = ggLoopRate;
        c.ggSetCount = ggSetCount;
        c.ggTotalCoins = ggTotalCoins;
        c.zeusMode = zeusMode;
        c.ggStockAddedThisSet = ggStockAddedThisSet;
        c.gZoneRemaining = gZoneRemaining;
        c.zZoneRemaining = zZoneRemaining;
        c.zZoneYellowStreak = zZoneYellowStreak;
        c.zZoneAnyYellow = zZoneAnyYellow;
        c.zGameStockEarned = zGameStockEarned;
        c.sggRemaining = sggRemaining;
        c.sggSetCount = sggSetCount;
        c.sggContinueStocks = sggContinueStocks;
        c.sggRetryRemaining = sggRetryRemaining;
        c.sggTargetGames = sggTargetGames;
        c.penaltyRemaining = penaltyRemaining;
        c.replay = replay;
        c.history = history;
        c.lcdDigits = Arrays.copyOf(lcdDigits, lcdDigits.length);
        c.savedReelIndices = savedReelIndices != null ? Arrays.copyOf(savedReelIndices, savedReelIndices.length) : null;
        c.savedStatus = savedStatus;
        c.savedCurrentFlag = savedCurrentFlag;
        c.savedNaviOrder = savedNaviOrder != null ? Arrays.copyOf(savedNaviOrder, savedNaviOrder.length) : null;
        c.savedShowNavi = savedShowNavi;
        c.savedStopSequence = Arrays.copyOf(savedStopSequence, savedStopSequence.length);
        c.savedStopCount = savedStopCount;
        c.savedSpinTriggeredPenalty = savedSpinTriggeredPenalty;
        c.savedReelRunning = Arrays.copyOf(savedReelRunning, savedReelRunning.length);
        c.savedFreezeTicks = savedFreezeTicks;
        c.savedActiveEffect = savedActiveEffect;
        c.savedDoorOpen = savedDoorOpen;
        c.savedPlannedOutcome = savedPlannedOutcome;
        c.savedPlannedWinDigit = savedPlannedWinDigit;
        c.savedPlannedCeilingLoopRate = savedPlannedCeilingLoopRate;
        c.savedPlannedConsumeStock = savedPlannedConsumeStock;
        c.savedPlannedGaiaWinNeedsNavi = savedPlannedGaiaWinNeedsNavi;
        c.savedWaitUntilMs = savedWaitUntilMs;
        return c;
    }

    public String toStateJson() {
        SerializedState s = new SerializedState(
                gamesSinceLastGg,
                ceilingTargetGames,
                phase.name(),
                mode.name(),
                backMode.name(),
                gaiaMode.name(),
                stage.name(),
                gaiaBellCount,
                gaiaBellQuota,
                gaiaRemainingGames,
                prequelRemainingGames,
                prequelToZZone,
                prequelLoopRate,
                prequelStockBonus,
                ggRemainingGames,
                ggStockCount,
                ggLoopRate,
                ggSetCount,
                ggTotalCoins,
                zeusMode,
                ggStockAddedThisSet,
                gZoneRemaining,
                zZoneRemaining,
                zZoneYellowStreak,
                zZoneAnyYellow,
                zGameStockEarned,
                sggRemaining,
                sggSetCount,
                sggContinueStocks,
                sggRetryRemaining,
                sggTargetGames,
                penaltyRemaining,
                replay,
                history,
                Arrays.copyOf(lcdDigits, lcdDigits.length),
                savedReelIndices != null ? Arrays.copyOf(savedReelIndices, savedReelIndices.length) : null,
                savedStatus.name(),
                savedCurrentFlag.name(),
                savedNaviOrder != null ? Arrays.copyOf(savedNaviOrder, savedNaviOrder.length) : null,
                savedShowNavi,
                Arrays.copyOf(savedStopSequence, savedStopSequence.length),
                savedStopCount,
                savedSpinTriggeredPenalty,
                Arrays.copyOf(savedReelRunning, savedReelRunning.length),
                savedFreezeTicks,
                savedActiveEffect.name(),
                savedDoorOpen,
                savedPlannedOutcome.name(),
                savedPlannedWinDigit,
                savedPlannedCeilingLoopRate,
                savedPlannedConsumeStock,
                savedPlannedGaiaWinNeedsNavi,
                savedWaitUntilMs,
                0
        );
        return GSON.toJson(s);
    }

    public static GodState fromState(long coin, long tray, long payOut, long gameCount, @Nullable String stateJson) {
        GodState st = new GodState();
        st.coin = coin;
        st.tray = tray;
        st.payOut = payOut;
        st.gameCount = gameCount;
        if (stateJson == null || stateJson.isBlank()) {
            return st;
        }
        try {
            SerializedState s = GSON.fromJson(stateJson, SerializedState.class);
            if (s == null) return st;
            st.gamesSinceLastGg = Math.max(0, s.gamesSinceLastGg);
            st.ceilingTargetGames = s.ceilingTargetGames > 0 ? s.ceilingTargetGames : GodSpec.CEILING_GAMES;
            st.phase = Phase.parseCompat(s.phase);
            st.mode = GodMode.parseCompat(s.mode);
            st.backMode = parseEnum(GodSpec.BackMode.class, s.backMode, GodSpec.BackMode.BACK_NORMAL);
            st.gaiaMode = parseEnum(GodSpec.GaiaMode.class, s.gaiaMode, GodSpec.GaiaMode.GAIA_LOW);
            st.stage = GodStage.parseCompat(s.stage);
            st.gaiaBellCount = Math.max(0, s.gaiaBellCount);
            st.gaiaBellQuota = s.gaiaBellQuota > 0 ? s.gaiaBellQuota : 7;
            st.gaiaRemainingGames = Math.max(0, s.gaiaRemainingGames);
            st.prequelRemainingGames = Math.max(0, s.prequelRemainingGames);
            st.prequelToZZone = s.prequelToZZone;
            st.prequelLoopRate = Math.max(0, Math.min(100, s.prequelLoopRate));
            st.prequelStockBonus = Math.max(0, s.prequelStockBonus);
            st.ggRemainingGames = Math.max(0, s.ggRemainingGames);
            st.ggStockCount = Math.max(0, s.ggStockCount);
            st.ggLoopRate = Math.max(0, Math.min(100, s.ggLoopRate));
            st.ggSetCount = Math.max(0, s.ggSetCount);
            st.ggTotalCoins = Math.max(0L, s.ggTotalCoins);
            st.zeusMode = s.zeusMode;
            st.ggStockAddedThisSet = s.ggStockAddedThisSet;
            st.gZoneRemaining = Math.max(0, s.gZoneRemaining);
            if ("G_STOP".equals(s.phase)) {
                st.zZoneRemaining = Math.max(0, s.gStopRemaining > 0 ? s.gStopRemaining : s.zZoneRemaining);
            } else {
                st.zZoneRemaining = Math.max(0, s.zZoneRemaining);
            }
            st.zZoneYellowStreak = Math.max(0, s.zZoneYellowStreak);
            st.zZoneAnyYellow = s.zZoneAnyYellow;
            st.zGameStockEarned = Math.max(0, s.zGameStockEarned);
            st.sggRemaining = Math.max(0, s.sggRemaining);
            st.sggSetCount = Math.max(0, s.sggSetCount);
            st.sggContinueStocks = Math.max(0, s.sggContinueStocks);
            st.sggRetryRemaining = Math.max(0, s.sggRetryRemaining);
            st.sggTargetGames = Math.max(0, s.sggTargetGames);
            st.penaltyRemaining = Math.max(0, s.penaltyRemaining);
            st.replay = s.replay;
            st.history = s.history != null ? s.history : "";
            if (s.lcdDigits != null && s.lcdDigits.length == 3) {
                st.lcdDigits = Arrays.copyOf(s.lcdDigits, 3);
            }
            if (s.reelIndices != null && s.reelIndices.length == 3) {
                st.savedReelIndices = Arrays.copyOf(s.reelIndices, 3);
            }
            st.savedStatus = parseEnum(SlotStatus.class, s.status, SlotStatus.IDLE);
            st.savedCurrentFlag = parseEnum(GodFlag.class, s.currentFlag, GodFlag.MISS);
            if (s.naviOrder != null && s.naviOrder.length == 3) {
                st.savedNaviOrder = Arrays.copyOf(s.naviOrder, 3);
            }
            st.savedShowNavi = s.showNavi;
            if (s.stopSequence != null && s.stopSequence.length == 3) {
                st.savedStopSequence = Arrays.copyOf(s.stopSequence, 3);
            }
            st.savedStopCount = Math.max(0, Math.min(3, s.stopCount));
            st.savedSpinTriggeredPenalty = s.spinTriggeredPenalty;
            if (s.reelRunning != null && s.reelRunning.length == 3) {
                st.savedReelRunning = Arrays.copyOf(s.reelRunning, 3);
            }
            st.savedFreezeTicks = Math.max(0, s.freezeTicks);
            st.savedActiveEffect = parseEnum(GodEngine.EffectType.class, s.activeEffect, GodEngine.EffectType.NONE);
            st.savedDoorOpen = s.doorOpen;
            st.savedPlannedOutcome = parseEnum(GodEngine.PlannedOutcome.class, s.plannedOutcome, GodEngine.PlannedOutcome.NONE);
            st.savedPlannedWinDigit = Math.max(0, Math.min(9, s.plannedWinDigit));
            st.savedPlannedCeilingLoopRate = Math.max(0, Math.min(100, s.plannedCeilingLoopRate));
            st.savedPlannedConsumeStock = s.plannedConsumeStock == null || s.plannedConsumeStock;
            st.savedPlannedGaiaWinNeedsNavi = s.plannedGaiaWinNeedsNavi;
            st.savedWaitUntilMs = Math.max(0L, s.waitUntilMs);
        } catch (JsonSyntaxException ignored) {
            // Fall back to clean GOD state if malformed
        }
        return st;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, @Nullable String name, E fallback) {
        if (name == null || name.isBlank()) return fallback;
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    private record SerializedState(
            int gamesSinceLastGg,
            int ceilingTargetGames,
            @Nullable String phase,
            @Nullable String mode,
            @Nullable String backMode,
            @Nullable String gaiaMode,
            @Nullable String stage,
            int gaiaBellCount,
            int gaiaBellQuota,
            int gaiaRemainingGames,
            int prequelRemainingGames,
            boolean prequelToZZone,
            int prequelLoopRate,
            int prequelStockBonus,
            int ggRemainingGames,
            int ggStockCount,
            int ggLoopRate,
            int ggSetCount,
            long ggTotalCoins,
            boolean zeusMode,
            boolean ggStockAddedThisSet,
            int gZoneRemaining,
            int zZoneRemaining,
            int zZoneYellowStreak,
            boolean zZoneAnyYellow,
            int zGameStockEarned,
            int sggRemaining,
            int sggSetCount,
            int sggContinueStocks,
            int sggRetryRemaining,
            int sggTargetGames,
            int penaltyRemaining,
            boolean replay,
            @Nullable String history,
            @Nullable int[] lcdDigits,
            @Nullable int[] reelIndices,
            @Nullable String status,
            @Nullable String currentFlag,
            @Nullable int[] naviOrder,
            boolean showNavi,
            @Nullable int[] stopSequence,
            int stopCount,
            boolean spinTriggeredPenalty,
            @Nullable boolean[] reelRunning,
            int freezeTicks,
            @Nullable String activeEffect,
            boolean doorOpen,
            @Nullable String plannedOutcome,
            int plannedWinDigit,
            int plannedCeilingLoopRate,
            @Nullable Boolean plannedConsumeStock,
            boolean plannedGaiaWinNeedsNavi,
            long waitUntilMs,
            int gStopRemaining
    ) {
    }
}
