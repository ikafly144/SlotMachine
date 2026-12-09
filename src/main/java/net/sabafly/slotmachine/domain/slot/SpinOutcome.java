package net.sabafly.slotmachine.domain.slot;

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
