// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import org.jetbrains.annotations.Nullable;

/**
 * Describes a floating 3D ItemDisplay overlay element positioned in machine-local coordinates
 * (right, up, forward in blocks relative to the machine screen plane center).
 * When {@code itemKey} is null, the overlay item is hidden/destroyed.
 */
public record OverlayItem(
        String id,
        double rightOffset,
        double upOffset,
        double forwardOffset,
        float scale,
        float yawSpinRadians,
        float rollRadians,
        @Nullable String itemKey,
        boolean glint
) {
    public OverlayItem(
            String id,
            double rightOffset,
            double upOffset,
            double forwardOffset,
            float scale,
            float yawSpinRadians,
            @Nullable String itemKey,
            boolean glint
    ) {
        this(id, rightOffset, upOffset, forwardOffset, scale, yawSpinRadians, 0f, itemKey, glint);
    }
}
