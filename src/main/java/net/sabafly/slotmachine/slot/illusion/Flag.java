// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.random.RandomGenerator;

import static net.sabafly.slotmachine.slot.illusion.WheelPattern.*;

public enum Flag {
    F_BB(0, SEVEN, SEVEN, SEVEN),
    F_RB(0, SEVEN, SEVEN, BAR),
    F_CHERRY(2, CHERRY),
    F_BELL(14, BELL, BELL, BELL),
    F_GRAPE(8, GRAPE, GRAPE, GRAPE),
    F_REPLAY(0, REPLAY, REPLAY, REPLAY),
    F_CLOWN(10, CLOWN, CLOWN, CLOWN);

    private final List<WheelPattern> wheelPatterns;
    private final int coin;

    Flag(int coin, WheelPattern... wheelPatterns) {
        this.coin = coin;
        this.wheelPatterns = List.of(wheelPatterns);
    }

    public List<WheelPattern> getWheelPatterns() {
        return wheelPatterns;
    }

    public int getCoin() {
        return coin;
    }

    public boolean isBonus() {
        return this == F_BB || this == F_RB;
    }

    public boolean isBigBonus() {
        return this == F_BB;
    }

    public boolean isRegularBonus() {
        return this == F_RB;
    }

    @Nullable
    public static Flag matchLine(WheelPattern... patterns) {
        for (Flag flag : values()) {
            if (patterns.length < flag.wheelPatterns.size()) {
                continue;
            }
            boolean match = true;
            for (int i = 0; i < flag.wheelPatterns.size(); i++) {
                if (patterns[i] != flag.wheelPatterns.get(i)) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return flag;
            }
        }
        return null;
    }

    @Nullable
    public static SpinOutcome generate(RandomGenerator rng, Setting setting) {
        int roll = rng.nextInt(65536);
        roll -= setting.big();
        if (roll < 0) return new SpinOutcome(F_BB, false, rng.nextInt(4) == 0);
        roll -= setting.reg();
        if (roll < 0) return new SpinOutcome(F_RB, false, rng.nextInt(4) == 0);
        roll -= setting.bigCherry();
        if (roll < 0) return new SpinOutcome(F_BB, true, false);
        roll -= setting.regCherry();
        if (roll < 0) return new SpinOutcome(F_RB, true, false);
        roll -= setting.cherry();
        if (roll < 0) return new SpinOutcome(F_CHERRY, true, false);
        roll -= setting.bell();
        if (roll < 0) return new SpinOutcome(F_BELL, false, false);
        roll -= setting.grape();
        if (roll < 0) return new SpinOutcome(F_GRAPE, false, false);
        roll -= setting.replay();
        if (roll < 0) return new SpinOutcome(F_REPLAY, false, false);
        roll -= setting.clown();
        if (roll < 0) return new SpinOutcome(F_CLOWN, false, false);
        return null;
    }
}
