// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.sound.SlotSound;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

public interface MachineContext {
    void playSound(SlotSound sound);

    void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete);

    void playPlayerSound(Key soundKey, float volume, float pitch);

    default void swingHand() {
    }

    void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound);

    void requestLend();

    void requestCashout();

    void requestWithdraw();

    default void requestOpenPrizeMenu() {
    }

    default void requestOpenExchangeMenu() {
    }

    default void spawnParticle(
            String particleKey,
            double rightOffset,
            double upOffset,
            double forwardOffset,
            int count,
            double spread,
            double speed
    ) {
    }

    MachineContext NOOP = new MachineContext() {
        @Override
        public void playSound(SlotSound sound) {
        }

        @Override
        public void playSound(SlotSound sound, int delayTicks, @Nullable Runnable onComplete) {
        }

        @Override
        public void playPlayerSound(Key soundKey, float volume, float pitch) {
        }

        @Override
        public void startBgmLoop(SlotSound loopSound, int barDelayTicks, BooleanSupplier shouldContinue, @Nullable SlotSound endSound) {
        }

        @Override
        public void requestLend() {
        }

        @Override
        public void requestCashout() {
        }

        @Override
        public void requestWithdraw() {
        }
    };
}
