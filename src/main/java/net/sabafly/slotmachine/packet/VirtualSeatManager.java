// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Manages client-side packet-only virtual seats (zero-hitbox TextDisplay vehicles)
 * so players can sit ~1.3 blocks in front of a machine and control it via A/D/Space/Shift.
 */
public class VirtualSeatManager {
    public static final double SEAT_FORWARD_DISTANCE = 0.6;
    // Minecraft 1.20.5+ / 1.21+ / 26.x: Player eye height (1.62) minus Player VEHICLE attachment (0.60) on 0-height TextDisplay = +1.02
    public static final double PLAYER_RIDING_EYE_HEIGHT = 1.02;
    public static final double SEAT_SPAWN_Y_OFFSET = -PLAYER_RIDING_EYE_HEIGHT;
    private static final long LATE_VIEWER_MOUNT_RESEND_TICKS = 10L;

    private static final Set<Material> HAZARDOUS_MATERIALS = EnumSet.of(
            Material.LAVA,
            Material.FIRE,
            Material.SOUL_FIRE,
            Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE,
            Material.MAGMA_BLOCK,
            Material.CACTUS,
            Material.SWEET_BERRY_BUSH,
            Material.POWDER_SNOW,
            Material.WITHER_ROSE,
            Material.POINTED_DRIPSTONE
    );

    public record SeatSession(
            UUID playerId,
            UUID machineId,
            int seatEntityId,
            String worldName,
            int screenX,
            int screenY,
            int screenZ,
            BlockFace facing,
            double anchorX,
            double anchorY,
            double anchorZ
    ) {
        public boolean hasMovedBeyond(Location location, double maxDistanceSquared) {
            if (location == null || location.getWorld() == null || !worldName.equals(location.getWorld().getName())) {
                return true;
            }
            return hasMovedBeyond(location.getX(), location.getY(), location.getZ(), maxDistanceSquared);
        }

        public boolean hasMovedBeyond(double x, double y, double z, double maxDistanceSquared) {
            double dx = x - anchorX;
            double dy = y - anchorY;
            double dz = z - anchorZ;
            return (dx * dx + dy * dy + dz * dz) > maxDistanceSquared;
        }
    }

    public record SeatResult(boolean seated, @Nullable SeatSession replacedSession) {
    }

    private record SeatVisual(
            SeatSession session,
            UUID seatUuid,
            int occupantEntityId,
            Vector3d position,
            float yaw,
            Set<UUID> viewers
    ) {
        SeatVisual(SeatSession session, UUID seatUuid, int occupantEntityId, Vector3d position, float yaw) {
            this(session, seatUuid, occupantEntityId, position, yaw, ConcurrentHashMap.newKeySet());
        }
    }

    private final Plugin plugin;
    private final Predicate<UUID> onlineChecker;
    private final Map<UUID, SeatSession> byPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, SeatSession> byMachine = new ConcurrentHashMap<>();
    private final Map<UUID, SeatVisual> visualsByMachine = new ConcurrentHashMap<>();

    public VirtualSeatManager(Plugin plugin) {
        this(plugin, VirtualSeatManager::isBukkitPlayerOnline);
    }

    VirtualSeatManager(Plugin plugin, Predicate<UUID> onlineChecker) {
        this.plugin = plugin;
        this.onlineChecker = onlineChecker;
    }

    private static boolean isBukkitPlayerOnline(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        return player != null && player.isOnline();
    }

    public synchronized boolean isOccupiedByOther(UUID machineId, UUID playerId) {
        if (machineId == null || playerId == null) {
            return false;
        }
        SeatSession existingMachineSeat = byMachine.get(machineId);
        if (existingMachineSeat == null || existingMachineSeat.playerId().equals(playerId)) {
            return false;
        }
        if (onlineChecker.test(existingMachineSeat.playerId())) {
            return true;
        }
        removeSeatInternal(existingMachineSeat, false, false);
        return false;
    }

    synchronized void putSessionForTest(SeatSession session) {
        byPlayer.put(session.playerId(), session);
        byMachine.put(session.machineId(), session);
    }

