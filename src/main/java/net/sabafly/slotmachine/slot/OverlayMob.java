// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import org.jetbrains.annotations.Nullable;

/**
 * Describes a scaled packet-based virtual mob entity positioned in machine-local coordinates
 * (right, up, forward in blocks relative to the machine screen plane center).
 * {@code yawOffsetDegrees} is relative to the machine's facing yaw (0 = facing viewer,
 * negative/positive turns left/right relative to viewer).
 * When {@code entityKey} is null, the virtual mob is hidden/destroyed.
 */
public record OverlayMob(
        String id,
        double rightOffset,
        double upOffset,
        double forwardOffset,
        float yawOffsetDegrees,
        float pitchDegrees,
        float scale,
        @Nullable String entityKey
) {
}
