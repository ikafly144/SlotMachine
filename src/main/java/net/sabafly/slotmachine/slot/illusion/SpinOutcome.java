// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.illusion;

import org.jetbrains.annotations.NotNull;

public record SpinOutcome(
        @NotNull Flag flag,
        boolean withCherry,
        boolean earlyAnnounce
) {
    public boolean isCherry() {
        return withCherry || flag == Flag.F_CHERRY;
    }

    public SpinOutcome withoutCherry() {
        return new SpinOutcome(flag, false, earlyAnnounce);
    }
}