    public synchronized SeatResult seat(Player player, VirtualScreen screen) {
        UUID playerId = player.getUniqueId();
        UUID machineId = screen.getMachineId();

        SeatSession existingMachineSeat = byMachine.get(machineId);
        if (existingMachineSeat != null) {
            if (existingMachineSeat.playerId().equals(playerId)) {
                return new SeatResult(true, null);
            }
            if (onlineChecker.test(existingMachineSeat.playerId())) {
                return new SeatResult(false, null);
            }
            removeSeatInternal(existingMachineSeat, false, false);
        }

        SeatSession existingPlayerSeat = byPlayer.get(playerId);
        if (existingPlayerSeat != null) {
            removeSeatInternal(existingPlayerSeat, true, false);
        }

        int seatEntityId = VirtualIdAllocator.nextEntityId(player.getWorld());
        UUID seatUuid = UUID.randomUUID();

        Vector3d pos = computeSeatPosition(screen);
        float yawToScreen = toFacingScreenYaw(screen.getFacing());

        Location playerLoc = player.getLocation();
        SeatSession session = new SeatSession(
                playerId,
                machineId,
                seatEntityId,
                screen.getWorldName(),
                screen.getX(),
                screen.getY(),
                screen.getZ(),
                screen.getFacing(),
                playerLoc.getX(),
                playerLoc.getY(),
                playerLoc.getZ()
        );
        SeatVisual visual = new SeatVisual(session, seatUuid, player.getEntityId(), pos, yawToScreen);

        byPlayer.put(playerId, session);
        byMachine.put(machineId, session);
        visualsByMachine.put(machineId, visual);

        sendSpawnAndMount(player, visual);

        for (UUID viewerId : screen.getViewers()) {
            if (viewerId.equals(playerId)) {
                continue;
            }
            Player viewer = Bukkit.getPlayer(viewerId);
            if (viewer != null
                    && viewer.isOnline()
                    && viewer.getWorld().getName().equals(screen.getWorldName())
                    && viewer.canSee(player)
                    && visual.viewers().add(viewerId)) {
                sendSpawnAndMount(viewer, visual);
            }
        }
        return new SeatResult(true, existingPlayerSeat);
    }

    /**
     * Synchronizes a machine's active virtual seat entity for another player entering or leaving view range.
     */
    public void syncSeatForViewer(UUID machineId, Player viewer, boolean inRange) {
        if (!visualsByMachine.containsKey(machineId)) {
            return;
        }
        SeatVisual scheduleResendFor = null;
        UUID viewerId = viewer.getUniqueId();
        synchronized (this) {
            SeatVisual visual = visualsByMachine.get(machineId);
            if (visual == null || viewerId.equals(visual.session().playerId())) {
                return;
            }
            if (inRange) {
                Player occupant = Bukkit.getPlayer(visual.session().playerId());
                if (occupant == null || !occupant.isOnline() || !viewer.canSee(occupant)) {
                    return;
                }
                if (visual.viewers().add(viewerId)) {
                    sendSpawnAndMount(viewer, visual);
                    if (plugin.isEnabled()) {
                        scheduleResendFor = visual;
                    }
                }
            } else if (visual.viewers().remove(viewerId) && viewer.isOnline()) {
                sendDismountAndDestroy(viewer, visual.session().seatEntityId());
            }
        }

        if (scheduleResendFor != null) {
            SeatVisual expectedVisual = scheduleResendFor;
            // Resend SetPassengers briefly after spawn in case the occupant entity packet arrived after screen spawn.
            viewer.getScheduler().runDelayed(plugin, task -> {
                synchronized (VirtualSeatManager.this) {
                    if (!viewer.isOnline()
                            || visualsByMachine.get(machineId) != expectedVisual
                            || !expectedVisual.viewers().contains(viewerId)) {
                        return;
                    }
                    PacketEvents.getAPI().getPlayerManager().sendPacket(
                            viewer,
                            new WrapperPlayServerSetPassengers(
                                    expectedVisual.session().seatEntityId(),
                                    new int[]{expectedVisual.occupantEntityId()}
                            )
                    );
                }
            }, null, LATE_VIEWER_MOUNT_RESEND_TICKS);
        }
    }

    public void removeViewerSilently(UUID viewerId) {
        for (SeatVisual visual : visualsByMachine.values()) {
            visual.viewers().remove(viewerId);
        }
    }

    public synchronized @Nullable SeatSession unseatPlayer(UUID playerId, boolean sendPackets) {
        return unseatPlayer(playerId, sendPackets, sendPackets);
    }

