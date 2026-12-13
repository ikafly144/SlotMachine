package net.sabafly.slotmachine.slot.god;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import net.sabafly.slotmachine.slot.SlotStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

public class GodState {
    private static final Gson GSON = new Gson();

    public enum Phase {
        NORMAL,
        GG,
        G_ZONE,
        SGG,
        G_STOP
    }

    public long coin;
    public long tray;
    public long payOut;
    public long gameCount;

    public int gamesSinceLastGg;
    public Phase phase = Phase.NORMAL;
    public GodMode mode = GodMode.LOW;
    public GodStage stage = GodStage.ARGOS;

    public int ggRemainingGames;
    public int ggStockCount;
    public int ggLoopRate;
    public int ggSetCount;
    public long ggTotalCoins;

    public int gZoneRemaining;
    public int sggRemaining;
    public boolean sggMedusa;

    public int gStopRemaining;
    public int gStopMirrors;
    public int[] gStopDigits = {1, 3, 5};

    public int penaltyRemaining;
    public boolean replay;
    public String history = ""; // up to 5 chars: Y, B, G, R, N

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

    public GodState() {
    }

    public void pushHistory(char code) {
        String updated = history + code;
        if (updated.length() > GodSpec.HISTORY_SIZE) {
            updated = updated.substring(updated.length() - GodSpec.HISTORY_SIZE);
        }
        history = updated;
    }

    public int countTrailingHistory(char code) {
        int count = 0;
        for (int i = history.length() - 1; i >= 0; i--) {
            if (history.charAt(i) == code) {
                count++;
            } else {
                break;
            }
        }
        return count;
    }

    public GodState copy() {
        GodState c = new GodState();
        c.coin = coin;
        c.tray = tray;
        c.payOut = payOut;
        c.gameCount = gameCount;
        c.gamesSinceLastGg = gamesSinceLastGg;
        c.phase = phase;
        c.mode = mode;
        c.stage = stage;
        c.ggRemainingGames = ggRemainingGames;
        c.ggStockCount = ggStockCount;
        c.ggLoopRate = ggLoopRate;
        c.ggSetCount = ggSetCount;
        c.ggTotalCoins = ggTotalCoins;
        c.gZoneRemaining = gZoneRemaining;
        c.sggRemaining = sggRemaining;
        c.sggMedusa = sggMedusa;
        c.gStopRemaining = gStopRemaining;
        c.gStopMirrors = gStopMirrors;
        c.gStopDigits = Arrays.copyOf(gStopDigits, gStopDigits.length);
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
        return c;
    }

    public String toStateJson() {
        SerializedState s = new SerializedState(
                gamesSinceLastGg,
                phase.name(),
                mode.name(),
                stage.name(),
                ggRemainingGames,
                ggStockCount,
                ggLoopRate,
                ggSetCount,
                ggTotalCoins,
                gZoneRemaining,
                sggRemaining,
                sggMedusa,
                gStopRemaining,
                gStopMirrors,
                Arrays.copyOf(gStopDigits, gStopDigits.length),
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
                savedPlannedWinDigit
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
            st.phase = parseEnum(Phase.class, s.phase, Phase.NORMAL);
            st.mode = parseEnum(GodMode.class, s.mode, GodMode.LOW);
            st.stage = parseEnum(GodStage.class, s.stage, GodStage.ARGOS);
            st.ggRemainingGames = Math.max(0, s.ggRemainingGames);
            st.ggStockCount = Math.max(0, s.ggStockCount);
            st.ggLoopRate = Math.max(0, Math.min(100, s.ggLoopRate));
            st.ggSetCount = Math.max(0, s.ggSetCount);
            st.ggTotalCoins = Math.max(0L, s.ggTotalCoins);
            st.gZoneRemaining = Math.max(0, s.gZoneRemaining);
            st.sggRemaining = Math.max(0, s.sggRemaining);
            st.sggMedusa = s.sggMedusa;
            st.gStopRemaining = Math.max(0, s.gStopRemaining);
            st.gStopMirrors = Math.max(0, Math.min(3, s.gStopMirrors));
            if (s.gStopDigits != null && s.gStopDigits.length == 3) {
                st.gStopDigits = Arrays.copyOf(s.gStopDigits, 3);
            }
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
            @Nullable String phase,
            @Nullable String mode,
            @Nullable String stage,
            int ggRemainingGames,
            int ggStockCount,
            int ggLoopRate,
            int ggSetCount,
            long ggTotalCoins,
            int gZoneRemaining,
            int sggRemaining,
            boolean sggMedusa,
            int gStopRemaining,
            int gStopMirrors,
            @Nullable int[] gStopDigits,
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
            int plannedWinDigit
    ) {
    }
}
