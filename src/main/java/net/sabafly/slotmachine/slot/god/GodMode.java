// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

/**
 * Surface modes (表モード) for Smaslot Million God - Kamigami no Kiseki.
 */
public enum GodMode {
    LOW_A,
    LOW_B,
    NORMAL,
    HEAVEN_PREP,
    HEAVEN,
    SUPER_HEAVEN;

    public GodMode nextUp() {
        int next = Math.min(values().length - 1, ordinal() + 1);
        return values()[next];
    }

    public GodMode nextDown() {
        int prev = Math.max(0, ordinal() - 1);
        return values()[prev];
    }

    /**
     * Backwards-compatible parser for legacy mode names from earlier saves.
     */
    public static GodMode parseCompat(String name) {
        if (name == null || name.isBlank()) {
            return LOW_A;
        }
        return switch (name) {
            case "LOW" -> LOW_A;
            case "HEAVEN_SHORT", "HEAVEN_LONG" -> HEAVEN;
            default -> {
                try {
                    yield GodMode.valueOf(name);
                } catch (IllegalArgumentException ignored) {
                    yield LOW_A;
                }
            }
        };
    }
}