    public synchronized @Nullable SeatSession unseatPlayer(UUID playerId, boolean sendPackets, boolean repositionPlayer) {
        SeatSession session = byPlayer.get(playerId);
        if (session == null) {
            return null;
        }
        removeSeatInternal(session, sendPackets, repositionPlayer);
        return session;
    }

    public synchronized boolean unseatIfMatches(SeatSession expected, boolean sendPackets) {
        SeatSession current = byPlayer.get(expected.playerId());
        if (!expected.equals(current)) {
            return false;
        }
        removeSeatInternal(current, sendPackets, sendPackets);
        return true;
    }

    public synchronized @Nullable SeatSession unseatPlayerAtMachine(UUID playerId, UUID machineId, boolean sendPackets) {
        SeatSession current = byPlayer.get(playerId);
        if (current == null || !current.machineId().equals(machineId)) {
            return null;
        }
        removeSeatInternal(current, sendPackets, sendPackets);
        return current;
    }

    public synchronized @Nullable SeatSession unseatMachine(UUID machineId) {
        SeatSession session = byMachine.get(machineId);
        if (session == null) {
            return null;
        }
        removeSeatInternal(session, true, true);
        return session;
    }

    public synchronized void clearAll() {
        for (SeatSession session : byPlayer.values().toArray(SeatSession[]::new)) {
            removeSeatInternal(session, true, false);
        }
        byPlayer.clear();
        byMachine.clear();
        visualsByMachine.clear();
    }

    public @Nullable SeatSession getSessionForPlayer(UUID playerId) {
        return byPlayer.get(playerId);
    }

    public @Nullable SeatSession getSessionForMachine(UUID machineId) {
        return byMachine.get(machineId);
    }

    public boolean hasActiveSeat(UUID machineId) {
        return visualsByMachine.containsKey(machineId);
    }

    public boolean isSeatedAt(UUID playerId, UUID machineId) {
        SeatSession s = byPlayer.get(playerId);
        return s != null && s.machineId().equals(machineId);
    }

    public static Vector3d computeSeatPosition(VirtualScreen screen) {
        BlockFace facing = screen.getFacing();
        double nx = facing.getModX();
        double nz = facing.getModZ();
        double baseOffset = screen.isVisible()
                ? VirtualScreen.VISIBLE_FRAME_PLANE_OFFSET
                : VirtualScreen.INVISIBLE_FRAME_PLANE_OFFSET;
        double planeCenterX = (screen.getX() + 0.5) - nx * baseOffset;
        double planeCenterY = screen.getY() + 0.5;
        double planeCenterZ = (screen.getZ() + 0.5) - nz * baseOffset;

        return new Vector3d(
                planeCenterX + nx * SEAT_FORWARD_DISTANCE,
                planeCenterY + SEAT_SPAWN_Y_OFFSET,
                planeCenterZ + nz * SEAT_FORWARD_DISTANCE
        );
    }

    /**
     * Returns the client-side eye position of a player seated on this screen's virtual seat entity.
     */
    public static Vector3d computeSeatEyePosition(VirtualScreen screen) {
        Vector3d seatPos = computeSeatPosition(screen);
        return new Vector3d(seatPos.x, seatPos.y + PLAYER_RIDING_EYE_HEIGHT, seatPos.z);
    }

    private void removeSeatInternal(SeatSession session, boolean sendPackets, boolean repositionPlayer) {
        byPlayer.remove(session.playerId(), session);
        byMachine.remove(session.machineId(), session);
        SeatVisual visual = visualsByMachine.remove(session.machineId());

        if (visual != null) {
            for (UUID viewerId : visual.viewers()) {
                Player viewer = Bukkit.getPlayer(viewerId);
                if (viewer != null && viewer.isOnline()) {
                    sendDismountAndDestroy(viewer, session.seatEntityId());
                }
            }
            visual.viewers().clear();
        }

        if (!sendPackets) {
            return;
        }
        Player player = Bukkit.getPlayer(session.playerId());
        if (player != null && player.isOnline()) {
            sendDismountAndDestroy(player, session.seatEntityId());
            if (repositionPlayer && plugin.isEnabled()) {
                scheduleReposition(session);
            }
        }
    }

