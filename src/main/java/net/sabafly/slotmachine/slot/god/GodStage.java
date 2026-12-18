// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot.god;

/**
 * Stages for Smaslot Million God - Kamigami no Kiseki (スマスロ ミリオンゴッド-神々の軌跡-).
 */
public enum GodStage {
    // Normal stages
    APOLLO,
    APHRODITE,
    ARTEMIS,
    ACROPOLIS,
    ATHENA,
    GAIA_STAGE,

    // Z-ZONE / Z-GAME
    Z_ZONE_STAGE,
    Z_GAME_STAGE,

    // GG stages
    GG_OLYMPUS,
    GG_POSEIDON,
    GG_ZEUS,
    GG_GOD,
    GG_AMAZING,

    // G-ZONE
    G_ZONE_STAGE,

    // SGG planetary stages (10G / 20G / 30G / 50G / 100G) + 3G retry
    SGG_MOON,
    SGG_MARS,
    SGG_SATURN,
    SGG_PLUTO,
    SGG_JUPITER,
    SGG_RETRY_STAGE;

    public static GodStage parseCompat(String name) {
        if (name == null || name.isBlank()) {
            return APOLLO;
        }
        return switch (name) {
            case "ARGOS", "OLYMPUS" -> APOLLO;
            case "TEMPLE" -> ARTEMIS;
            case "POSEIDON" -> ACROPOLIS;
            case "SGG_STAGE", "SGG_MEDUSA" -> SGG_MOON;
            case "G_STOP_STAGE" -> Z_ZONE_STAGE;
            default -> {
                try {
                    yield GodStage.valueOf(name);
                } catch (IllegalArgumentException ignored) {
                    yield APOLLO;
                }
            }
        };
    }
}
