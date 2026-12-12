package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages client-side packet-only virtual seats (zero-hitbox TextDisplay vehicles)
 * so players can sit ~1.3 blocks in front of a machine and control it via A/D/Space/Shift.
 */
public class VirtualSeatManager {
    public static final double SEAT_FORWARD_DISTANCE = 0.6;
    // Minecraft 1.20.5+ / 1.21+ / 26.x: Player eye height (1.62) minus Player VEHICLE attachment (0.60) on 0-height TextDisplay = +1.02
    public static final double PLAYER_RIDING_EYE_HEIGHT = 1.02;
    public static final double SEAT_SPAWN_Y_OFFSET = -PLAYER_RIDING_EYE_HEIGHT;

    private static final AtomicInteger NEXT_SEAT_ENTITY_ID = new AtomicInteger(1_800_000_000);

    public record SeatSession(UUID playerId, UUID machineId, int seatEntityId) {
    }

    public record SeatResult(boolean seated, @Nullable SeatSession replacedSession) {
    }

    private final Map<UUID, SeatSession> byPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, SeatSession> byMachine = new ConcurrentHashMap<>();

    public synchronized SeatResult seat(Player player, VirtualScreen screen) {
        UUID playerId = player.getUniqueId();
        UUID machineId = screen.getMachineId();

        SeatSession existingMachineSeat = byMachine.get(machineId);
        if (existingMachineSeat != null) {
            if (existingMachineSeat.playerId().equals(playerId)) {
                return new SeatResult(true, null);
            }
            Player occupant = Bukkit.getPlayer(existingMachineSeat.playerId());
            if (occupant != null && occupant.isOnline()) {
                return new SeatResult(false, null);
            }
            removeSeatInternal(existingMachineSeat, false);
        }

        SeatSession existingPlayerSeat = byPlayer.get(playerId);
        if (existingPlayerSeat != null) {
            removeSeatInternal(existingPlayerSeat, true);
        }

        int seatEntityId = NEXT_SEAT_ENTITY_ID.incrementAndGet();
        UUID seatUuid = UUID.randomUUID();

        Vector3d pos = computeSeatPosition(screen);
        float yawToScreen = toFacingScreenYaw(screen.getFacing());

        WrapperPlayServerSpawnEntity spawn = new WrapperPlayServerSpawnEntity(
                seatEntityId,
                Optional.of(seatUuid),
                EntityTypes.TEXT_DISPLAY,
                pos,
                0f,
                yawToScreen,
                yawToScreen,
                0,
                Optional.empty()
        );
        WrapperPlayServerSetPassengers mount = new WrapperPlayServerSetPassengers(
                seatEntityId,
                new int[]{player.getEntityId()}
        );

        var pm = PacketEvents.getAPI().getPlayerManager();
        pm.sendPacket(player, spawn);
        pm.sendPacket(player, mount);

        SeatSession session = new SeatSession(playerId, machineId, seatEntityId);
        byPlayer.put(playerId, session);
        byMachine.put(machineId, session);
        return new SeatResult(true, existingPlayerSeat);
    }

    public synchronized @Nullable SeatSession unseatPlayer(UUID playerId, boolean sendPackets) {
        SeatSession session = byPlayer.get(playerId);
        if (session == null) {
            return null;
        }
        removeSeatInternal(session, sendPackets);
        return session;
    }

    public synchronized boolean unseatIfMatches(SeatSession expected, boolean sendPackets) {
        SeatSession current = byPlayer.get(expected.playerId());
        if (!expected.equals(current)) {
            return false;
        }
        removeSeatInternal(current, sendPackets);
        return true;
    }

    public synchronized @Nullable SeatSession unseatPlayerAtMachine(UUID playerId, UUID machineId, boolean sendPackets) {
        SeatSession current = byPlayer.get(playerId);
        if (current == null || !current.machineId().equals(machineId)) {
            return null;
        }
        removeSeatInternal(current, sendPackets);
        return current;
    }

    public synchronized @Nullable SeatSession unseatMachine(UUID machineId) {
        SeatSession session = byMachine.get(machineId);
        if (session == null) {
            return null;
        }
        removeSeatInternal(session, true);
        return session;
    }

    public synchronized void clearAll() {
        for (SeatSession session : byPlayer.values().toArray(SeatSession[]::new)) {
            removeSeatInternal(session, true);
        }
        byPlayer.clear();
        byMachine.clear();
    }

    public @Nullable SeatSession getSessionForPlayer(UUID playerId) {
        return byPlayer.get(playerId);
    }

    public @Nullable SeatSession getSessionForMachine(UUID machineId) {
        return byMachine.get(machineId);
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

    private void removeSeatInternal(SeatSession session, boolean sendPackets) {
        byPlayer.remove(session.playerId(), session);
        byMachine.remove(session.machineId(), session);
        if (!sendPackets) {
            return;
        }
        Player player = Bukkit.getPlayer(session.playerId());
        if (player != null && player.isOnline()) {
            var pm = PacketEvents.getAPI().getPlayerManager();
            pm.sendPacket(player, new WrapperPlayServerSetPassengers(session.seatEntityId(), new int[0]));
            pm.sendPacket(player, new WrapperPlayServerDestroyEntities(session.seatEntityId()));
        }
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
}
