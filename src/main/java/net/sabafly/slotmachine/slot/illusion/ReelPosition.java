// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

public enum ReelPosition {
    LEFT,
    CENTER,
    RIGHT;

    public int getIndex() {
        return ordinal();
    }
}
