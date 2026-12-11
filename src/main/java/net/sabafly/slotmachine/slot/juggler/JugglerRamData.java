package net.sabafly.slotmachine.slot.juggler;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import org.jetbrains.annotations.Nullable;

public class JugglerRamData {
    private static final Gson GSON = new Gson();

    public long coin;
    public long tray;
    public long payOut;
    public @Nullable SpinOutcome estOutcome;
    public long gameCount;
    public int bonusCoinCount;
    public @Nullable Flag bonusFlag;
    public boolean bonusAnnounced;
    public boolean replay;

    public JugglerRamData() {
    }

    public JugglerRamData(
            long coin,
            long tray,
            long payOut,
            @Nullable SpinOutcome estOutcome,
            long gameCount,
            int bonusCoinCount,
            @Nullable Flag bonusFlag,
            boolean bonusAnnounced,
            boolean replay
    ) {
        this.coin = coin;
        this.tray = tray;
        this.payOut = payOut;
        this.estOutcome = estOutcome;
        this.gameCount = gameCount;
        this.bonusCoinCount = bonusCoinCount;
        this.bonusFlag = bonusFlag;
        this.bonusAnnounced = bonusAnnounced;
        this.replay = replay;
    }

    public JugglerRamData copy() {
        return new JugglerRamData(
                coin,
                tray,
                payOut,
                estOutcome,
                gameCount,
                bonusCoinCount,
                bonusFlag,
                bonusAnnounced,
                replay
        );
    }

    public String toStateJson() {
        SerializedState state = new SerializedState(
                estOutcome != null ? estOutcome.flag().name() : null,
                estOutcome != null && estOutcome.withCherry(),
                estOutcome != null && estOutcome.earlyAnnounce(),
                bonusCoinCount,
                bonusFlag != null ? bonusFlag.name() : null,
                bonusAnnounced,
                replay
        );
        return GSON.toJson(state);
    }

    public static JugglerRamData fromState(
            long coin,
            long tray,
            long payOut,
            long gameCount,
            @Nullable String stateJson
    ) {
        JugglerRamData ram = new JugglerRamData();
        ram.coin = coin;
        ram.tray = tray;
        ram.payOut = payOut;
        ram.gameCount = gameCount;
        if (stateJson == null || stateJson.isBlank()) {
            return ram;
        }
        try {
            SerializedState state = GSON.fromJson(stateJson, SerializedState.class);
            if (state == null) {
                return ram;
            }
            if (state.estFlag != null) {
                Flag parsedEst = parseFlag(state.estFlag);
                if (parsedEst != null) {
                    ram.estOutcome = new SpinOutcome(parsedEst, state.estCherry, state.estEarly);
                }
            }
            ram.bonusCoinCount = Math.max(0, state.bonusCoinCount);
            ram.bonusFlag = parseFlag(state.bonusFlag);
            ram.bonusAnnounced = state.bonusAnnounced;
            ram.replay = state.replay;
        } catch (JsonSyntaxException ignored) {
            // Fall back to clean Juggler-specific state if JSON is malformed
        }
        return ram;
    }

    private static @Nullable Flag parseFlag(@Nullable String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Flag.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private record SerializedState(
            @Nullable String estFlag,
            boolean estCherry,
            boolean estEarly,
            int bonusCoinCount,
            @Nullable String bonusFlag,
            boolean bonusAnnounced,
            boolean replay
    ) {
    }
}
