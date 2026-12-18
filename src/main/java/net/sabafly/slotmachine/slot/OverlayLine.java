// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.Nullable;

/**
 * Describes a single floating TextDisplay overlay element positioned in machine-local coordinates
 * (right, up, forward in blocks relative to the machine screen plane center).
 * When {@code text} is null, the overlay element is hidden/destroyed.
 */
public record OverlayLine(
        String id,
        double rightOffset,
        double upOffset,
        double forwardOffset,
        float scale,
        int backgroundArgb,
        boolean shadow,
        @Nullable Component text
) {
}
