package net.sabafly.slotmachine.slot.juggler;

import org.jetbrains.annotations.Nullable;

/**
 * Variant-specific premium GOGO! announcement effects (all guarantee BIG BONUS).
 */
public enum JugglerPremiumEffect {
    NONE,

    // My Juggler V premium effects
    MY_RAINBOW,
    MY_COLOR_GREEN,
    MY_COLOR_BLUE,
    MY_COLOR_RED,
    MY_STEP_UP,
    MY_TORAPPI,

    // Funky Juggler 2 premium effects
    FUNKY_GAKO_MACHINEGUN,
    FUNKY_ELEKI,
    FUNKY_DRIFT,
    FUNKY_SEVEN_SEG,
    FUNKY_TENPAI_LETS_GO,
    FUNKY_MAROKICHI;

    public boolean isActive() {
        return this != NONE;
    }

    public boolean isFunkyRapidFlash() {
        return this == FUNKY_GAKO_MACHINEGUN
                || this == FUNKY_ELEKI
                || this == FUNKY_TENPAI_LETS_GO
                || this == FUNKY_MAROKICHI;
    }

    public static JugglerPremiumEffect parseOrNone(@Nullable String name) {
        if (name == null || name.isBlank()) {
            return NONE;
        }
        try {
            return valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return NONE;
        }
    }
}