    private static void sendSpawnAndMount(Player recipient, SeatVisual visual) {
        int seatEntityId = visual.session().seatEntityId();
        WrapperPlayServerSpawnEntity spawn = new WrapperPlayServerSpawnEntity(
                seatEntityId,
                Optional.of(visual.seatUuid()),
                EntityTypes.TEXT_DISPLAY,
                visual.position(),
                0f,
                visual.yaw(),
                visual.yaw(),
                0,
                Optional.empty()
        );
        WrapperPlayServerSetPassengers mount = new WrapperPlayServerSetPassengers(
                seatEntityId,
                new int[]{visual.occupantEntityId()}
        );
        var pm = PacketEvents.getAPI().getPlayerManager();
        pm.sendPacket(recipient, spawn);
        pm.sendPacket(recipient, mount);
    }

    private static void sendDismountAndDestroy(Player recipient, int seatEntityId) {
        var pm = PacketEvents.getAPI().getPlayerManager();
        pm.sendPacket(recipient, new WrapperPlayServerSetPassengers(seatEntityId, new int[0]));
        pm.sendPacket(recipient, new WrapperPlayServerDestroyEntities(seatEntityId));
    }

    private void scheduleReposition(SeatSession session) {
        World world = Bukkit.getWorld(session.worldName());
        if (world == null) {
            return;
        }
        int chunkX = session.screenX() >> 4;
        int chunkZ = session.screenZ() >> 4;
        if (!world.isChunkLoaded(chunkX, chunkZ)) {
            return;
        }

        Bukkit.getRegionScheduler().execute(plugin, world, chunkX, chunkZ, () -> {
            if (!plugin.isEnabled() || byPlayer.containsKey(session.playerId())) {
                return;
            }
            DismountPositionFinder.Position safePos = DismountPositionFinder.findSafePosition(
                    session.screenX(),
                    session.screenY(),
                    session.screenZ(),
                    session.facing(),
                    new BukkitBlockProbe(world)
            );
            if (safePos == null) {
                return;
            }
            Player player = Bukkit.getPlayer(session.playerId());
            if (player == null || !player.isOnline()) {
                return;
            }
            player.getScheduler().run(plugin, task -> {
                if (!player.isOnline()
                        || byPlayer.containsKey(session.playerId())
                        || !player.getWorld().getName().equals(session.worldName())) {
                    return;
                }
                Location current = player.getLocation();
                Location target = new Location(
                        world,
                        safePos.x(),
                        safePos.y(),
                        safePos.z(),
                        current.getYaw(),
                        current.getPitch()
                );
                player.teleportAsync(target);
            }, null);
        });
    }

    private static float toFacingScreenYaw(BlockFace screenFacing) {
        return switch (screenFacing) {
            case SOUTH -> 180f;
            case NORTH -> 0f;
            case EAST -> 90f;
            case WEST -> -90f;
            default -> 0f;
        };
    }

    private static final class BukkitBlockProbe implements DismountPositionFinder.BlockProbe {
        private final World world;

        private BukkitBlockProbe(World world) {
            this.world = world;
        }

        @Override
        public boolean isLoaded(int x, int z) {
            int cx = x >> 4;
            int cz = z >> 4;
            return Bukkit.isOwnedByCurrentRegion(world, cx, cz) && world.isChunkLoaded(cx, cz);
        }

        @Override
        public boolean isPassable(int x, int y, int z) {
            if (y < world.getMinHeight()) {
                return false;
            }
            if (y >= world.getMaxHeight()) {
                return true;
            }
            return world.getBlockAt(x, y, z).isPassable();
        }

        @Override
        public boolean isHazardous(int x, int y, int z) {
            if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
                return false;
            }
            return HAZARDOUS_MATERIALS.contains(world.getBlockAt(x, y, z).getType());
        }

        @Override
        public double supportTopOffset(int x, int y, int z) {
            if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
                return Double.NaN;
            }
            Block block = world.getBlockAt(x, y, z);
            if (block.isPassable()) {
                return Double.NaN;
            }
            double maxY = Double.NaN;
            for (BoundingBox box : block.getCollisionShape().getBoundingBoxes()) {
                if (Double.isNaN(maxY) || box.getMaxY() > maxY) {
                    maxY = box.getMaxY();
                }
            }
            return maxY;
        }
    }
}
