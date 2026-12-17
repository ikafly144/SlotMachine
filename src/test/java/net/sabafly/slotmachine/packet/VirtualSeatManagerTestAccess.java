// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.function.Predicate;

public final class VirtualSeatManagerTestAccess {
    private VirtualSeatManagerTestAccess() {
    }

    public static VirtualSeatManager createSeatManager(Plugin plugin, Predicate<UUID> onlineChecker) {
        return new VirtualSeatManager(plugin, onlineChecker);
    }

    public static VirtualScreenManager createScreenManager(
            Plugin plugin,
            VirtualScreenManager.ScreenClickHandler clickHandler,
            VirtualSeatManager seatManager
    ) {
        return new VirtualScreenManager(plugin, clickHandler, seatManager);
    }

    public static void putSession(VirtualSeatManager seatManager, VirtualSeatManager.SeatSession session) {
        seatManager.putSessionForTest(session);
    }
}
