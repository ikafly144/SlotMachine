package net.sabafly.slotmachine.slot.god;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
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
                savedReelIndices != null ? Arrays.copyOf(savedReelIndices, savedReelIndices.length) : null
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
            @Nullable int[] reelIndices
    ) {
    }
}
