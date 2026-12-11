package net.sabafly.slotmachine.slot.pachinko;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class PachinkoState {
    private static final Gson GSON = new Gson();

    public enum Mode {
        NORMAL,
        ST
    }

    public enum ShootLane {
        LEFT,
        CENTER,
        RIGHT;

        public ShootLane stepLeft() {
            return switch (this) {
                case RIGHT -> CENTER;
                case CENTER, LEFT -> LEFT;
            };
        }

        public ShootLane stepRight() {
            return switch (this) {
                case LEFT -> CENTER;
                case CENTER, RIGHT -> RIGHT;
            };
        }
    }

    public enum Phase {
        IDLE,
        SPINNING,
        SKULL_COLLECT,
        WITHER_SUMMON,
        BATTLE_EQUIP,
        BATTLE_CLASH,
        PUSH_CHANCE,
        BATTLE_DEFEAT,
        REVIVAL,
        JACKPOT_INTRO,
        JACKPOT_ROUND,
        JACKPOT_END
    }

    public long coin;
    public long tray;
    public long payOut;
    public long gameCount;

    public boolean shooting = false;
    public boolean seated = false;
    public ShootLane shootLane = ShootLane.LEFT;
    public Mode mode = Mode.NORMAL;
    public int stRemaining = 0;
    public int rushStreak = 0;

    public List<PachinkoStaging.ReserveEntry> hesoReserves = new ArrayList<>();
    public List<PachinkoStaging.ReserveEntry> denchuReserves = new ArrayList<>();

    public Phase phase = Phase.IDLE;
    public int phaseTicks = 0;
    public int[] displayDigits = {7, 7, 7};
    public int[] targetDigits = {7, 7, 7};
    public double[] reelOffset = {6.0, 6.0, 6.0};
    public boolean[] reelStopped = {true, true, true};

    public @Nullable PachinkoStaging.ReserveEntry activeReserve = null;
    public int skullStep = 1;
    public int skullTarget = 1;
    public PachinkoStaging.WeaponTier currentWeapon = PachinkoStaging.WeaponTier.IRON_SWORD;
    public PachinkoStaging.WitherAttack currentWitherAttack = PachinkoStaging.WitherAttack.BLACK_SKULL;
    public PachinkoStaging.AllyType currentAlly = PachinkoStaging.AllyType.NONE;
    public boolean allyJoined = false;
    public boolean hasPushChance = false;
    public boolean currentSpinRevival = false;
    public boolean currentSpinRuleBreak = false;
    public int pushFlashTicks = 0;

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
        c.seated = seated;
        c.shootLane = shootLane;
        c.mode = mode;
        c.stRemaining = stRemaining;
        c.rushStreak = rushStreak;
        c.hesoReserves = new ArrayList<>(hesoReserves);
        c.denchuReserves = new ArrayList<>(denchuReserves);
        c.phase = phase;
        c.phaseTicks = phaseTicks;
        c.displayDigits = displayDigits.clone();
        c.targetDigits = targetDigits.clone();
        c.reelOffset = reelOffset.clone();
        c.reelStopped = reelStopped.clone();
        c.activeReserve = activeReserve;
        c.skullStep = skullStep;
        c.skullTarget = skullTarget;
        c.currentWeapon = currentWeapon;
        c.currentWitherAttack = currentWitherAttack;
        c.currentAlly = currentAlly;
        c.allyJoined = allyJoined;
        c.hasPushChance = hasPushChance;
        c.currentSpinRevival = currentSpinRevival;
        c.currentSpinRuleBreak = currentSpinRuleBreak;
        c.pushFlashTicks = pushFlashTicks;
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
                shootLane.name(),
                mode.name(),
                stRemaining,
                rushStreak,
                new ArrayList<>(hesoReserves),
                new ArrayList<>(denchuReserves),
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
            st.shootLane = parseShootLane(s.shootLane);
            st.mode = parseMode(s.mode);
            st.stRemaining = Math.max(0, s.stRemaining);
            st.rushStreak = Math.max(0, s.rushStreak);
            if (st.mode == Mode.ST && st.stRemaining == 0) {
                st.mode = Mode.NORMAL;
                st.rushStreak = 0;
            }
            st.hesoReserves = sanitizeReserves(s.hesoReserves);
            st.denchuReserves = sanitizeReserves(s.denchuReserves);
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

    private static List<PachinkoStaging.ReserveEntry> sanitizeReserves(
            @Nullable List<PachinkoStaging.ReserveEntry> raw
    ) {
        List<PachinkoStaging.ReserveEntry> clean = new ArrayList<>();
        if (raw == null) {
            return clean;
        }
        for (PachinkoStaging.ReserveEntry e : raw) {
            if (e == null) continue;
            PachinkoStaging.ReserveColor color = e.color() != null ? e.color() : PachinkoStaging.ReserveColor.WHITE;
            int skulls = Math.max(1, Math.min(3, e.skullCount()));
            PachinkoStaging.WeaponTier weapon = e.weapon() != null ? e.weapon() : PachinkoStaging.WeaponTier.IRON_SWORD;
            PachinkoStaging.WitherAttack attack = e.witherAttack() != null ? e.witherAttack() : PachinkoStaging.WitherAttack.BLACK_SKULL;
            PachinkoStaging.AllyType ally = e.ally() != null ? e.ally() : PachinkoStaging.AllyType.NONE;
            clean.add(new PachinkoStaging.ReserveEntry(
                    e.jackpot(),
                    e.reach(),
                    Math.max(0, e.rounds()),
                    e.enterSt(),
                    color,
                    skulls,
                    weapon,
                    attack,
                    ally,
                    e.hasPushChance(),
                    e.revival(),
                    e.ruleBreak()
            ));
            if (clean.size() >= PachinkoSpec.MAX_RESERVES) {
                break;
            }
        }
        return clean;
    }

    private static Mode parseMode(@Nullable String raw) {
        if (raw == null) return Mode.NORMAL;
        try {
            return Mode.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
            return Mode.NORMAL;
        }
    }

    private static ShootLane parseShootLane(@Nullable String raw) {
        if (raw == null) return ShootLane.LEFT;
        try {
            return ShootLane.valueOf(raw);
        } catch (IllegalArgumentException ignored) {
            return ShootLane.LEFT;
        }
    }

    private record SerializedState(
            String shootLane,
            String mode,
            int stRemaining,
            int rushStreak,
            List<PachinkoStaging.ReserveEntry> hesoReserves,
            List<PachinkoStaging.ReserveEntry> denchuReserves,
            int jackpotTotalRounds,
            int jackpotCurrentRound,
            int jackpotRoundBalls,
            int jackpotTotalPayout,
            boolean jackpotEnterSt,
            boolean inJackpot
    ) {
    }
}
