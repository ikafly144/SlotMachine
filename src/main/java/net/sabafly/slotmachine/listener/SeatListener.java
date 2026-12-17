// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.listener;

import net.sabafly.slotmachine.packet.VirtualScreenManager;
import net.sabafly.slotmachine.packet.VirtualSeatManager;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;

/**
 * Keeps virtual seat sessions in sync with player lifecycle events such as quit,
 * teleportation, knockback/velocity, external movement, and death.
 */
public class SeatListener implements Listener {
    public static final double MOVE_DISMOUNT_DISTANCE_SQUARED = 0.35 * 0.35;
    public static final double TELEPORT_EPSILON_SQUARED = 1.0e-4;
    public static final double VELOCITY_THRESHOLD_SQUARED = 0.01 * 0.01;

    private final VirtualScreenManager screenManager;

    public SeatListener(VirtualScreenManager screenManager) {
        this.screenManager = screenManager;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        screenManager.handlePlayerQuit(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (screenManager.getSeatManager().getSessionForPlayer(player.getUniqueId()) == null) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() != to.getWorld() || from.distanceSquared(to) > TELEPORT_EPSILON_SQUARED) {
            screenManager.handlePlayerDisplaced(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerVelocity(PlayerVelocityEvent event) {
        Player player = event.getPlayer();
        if (screenManager.getSeatManager().getSessionForPlayer(player.getUniqueId()) == null) {
            return;
        }
        if (event.getVelocity().lengthSquared() > VELOCITY_THRESHOLD_SQUARED) {
            screenManager.handlePlayerDisplaced(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!event.hasChangedPosition()) {
            return;
        }
        Player player = event.getPlayer();
        VirtualSeatManager.SeatSession session = screenManager.getSeatManager().getSessionForPlayer(player.getUniqueId());
        if (session != null && session.hasMovedBeyond(event.getTo(), MOVE_DISMOUNT_DISTANCE_SQUARED)) {
            screenManager.handlePlayerDisplaced(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        if (screenManager.getSeatManager().getSessionForPlayer(player.getUniqueId()) != null) {
            screenManager.handlePlayerDisplaced(player);
        }
    }
}
