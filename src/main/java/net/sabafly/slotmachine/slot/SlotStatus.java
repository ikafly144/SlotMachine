// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

public enum SlotStatus {
    IDLE(false),
    WAITING(false),
    PLAYING(true),
    MAINTENANCE(false);

    private final boolean playing;

    SlotStatus(boolean playing) {
        this.playing = playing;
    }

    public boolean isPlaying() {
        return playing;
    }
}
