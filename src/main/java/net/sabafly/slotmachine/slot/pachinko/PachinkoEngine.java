package net.sabafly.slotmachine.slot.pachinko;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.CashoutResult;
import net.sabafly.slotmachine.slot.MachineContext;
import net.sabafly.slotmachine.slot.MachineSnapshot;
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
    private static final int LAUNCH_INTERVAL_TICKS = 10; // ~120 balls/min at 20 TPS
    private static final int SPIN_TICKS = 22;
    private static final int PSEUDO_NEXT_TICKS = 16;
    private static final int REACH_PREVIEW_TICKS = 26;
    private static final int SP_REACH_TICKS = 28;
    private static final int PUSH_CHANCE_TICKS = 50;
    private static final int JACKPOT_INTRO_TICKS = 28;
    private static final int JACKPOT_ROUND_TIMEOUT_TICKS = 160;
    private static final int JACKPOT_END_TICKS = 22;

    private final Key typeId;
    private final IntSupplier ballsPerMedalSupplier;
    private final PachinkoBoard board = new PachinkoBoard();
    private final PachinkoState state;
    private final SlotStats stats;

    private int settingId;
    private boolean debug = false;
    private @Nullable DebugForce debugForce = null;
    private long lastLaunchTick = -LAUNCH_INTERVAL_TICKS;

    public enum DebugForce {
        JACKPOT_4R,
        JACKPOT_10R
    }

    public record RenderSnapshot(
            PachinkoState state,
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
        this.typeId = typeId;
        this.settingId = PachinkoSpec.clampSetting(settingId);
        this.state = state;
        this.stats = stats;
        this.ballsPerMedalSupplier = ballsPerMedalSupplier;
    }

    public int getBallsPerMedal() {
        return Math.max(1, ballsPerMedalSupplier.getAsInt());
    }

    @Override
    public Key typeId() {
        return typeId;
    }

    @Override
    public synchronized SlotStatus getStatus() {
        if (state.phase != PachinkoState.Phase.IDLE || state.shooting || board.activeBallCount() > 0) {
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
    public synchronized void addPayout(long amount) {
        if (amount > 0) {
            state.payOut += amount;
        }
    }

    @Override
    public synchronized void addMedals(long medals) {
        if (medals > 0) {
            state.payOut += medals * getBallsPerMedal();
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
        int active = board.activeBallCount();
        if (active > 0) {
            board.clearBalls();
            state.coin += active;
        }

        long rate = getBallsPerMedal();
        long totalBalls = state.coin + state.tray;
        long wholeMedals = totalBalls / rate;
        long ballsToDeduct = wholeMedals * rate;

        long trayDeducted = Math.min(state.tray, ballsToDeduct);
        long remainingToDeduct = ballsToDeduct - trayDeducted;
        long creditDeducted = Math.min(state.coin, remainingToDeduct);

        state.tray -= trayDeducted;
        state.coin -= creditDeducted;
        if (wholeMedals > 0) {
            stats.totalPayOut += wholeMedals;
        }
        return new CashoutResult(wholeMedals, creditDeducted, trayDeducted, state.gameCount);
    }

    @Override
    public synchronized void restoreCashedOutCoins(long creditAmount, long trayAmount) {
        long rate = getBallsPerMedal();
        long restoredBalls = Math.max(0L, creditAmount) + Math.max(0L, trayAmount);
        if (creditAmount > 0) {
            state.coin += creditAmount;
        }
        if (trayAmount > 0) {
            state.tray += trayAmount;
        }
        if (restoredBalls > 0) {
            stats.totalPayOut = Math.max(0L, stats.totalPayOut - (restoredBalls / rate));
        }
    }

    @Override
    public synchronized void cancelPlay() {
        state.shooting = false;
        board.clearBalls();
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.pseudoStep = 1;
        state.pseudoTarget = 1;
        state.previewType = PachinkoStaging.PreviewType.NONE;
        state.hasPushChance = false;
        state.pushFlashTicks = 0;
        state.jackpotTotalRounds = 0;
        state.jackpotCurrentRound = 0;
        state.jackpotRoundBalls = 0;
    }

    @Override
    public synchronized void resetRam() {
        board.clearBalls();
        state.coin = 0;
        state.tray = 0;
        state.payOut = 0;
        state.gameCount = 0;
        state.shooting = false;
        state.mode = PachinkoState.Mode.NORMAL;
        state.stRemaining = 0;
        state.hesoReserves.clear();
        state.denchuReserves.clear();
        state.phase = PachinkoState.Phase.IDLE;
        state.phaseTicks = 0;
        state.activeReserve = null;
        state.pseudoStep = 1;
        state.pseudoTarget = 1;
        state.previewType = PachinkoStaging.PreviewType.NONE;
        state.hasPushChance = false;
        state.pushFlashTicks = 0;
        state.displayDigits = new int[]{7, 7, 7};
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

    public synchronized boolean isRushOrJackpot() {
        return state.mode == PachinkoState.Mode.ST
                || state.phase == PachinkoState.Phase.JACKPOT_INTRO
                || state.phase == PachinkoState.Phase.JACKPOT_ROUND;
    }

    @Override
    public synchronized void tick(long tick, long nowMs, MachineContext context) {
        tickWithRandom(tick, ThreadLocalRandom.current(), context);
    }

    public synchronized void tickWithRandom(long tick, RandomGenerator rng, MachineContext context) {
        if (state.pushFlashTicks > 0) {
            state.pushFlashTicks--;
        }

        // 1. Payout balls smoothly (up to 4 balls per tick so 100+ ball jackpots feel brisk)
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

        // 2. Auto-launch balls when shooting is toggled ON
        if (state.shooting && (tick - lastLaunchTick) >= LAUNCH_INTERVAL_TICKS) {
            if (consumeOneBall()) {
                if (board.launchBall(state.handlePower, rng)) {
                    lastLaunchTick = tick;
                    context.playSound(SlotSound.PACHINKO_LAUNCH);
                } else {
                    state.coin++;
                }
            } else {
                state.shooting = false;
            }
        }

        // 3. Step 2D physics board
        boolean denchuOpen = isDenchuOpen();
        boolean attackerOpen = isAttackerOpen();
        List<PachinkoBoard.HitType> hits = board.stepTick(denchuOpen, attackerOpen, rng);
        for (PachinkoBoard.HitType hit : hits) {
            handleBoardHit(hit, rng, context);
        }

        // 4. Advance digital LCD staging & jackpot state machine
        advancePhase(rng, context);
    }

    @Override
    public synchronized void handleClick(int px, int py, boolean isAttack, long nowMs, MachineContext context) {
        if (isAttack) return;

        PachinkoScreenRenderer.ButtonAction action = PachinkoScreenRenderer.hitTest(px, py);
        if (action == null) return;

        switch (action) {
            case PUSH_BUTTON -> {
                if (state.phase == PachinkoState.Phase.PUSH_CHANCE) {
                    state.pushFlashTicks = 8;
                    context.playSound(SlotSound.PACHINKO_PUSH);
                    finishSpin(context);
                }
            }
            case SHOOT_TOGGLE -> {
                if (!state.shooting && (state.coin + state.tray) <= 0) {
                    context.playPlayerSound(Key.key("block.note_block.didgeridoo"), 1f, 1f);
                    return;
                }
                state.shooting = !state.shooting;
                context.playPlayerSound(Key.key("ui.button.click"), 0.8f, state.shooting ? 1.3f : 0.8f);
            }
            case POWER_1 -> setHandlePower(1, context);
            case POWER_2 -> setHandlePower(2, context);
            case POWER_3 -> setHandlePower(3, context);
            case POWER_4 -> setHandlePower(4, context);
            case POWER_5 -> setHandlePower(5, context);
            case LEND_COINS -> context.requestLend();
            case WITHDRAW_MEDAL -> context.requestWithdraw();
            case CASHOUT -> context.requestCashout();
        }
    }

    private void setHandlePower(int power, MachineContext context) {
        state.handlePower = Math.max(1, Math.min(5, power));
        context.playPlayerSound(Key.key("ui.button.click"), 0.7f, 0.8f + power * 0.15f);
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

    private void handleBoardHit(PachinkoBoard.HitType hit, RandomGenerator rng, MachineContext context) {
        switch (hit) {
            case HESO -> {
                state.payOut += PachinkoSpec.HESO_PAYOUT;
                if (state.hesoReserves.size() < PachinkoSpec.MAX_RESERVES) {
                    PachinkoStaging.ReserveEntry entry = createReserveEntry(rng, state.mode == PachinkoState.Mode.ST);
                    state.hesoReserves.add(entry);
                    context.playSound(entry.color().isHot() ? SlotSound.PACHINKO_RESERVE_HOT : SlotSound.PACHINKO_POCKET);
                } else {
                    context.playSound(SlotSound.PACHINKO_POCKET);
                }
            }
            case DENCHU -> {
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
                    stats.totalBonusPayOut += PachinkoSpec.ATTACKER_PAYOUT;
                    context.playSound(SlotSound.PACHINKO_ATTACKER);
                    if (state.jackpotRoundBalls >= PachinkoSpec.ATTACKER_BALLS_PER_ROUND) {
                        advanceJackpotRound();
                    }
                }
            }
            case OUT -> {
                // Ball exited playfield
            }
        }
    }

    private PachinkoStaging.ReserveEntry createReserveEntry(RandomGenerator rng, boolean stMode) {
        if (debugForce != null) {
            int rounds = debugForce == DebugForce.JACKPOT_10R ? PachinkoSpec.BIG_ROUNDS : PachinkoSpec.SMALL_ROUNDS;
            debugForce = null;
            return PachinkoStaging.createForcedJackpot(rng, rounds, true);
        }
        return PachinkoStaging.createReserve(rng, settingId, stMode);
    }

    private void advancePhase(RandomGenerator rng, MachineContext context) {
        switch (state.phase) {
            case IDLE -> {
                if (!state.denchuReserves.isEmpty()) {
                    PachinkoStaging.ReserveEntry entry = state.denchuReserves.remove(0);
                    startDigitalSpin(entry, rng);
                } else if (!state.hesoReserves.isEmpty()) {
                    PachinkoStaging.ReserveEntry entry = state.hesoReserves.remove(0);
                    startDigitalSpin(entry, rng);
                }
            }
            case SPINNING -> {
                state.phaseTicks++;
                if (state.phaseTicks < 8) {
                    spinAllDigits();
                } else if (state.phaseTicks == 8) {
                    state.displayDigits[0] = (state.pseudoStep < state.pseudoTarget)
                            ? ((state.targetDigits[0] % 9) + 1)
                            : state.targetDigits[0];
                } else if (state.phaseTicks < 15) {
                    state.displayDigits[1] = nextOceanDigit(state.displayDigits[1], 2);
                    state.displayDigits[2] = nextOceanDigit(state.displayDigits[2], 3);
                } else if (state.phaseTicks == 15) {
                    if (state.pseudoStep < state.pseudoTarget) {
                        state.displayDigits[1] = 7;
                        state.displayDigits[2] = nextOceanDigit(state.displayDigits[0], 2);
                        state.pseudoStep++;
                        state.phase = PachinkoState.Phase.PSEUDO_NEXT;
                        state.phaseTicks = 0;
                        context.playSound(SlotSound.PACHINKO_PSEUDO_NEXT);
                        return;
                    }
                    state.displayDigits[2] = state.targetDigits[2];
                    if (state.currentSpinReach) {
                        if (state.previewType != PachinkoStaging.PreviewType.NONE) {
                            state.phase = PachinkoState.Phase.REACH_PREVIEW;
                            state.phaseTicks = 0;
                            context.playSound(state.previewType == PachinkoStaging.PreviewType.FISH_SCHOOL
                                    ? SlotSound.PACHINKO_FISH_SCHOOL
                                    : SlotSound.PACHINKO_REACH);
                        } else {
                            state.phase = PachinkoState.Phase.SP_REACH;
                            state.phaseTicks = 0;
                            context.playSound(SlotSound.PACHINKO_REACH);
                        }
                        return;
                    }
                } else if (state.phaseTicks < SPIN_TICKS) {
                    state.displayDigits[1] = nextOceanDigit(state.displayDigits[1], 1);
                } else {
                    finishSpin(context);
                }
            }
            case PSEUDO_NEXT -> {
                state.phaseTicks++;
                if (state.phaseTicks >= PSEUDO_NEXT_TICKS) {
                    state.phase = PachinkoState.Phase.SPINNING;
                    state.phaseTicks = 0;
                }
            }
            case REACH_PREVIEW -> {
                state.phaseTicks++;
                if (state.phaseTicks % 3 == 0) {
                    state.displayDigits[1] = nextOceanDigit(state.displayDigits[1], 1);
                }
                if (state.phaseTicks >= REACH_PREVIEW_TICKS) {
                    state.phase = PachinkoState.Phase.SP_REACH;
                    state.phaseTicks = 0;
                }
            }
            case SP_REACH -> {
                state.phaseTicks++;
                if (state.phaseTicks % 4 == 0) {
                    state.displayDigits[1] = nextOceanDigit(state.displayDigits[1], 1);
                }
                if (state.phaseTicks >= SP_REACH_TICKS) {
                    if (state.hasPushChance) {
                        state.phase = PachinkoState.Phase.PUSH_CHANCE;
                        state.phaseTicks = 0;
                    } else {
                        finishSpin(context);
                    }
                }
            }
            case PUSH_CHANCE -> {
                state.phaseTicks++;
                if (state.phaseTicks % 2 == 0) {
                    state.displayDigits[1] = nextOceanDigit(state.displayDigits[1], 1);
                }
                if (state.phaseTicks >= PUSH_CHANCE_TICKS) {
                    state.pushFlashTicks = 6;
                    finishSpin(context);
                }
            }
            case JACKPOT_INTRO -> {
                state.phaseTicks++;
                if (state.phaseTicks >= JACKPOT_INTRO_TICKS) {
                    state.phase = PachinkoState.Phase.JACKPOT_ROUND;
                    state.phaseTicks = 0;
                    state.jackpotCurrentRound = 1;
                    state.jackpotRoundBalls = 0;
                }
            }
            case JACKPOT_ROUND -> {
                state.phaseTicks++;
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
                        context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null);
                    } else {
                        state.mode = PachinkoState.Mode.NORMAL;
                        state.stRemaining = 0;
                    }
                    state.phase = PachinkoState.Phase.IDLE;
                    state.phaseTicks = 0;
                    state.jackpotTotalRounds = 0;
                    state.jackpotCurrentRound = 0;
                    state.jackpotRoundBalls = 0;
                }
            }
        }
    }

    private void spinAllDigits() {
        state.displayDigits[0] = nextOceanDigit(state.displayDigits[0], 1);
        state.displayDigits[1] = nextOceanDigit(state.displayDigits[1], 2);
        state.displayDigits[2] = nextOceanDigit(state.displayDigits[2], 3);
    }

    private static int nextOceanDigit(int current, int step) {
        int normalized = Math.max(1, Math.min(9, current));
        return ((normalized - 1 + step) % 9) + 1;
    }

    private void startDigitalSpin(PachinkoStaging.ReserveEntry entry, RandomGenerator rng) {
        state.gameCount++;
        stats.totalGameCount++;

        // Honor debugForce if toggled after reserve was already queued
        PachinkoStaging.ReserveEntry active = entry;
        if (debugForce != null) {
            int rounds = debugForce == DebugForce.JACKPOT_10R ? PachinkoSpec.BIG_ROUNDS : PachinkoSpec.SMALL_ROUNDS;
            debugForce = null;
            active = PachinkoStaging.createForcedJackpot(rng, rounds, true);
        }

        state.activeReserve = active;
        state.pseudoStep = 1;
        state.pseudoTarget = Math.max(1, Math.min(3, active.pseudoCount()));
        state.previewType = active.preview();
        state.hasPushChance = active.hasPushChance();

        state.currentSpinJackpot = active.jackpot();
        state.currentSpinReach = active.reach();
        state.currentSpinRounds = active.rounds();
        state.currentSpinEnterSt = active.enterSt();

        if (active.jackpot()) {
            int d;
            if (active.rounds() >= PachinkoSpec.BIG_ROUNDS) {
                d = 7;
            } else if (active.enterSt()) {
                int[] odds = {1, 3, 5, 9};
                d = odds[rng.nextInt(odds.length)];
            } else {
                int[] evens = {2, 4, 6, 8};
                d = evens[rng.nextInt(evens.length)];
            }
            state.targetDigits = new int[]{d, d, d};
        } else if (active.reach()) {
            int d = 1 + rng.nextInt(9);
            int miss = nextOceanDigit(d, 1 + rng.nextInt(8));
            state.targetDigits = new int[]{d, miss, d};
        } else {
            int d0 = 1 + rng.nextInt(9);
            int d2 = nextOceanDigit(d0, 1 + rng.nextInt(8));
            int d1 = 1 + rng.nextInt(9);
            state.targetDigits = new int[]{d0, d1, d2};
        }

        state.phase = PachinkoState.Phase.SPINNING;
        state.phaseTicks = 0;
    }

    private void finishSpin(MachineContext context) {
        state.displayDigits = state.targetDigits.clone();
        state.activeReserve = null;
        state.hasPushChance = false;
        state.previewType = PachinkoStaging.PreviewType.NONE;

        if (state.currentSpinJackpot) {
            stats.totalBonusCount++;
            if (state.currentSpinRounds >= PachinkoSpec.BIG_ROUNDS) {
                stats.totalBigBonusCount++;
            }
            state.phase = PachinkoState.Phase.JACKPOT_INTRO;
            state.phaseTicks = 0;
            state.jackpotTotalRounds = state.currentSpinRounds;
            state.jackpotCurrentRound = 0;
            state.jackpotRoundBalls = 0;
            state.jackpotTotalPayout = 0;
            state.jackpotEnterSt = state.currentSpinEnterSt;
            context.playSound(SlotSound.PACHINKO_JACKPOT, 0, () ->
                    context.startBgmLoop(SlotSound.PACHINKO_RUSH_BGM, 2, this::isRushOrJackpot, null));
            return;
        }

        if (state.mode == PachinkoState.Mode.ST) {
            state.stRemaining--;
            if (state.stRemaining <= 0) {
                state.stRemaining = 0;
                state.mode = PachinkoState.Mode.NORMAL;
            }
        }
        state.phase = PachinkoState.Phase.IDLE;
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
                && state.phase != PachinkoState.Phase.JACKPOT_INTRO
                && state.phase != PachinkoState.Phase.JACKPOT_ROUND;
    }

    public synchronized boolean isAttackerOpen() {
        return state.phase == PachinkoState.Phase.JACKPOT_ROUND;
    }

    public synchronized PachinkoState getStateSnapshot() {
        return state.copy();
    }

    public synchronized RenderSnapshot getRenderSnapshot() {
        List<PachinkoBall> copyBalls = new ArrayList<>(board.activeBallCount());
        for (PachinkoBall b : board.getBalls()) {
            copyBalls.add(new PachinkoBall(b.x, b.y, b.vx, b.vy));
        }
        return new RenderSnapshot(state.copy(), copyBalls, isDenchuOpen(), isAttackerOpen());
    }

    @Override
    public synchronized String serializeState() {
        return state.toStateJson();
    }

    @Override
    public synchronized MachineSnapshot snapshot() {
        long persistedCoin = state.coin + board.activeBallCount();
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
