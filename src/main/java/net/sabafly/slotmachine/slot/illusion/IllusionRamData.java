// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import net.sabafly.slotmachine.slot.SlotStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

public class IllusionRamData {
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
    public int currentBet;
    public int lastBet = 3;

    // Variant-specific premium & chain BGM tracking
    public IllusionPremiumEffect premiumEffect = IllusionPremiumEffect.NONE;
    public int gamesSinceLastBonus;
    public boolean bonusChainSpecial;
    public boolean hasBonusHistory;

    // Optional mid-spin persistence fields (restored on chunk reload / server restart)
    public @Nullable SlotStatus savedStatus;
    public @Nullable SpinOutcome savedSpinOutcome;
    public @Nullable int[] savedReelIndices;
    public @Nullable boolean[] savedReelRunning;

    public IllusionRamData() {
    }

    public IllusionRamData(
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

    public IllusionRamData copy() {
        IllusionRamData c = new IllusionRamData(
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
        c.currentBet = currentBet;
        c.lastBet = lastBet;
        c.premiumEffect = premiumEffect != null ? premiumEffect : IllusionPremiumEffect.NONE;
        c.gamesSinceLastBonus = gamesSinceLastBonus;
        c.bonusChainSpecial = bonusChainSpecial;
        c.hasBonusHistory = hasBonusHistory;
        c.savedStatus = savedStatus;
        c.savedSpinOutcome = savedSpinOutcome;
        c.savedReelIndices = savedReelIndices != null ? Arrays.copyOf(savedReelIndices, savedReelIndices.length) : null;
        c.savedReelRunning = savedReelRunning != null ? Arrays.copyOf(savedReelRunning, savedReelRunning.length) : null;
        return c;
    }

    public String toStateJson() {
        SerializedState state = new SerializedState(
                estOutcome != null ? estOutcome.flag().name() : null,
                estOutcome != null && estOutcome.withCherry(),
                estOutcome != null && estOutcome.earlyAnnounce(),
                bonusCoinCount,
                bonusFlag != null ? bonusFlag.name() : null,
                bonusAnnounced,
                replay,
                currentBet,
                lastBet,
                savedStatus != null ? savedStatus.name() : null,
                savedSpinOutcome != null ? savedSpinOutcome.flag().name() : null,
                savedSpinOutcome != null && savedSpinOutcome.withCherry(),
                savedSpinOutcome != null && savedSpinOutcome.earlyAnnounce(),
                savedReelIndices != null ? Arrays.copyOf(savedReelIndices, savedReelIndices.length) : null,
                savedReelRunning != null ? Arrays.copyOf(savedReelRunning, savedReelRunning.length) : null,
                premiumEffect != null ? premiumEffect.name() : IllusionPremiumEffect.NONE.name(),
                gamesSinceLastBonus,
                bonusChainSpecial,
                hasBonusHistory
        );
        return GSON.toJson(state);
    }

    public static IllusionRamData fromState(
            long coin,
            long tray,
            long payOut,
            long gameCount,
            @Nullable String stateJson
    ) {
        IllusionRamData ram = new IllusionRamData();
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
            ram.currentBet = Math.max(0, Math.min(3, state.currentBet));
            ram.lastBet = (state.lastBet >= 1 && state.lastBet <= 3) ? state.lastBet : 3;
            ram.savedStatus = parseStatus(state.status);
            if (state.spinFlag != null) {
                Flag parsedSpin = parseFlag(state.spinFlag);
                if (parsedSpin != null) {
                    ram.savedSpinOutcome = new SpinOutcome(parsedSpin, state.spinCherry, state.spinEarly);
                }
            }
            if (state.reelIndices != null && state.reelIndices.length == 3) {
                ram.savedReelIndices = Arrays.copyOf(state.reelIndices, 3);
            }
            if (state.reelRunning != null && state.reelRunning.length == 3) {
                ram.savedReelRunning = Arrays.copyOf(state.reelRunning, 3);
            }
            ram.premiumEffect = IllusionPremiumEffect.parseOrNone(state.premiumEffect);
            ram.gamesSinceLastBonus = Math.max(0, state.gamesSinceLastBonus);
            ram.bonusChainSpecial = state.bonusChainSpecial;
            ram.hasBonusHistory = state.hasBonusHistory;
        } catch (JsonSyntaxException ignored) {
            // Fall back to clean Illusion-specific state if JSON is malformed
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

    private static @Nullable SlotStatus parseStatus(@Nullable String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return SlotStatus.valueOf(name);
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
            boolean replay,
            int currentBet,
            int lastBet,
            @Nullable String status,
            @Nullable String spinFlag,
            boolean spinCherry,
            boolean spinEarly,
            @Nullable int[] reelIndices,
            @Nullable boolean[] reelRunning,
            @Nullable String premiumEffect,
            int gamesSinceLastBonus,
            boolean bonusChainSpecial,
            boolean hasBonusHistory
    ) {
    }
}
