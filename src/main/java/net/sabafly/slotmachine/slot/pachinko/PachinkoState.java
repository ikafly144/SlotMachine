package net.sabafly.slotmachine.slot.pachinko;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import org.jetbrains.annotations.Nullable;

public class PachinkoState {
    private static final Gson GSON = new Gson();

    public enum Mode {
        NORMAL,
        ST
    }

    public enum Phase {
        IDLE,
        SPINNING,
        REACH,
        JACKPOT_INTRO,
        JACKPOT_ROUND,
        JACKPOT_END
    }

    public long coin;
    public long tray;
    public long payOut;
    public long gameCount;

    public boolean shooting = false;
    public int handlePower = 2; // 1-2: left, 3: center, 4-5: right
    public Mode mode = Mode.NORMAL;
    public int stRemaining = 0;
    public int hesoReserves = 0;
    public int denchuReserves = 0;

    public Phase phase = Phase.IDLE;
    public int phaseTicks = 0;
    public int[] displayDigits = {7, 7, 7};
    public int[] targetDigits = {7, 7, 7};
    public boolean currentSpinJackpot = false;
    public boolean currentSpinReach = false;
    public int currentSpinRounds = 0;
    public boolean currentSpinEnterSt = false;

    public int jackpotTotalRounds = 0;
    public int jackpotCurrentRound = 0;
    public int jackpotRoundBalls = 0;
    public int jackpotTotalPayout = 0;
    public boolean jackpotEnterSt = false;

    public PachinkoState copy() {
        PachinkoState c = new PachinkoState();
        c.coin = coin;
        c.tray = tray;
        c.payOut = payOut;
        c.gameCount = gameCount;
        c.shooting = shooting;
        c.handlePower = handlePower;
        c.mode = mode;
        c.stRemaining = stRemaining;
        c.hesoReserves = hesoReserves;
        c.denchuReserves = denchuReserves;
        c.phase = phase;
        c.phaseTicks = phaseTicks;
        c.displayDigits = displayDigits.clone();
        c.targetDigits = targetDigits.clone();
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

    public String toStateJson() {
        SerializedState s = new SerializedState(
                shooting,
                handlePower,
                mode.name(),
                stRemaining,
                hesoReserves,
                denchuReserves,
                jackpotTotalRounds,
                jackpotCurrentRound,
                jackpotRoundBalls,
                jackpotTotalPayout,
                jackpotEnterSt,
                phase == Phase.JACKPOT_INTRO || phase == Phase.JACKPOT_ROUND || phase == Phase.JACKPOT_END
        );
        return GSON.toJson(s);
    }

    public static PachinkoState fromState(
            long coin,
            long tray,
            long payOut,
            long gameCount,
            @Nullable String stateJson
    ) {
        PachinkoState st = new PachinkoState();
        st.coin = Math.max(0L, coin);
        st.tray = Math.max(0L, tray);
        st.payOut = Math.max(0L, payOut);
        st.gameCount = Math.max(0L, gameCount);
        if (stateJson == null || stateJson.isBlank()) {
            return st;
        }
        try {
            SerializedState s = GSON.fromJson(stateJson, SerializedState.class);
            if (s == null) {
                return st;
            }
            st.shooting = s.shooting;
            st.handlePower = Math.max(1, Math.min(5, s.handlePower == 0 ? 2 : s.handlePower));
            st.mode = parseMode(s.mode);
            st.stRemaining = Math.max(0, s.stRemaining);
            if (st.mode == Mode.ST && st.stRemaining == 0) {
                st.mode = Mode.NORMAL;
            }
            st.hesoReserves = Math.max(0, Math.min(PachinkoSpec.MAX_RESERVES, s.hesoReserves));
            st.denchuReserves = Math.max(0, Math.min(PachinkoSpec.MAX_RESERVES, s.denchuReserves));
            if (s.inJackpot && s.jackpotTotalRounds > 0) {
                st.phase = Phase.JACKPOT_ROUND;
                st.jackpotTotalRounds = s.jackpotTotalRounds;
                st.jackpotCurrentRound = Math.max(1, Math.min(s.jackpotTotalRounds, s.jackpotCurrentRound));
                st.jackpotRoundBalls = Math.max(0, s.jackpotRoundBalls);
                st.jackpotTotalPayout = Math.max(0, s.jackpotTotalPayout);
                st.jackpotEnterSt = s.jackpotEnterSt;
            }
        } catch (JsonSyntaxException ignored) {
            // Fall back to clean defaults
        }
        return st;
    }

    private static Mode parseMode(@Nullable String raw) {
        if (raw == null) return Mode.NORMAL;
        try {
            return Mode.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
            return Mode.NORMAL;
        }
    }

    private record SerializedState(
            boolean shooting,
            int handlePower,
            String mode,
            int stRemaining,
            int hesoReserves,
            int denchuReserves,
            int jackpotTotalRounds,
            int jackpotCurrentRound,
            int jackpotRoundBalls,
            int jackpotTotalPayout,
            boolean jackpotEnterSt,
            boolean inJackpot
    ) {
    }
}
