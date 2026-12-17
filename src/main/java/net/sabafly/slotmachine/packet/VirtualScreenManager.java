// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerInput;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public class VirtualScreenManager extends PacketListenerAbstract {
    public static final double MAX_VIEW_DIST_SQUARED = 48.0 * 48.0;
    // cos(65°) ≈ 0.4226: covers a ~130° forward cone so screens visible on widescreen monitors stay at 20 FPS
    // while machines behind the player stay in eco mode and skip map packets.
    public static final double VIEW_FOV_COS_THRESHOLD = 0.42;
    private static final double CLOSE_RANGE_SQUARED = 1.5 * 1.5;

    public record PlayerPose(
            UUID playerId,
            String worldName,
            double eyeX,
            double eyeY,
            double eyeZ,
            double lookX,
            double lookY,
            double lookZ
    ) {}

    @FunctionalInterface
    public interface ScreenClickHandler {
        void onClick(Player player, VirtualScreen screen, int px, int py, boolean isAttack);
    }

    @FunctionalInterface
    public interface SeatInputHandler {
        void onSeatInput(Player player, UUID machineId, boolean forward, boolean backward, boolean left, boolean right, boolean jump, boolean shift);
    }

    private record ClickKey(UUID playerId, boolean isAttack) {}

    private final Plugin plugin;
    private final ScreenClickHandler clickHandler;
    private final VirtualSeatManager seatManager;
    private final Function<UUID, @Nullable Player> playerLookup;
    private volatile @Nullable SeatInputHandler seatInputHandler;

    private final Map<UUID, VirtualScreen> byMachineId = new ConcurrentHashMap<>();
    private final Map<UUID, VirtualScreen> byTopMachineId = new ConcurrentHashMap<>();
    private final Map<Integer, VirtualScreen> byEntityId = new ConcurrentHashMap<>();
    private final Map<ClickKey, Long> lastClickTimeMs = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerPose> playerPoses = new ConcurrentHashMap<>();
    private final Map<String, Map<UUID, PlayerPose>> posesByWorld = new ConcurrentHashMap<>();

    public VirtualScreenManager(Plugin plugin, ScreenClickHandler clickHandler) {
        this(plugin, clickHandler, new VirtualSeatManager(plugin), Bukkit::getPlayer);
    }

    VirtualScreenManager(Plugin plugin, ScreenClickHandler clickHandler, VirtualSeatManager seatManager) {
        this(plugin, clickHandler, seatManager, Bukkit::getPlayer);
    }

    VirtualScreenManager(
            Plugin plugin,
            ScreenClickHandler clickHandler,
            VirtualSeatManager seatManager,
            Function<UUID, @Nullable Player> playerLookup
    ) {
        super(PacketListenerPriority.NORMAL);
        this.plugin = plugin;
        this.clickHandler = clickHandler;
        this.seatManager = seatManager;
        this.playerLookup = playerLookup != null ? playerLookup : Bukkit::getPlayer;
    }

    public void setSeatInputHandler(@Nullable SeatInputHandler seatInputHandler) {
        this.seatInputHandler = seatInputHandler;
    }

    public VirtualSeatManager getSeatManager() {
        return seatManager;
    }

    public void register() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }

    public void unregister() {
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
        seatManager.clearAll();
        for (VirtualScreen screen : byMachineId.values()) {
            screen.destroyForAll();
            screen.release();
        }
        for (VirtualScreen top : byTopMachineId.values()) {
            top.destroyForAll();
            top.release();
        }
        byMachineId.clear();
        byTopMachineId.clear();
        byEntityId.clear();
        lastClickTimeMs.clear();
        clearPlayerPoses();
    }

    public void addScreen(VirtualScreen screen) {
        VirtualScreen previous = byMachineId.put(screen.getMachineId(), screen);
        if (previous != null && previous != screen) {
            byEntityId.remove(previous.getEntityId());
            previous.destroyForAll();
            previous.release();
        }
        byEntityId.put(screen.getEntityId(), screen);
    }

    public void addTopScreen(VirtualScreen topScreen) {
        VirtualScreen previous = byTopMachineId.put(topScreen.getMachineId(), topScreen);
        if (previous != null && previous != topScreen) {
            byEntityId.remove(previous.getEntityId());
            previous.destroyForAll();
            previous.release();
        }
        byEntityId.put(topScreen.getEntityId(), topScreen);
    }

    public void removeTopScreen(UUID machineId) {
        VirtualScreen removed = byTopMachineId.remove(machineId);
        if (removed != null) {
            byEntityId.remove(removed.getEntityId());
            removed.destroyForAll();
            removed.release();
        }
    }

    public void removeScreen(UUID machineId) {
        seatManager.unseatMachine(machineId);
        removeTopScreen(machineId);
        VirtualScreen removed = byMachineId.remove(machineId);
        if (removed != null) {
            byEntityId.remove(removed.getEntityId());
            removed.destroyForAll();
            removed.release();
        }
    }

    public VirtualScreen getScreen(UUID machineId) {
        return byMachineId.get(machineId);
    }

    public void handlePlayerQuit(UUID playerUuid) {
        removePlayerPose(playerUuid);
        lastClickTimeMs.remove(new ClickKey(playerUuid, true));
        lastClickTimeMs.remove(new ClickKey(playerUuid, false));
        seatManager.removeViewerSilently(playerUuid);
        VirtualSeatManager.SeatSession removedSeat = seatManager.unseatPlayer(playerUuid, false);
        if (removedSeat != null && seatInputHandler != null) {
            Player p = playerLookup.apply(playerUuid);
            if (p != null) {
                seatInputHandler.onSeatInput(p, removedSeat.machineId(), false, false, false, false, false, true);
            }
        }
        for (VirtualScreen screen : byMachineId.values()) {
            screen.removeViewerSilently(playerUuid);
        }
        for (VirtualScreen top : byTopMachineId.values()) {
            top.removeViewerSilently(playerUuid);
        }
    }

    public void handlePlayerDisplaced(Player player) {
        VirtualSeatManager.SeatSession removedSeat = seatManager.unseatPlayer(player.getUniqueId(), true, false);
        if (removedSeat != null && seatInputHandler != null) {
            seatInputHandler.onSeatInput(player, removedSeat.machineId(), false, false, false, false, false, true);
        }
    }

    void putPlayerPose(PlayerPose pose) {
        UUID id = pose.playerId();
        playerPoses.compute(id, (k, previous) -> {
            if (previous != null && !previous.worldName().equals(pose.worldName())) {
                Map<UUID, PlayerPose> prevWorldMap = posesByWorld.get(previous.worldName());
                if (prevWorldMap != null) {
                    prevWorldMap.remove(id);
                }
            }
            posesByWorld.computeIfAbsent(pose.worldName(), ignored -> new ConcurrentHashMap<>()).put(id, pose);
            return pose;
        });
    }

    void removePlayerPose(UUID playerId) {
        playerPoses.computeIfPresent(playerId, (k, previous) -> {
            Map<UUID, PlayerPose> prevWorldMap = posesByWorld.get(previous.worldName());
            if (prevWorldMap != null) {
                prevWorldMap.remove(playerId);
            }
            return null;
        });
    }

    private void clearPlayerPoses() {
        playerPoses.clear();
        posesByWorld.clear();
    }

    /**
     * Samples every online player's eye location and look direction once on their Folia entity scheduler.
     * Calling this every few ticks reduces entity-thread scheduling from O(machines * players * 20Hz)
     * down to O(players * 4Hz).
     */
    public void refreshPlayerPoses() {
        var online = Bukkit.getOnlinePlayers();
        if (online.isEmpty()) {
            if (!playerPoses.isEmpty() || !posesByWorld.isEmpty()) {
                clearPlayerPoses();
            }
            return;
        }
        Set<UUID> onlineIds = new HashSet<>(online.size() * 2);
        for (Player player : online) {
            UUID id = player.getUniqueId();
            onlineIds.add(id);
            player.getScheduler().run(plugin, task -> {
                if (!player.isOnline()) {
                    removePlayerPose(id);
                    return;
                }
                Location eye = player.getEyeLocation();
                if (eye.getWorld() == null) {
                    removePlayerPose(id);
                    return;
                }
                Vector dir = eye.getDirection();
                double len = dir.length();
                if (len > 1e-6) {
                    putPlayerPose(new PlayerPose(
                            id,
                            eye.getWorld().getName(),
                            eye.getX(),
                            eye.getY(),
                            eye.getZ(),
                            dir.getX() / len,
                            dir.getY() / len,
                            dir.getZ() / len
                    ));
                }
            }, () -> removePlayerPose(id));
        }
        for (UUID id : playerPoses.keySet()) {
            if (!onlineIds.contains(id)) {
                removePlayerPose(id);
            }
        }
    }

    /**
     * Updates spawn/destroy viewer state for a screen using the cached {@link PlayerPose} map
     * without scheduling per-machine Bukkit tasks.
     */
    public void updateViewersForScreen(VirtualScreen screen) {
        updateViewersForScreen(screen, true);
    }

    public void updateViewersForScreen(VirtualScreen screen, boolean syncSeat) {
        if (screen.isDestroyed()) return;

        String worldName = screen.getWorldName();
        UUID machineId = screen.getMachineId();
        double sx = screen.getX() + 0.5;
        double sy = screen.getY() + 0.5;
        double sz = screen.getZ() + 0.5;
        boolean hasActiveSeat = syncSeat && seatManager.hasActiveSeat(machineId);

        Map<UUID, PlayerPose> worldPoses = posesByWorld.get(worldName);
        if (worldPoses != null && !worldPoses.isEmpty()) {
            for (PlayerPose pose : worldPoses.values()) {
                if (screen.isDestroyed()) return;
                UUID playerId = pose.playerId();
                double dx = sx - pose.eyeX();
                double dy = sy - pose.eyeY();
                double dz = sz - pose.eyeZ();
                boolean inRange = (dx * dx + dy * dy + dz * dz) <= MAX_VIEW_DIST_SQUARED;
                boolean isViewer = screen.hasViewer(playerId);

                if (inRange) {
                    if (!isViewer || hasActiveSeat) {
                        Player player = playerLookup.apply(playerId);
                        if (player != null && player.isOnline()) {
                            if (!isViewer) {
                                screen.spawnFor(player);
                            }
                            if (hasActiveSeat) {
                                seatManager.syncSeatForViewer(machineId, player, true);
                            }
                        }
                    }
                } else if (isViewer) {
                    Player player = playerLookup.apply(playerId);
                    if (player != null && player.isOnline()) {
                        screen.destroyFor(player);
                        if (hasActiveSeat) {
                            seatManager.syncSeatForViewer(machineId, player, false);
                        }
                    } else {
                        screen.removeViewerSilently(playerId);
                        if (syncSeat) {
                            seatManager.removeViewerSilently(playerId);
                        }
                    }
                }
            }
        }

        for (UUID viewerId : screen.getViewers()) {
            if (screen.isDestroyed()) return;
            PlayerPose pose = playerPoses.get(viewerId);
            if (pose == null) {
                Player p = playerLookup.apply(viewerId);
                if (p == null || !p.isOnline()) {
                    screen.removeViewerSilently(viewerId);
                    seatManager.removeViewerSilently(viewerId);
                }
            } else if (!worldName.equals(pose.worldName())) {
                Player player = playerLookup.apply(viewerId);
                if (player != null && player.isOnline()) {
                    screen.destroyFor(player);
                    if (syncSeat) {
                        seatManager.syncSeatForViewer(machineId, player, false);
                    }
                } else {
                    screen.removeViewerSilently(viewerId);
                    if (syncSeat) {
                        seatManager.removeViewerSilently(viewerId);
                    }
                }
                if (syncSeat) {
                    unseatCrossWorldPlayer(viewerId, machineId, player);
                }
            }
        }

        if (syncSeat) {
            VirtualSeatManager.SeatSession seatSession = seatManager.getSessionForMachine(machineId);
            if (seatSession != null) {
                PlayerPose seatedPose = playerPoses.get(seatSession.playerId());
                if (seatedPose != null && !worldName.equals(seatedPose.worldName())) {
                    unseatCrossWorldPlayer(seatSession.playerId(), machineId, null);
                }
            }
        }
    }

    private void unseatCrossWorldPlayer(UUID playerId, UUID machineId, @Nullable Player resolvedPlayer) {
        VirtualSeatManager.SeatSession removedSeat = seatManager.unseatPlayerAtMachine(
                playerId, machineId, false
        );
        SeatInputHandler handler = seatInputHandler;
        if (removedSeat != null && handler != null) {
            Player player = resolvedPlayer != null ? resolvedPlayer : playerLookup.apply(playerId);
            if (player != null && player.isOnline()) {
                player.getScheduler().run(plugin, task -> {
                    if (player.isOnline()) {
                        handler.onSeatInput(player, removedSeat.machineId(), false, false, false, false, false, true);
                    }
                }, null);
            }
        }
    }

    /**
     * Pure geometric visibility check: returns {@code true} when the player is in the same world,
     * within view distance, on the front side of the screen, and facing within the forward FOV cone.
     */
    public static boolean isPoseViewingScreen(PlayerPose pose, VirtualScreen screen) {
        if (!screen.getWorldName().equals(pose.worldName())) {
            return false;
        }
        double dx = (screen.getX() + 0.5) - pose.eyeX();
        double dy = (screen.getY() + 0.5) - pose.eyeY();
        double dz = (screen.getZ() + 0.5) - pose.eyeZ();
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > MAX_VIEW_DIST_SQUARED) {
            return false;
        }
        if (distSq <= CLOSE_RANGE_SQUARED) {
            return true;
        }

        // Front-face check against the actual rendered map plane (applying visible/invisible frame offset)
        BlockFace facing = screen.getFacing();
        double nx = facing.getModX();
        double ny = facing.getModY();
        double nz = facing.getModZ();
        double planeOffset = screen.isVisible()
                ? VirtualScreen.VISIBLE_FRAME_PLANE_OFFSET
                : VirtualScreen.INVISIBLE_FRAME_PLANE_OFFSET;
        double planeCenterX = (screen.getX() + 0.5) - nx * planeOffset;
        double planeCenterY = (screen.getY() + 0.5) - ny * planeOffset;
        double planeCenterZ = (screen.getZ() + 0.5) - nz * planeOffset;
        double frontDot = (pose.eyeX() - planeCenterX) * nx
                + (pose.eyeY() - planeCenterY) * ny
                + (pose.eyeZ() - planeCenterZ) * nz;
        if (frontDot < -0.35) {
            return false;
        }

        double dist = Math.sqrt(distSq);
        double viewDot = (dx * pose.lookX() + dy * pose.lookY() + dz * pose.lookZ()) / dist;
        return viewDot >= VIEW_FOV_COS_THRESHOLD;
    }

    /**
     * Returns the subset of viewers actively looking at the screen (plus any seated player).
     */
    public Set<UUID> getViewingPlayers(VirtualScreen screen, @Nullable UUID seatedPlayerId) {
        Set<UUID> viewers = screen.getViewers();
        if (viewers.isEmpty() && seatedPlayerId == null) {
            return Collections.emptySet();
        }
        Set<UUID> viewing = null;
        if (seatedPlayerId != null) {
            viewing = new HashSet<>();
            viewing.add(seatedPlayerId);
        }
        for (UUID viewerId : viewers) {
            if (viewerId.equals(seatedPlayerId)) {
                continue;
            }
            PlayerPose pose = playerPoses.get(viewerId);
            if (pose == null || isPoseViewingScreen(pose, screen)) {
                if (viewing == null) {
                    viewing = new HashSet<>();
                }
                viewing.add(viewerId);
            }
        }
        return viewing != null ? viewing : Collections.emptySet();
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_INPUT) {
            handlePlayerInputPacket(event);
            return;
        }
        if (event.getPacketType() != PacketType.Play.Client.INTERACT_ENTITY) {
            return;
        }
        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
        VirtualScreen screen = byEntityId.get(packet.getEntityId());
        if (screen == null || screen.isDestroyed()) {
            return;
        }

        event.setCancelled(true);

        var action = packet.getAction();
        boolean isAttack = action == WrapperPlayClientInteractEntity.InteractAction.ATTACK;
        if (!isAttack && packet.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        Object playerObj = event.getPlayer();
        if (!(playerObj instanceof Player player)) {
            return;
        }

        long now = System.currentTimeMillis();
        ClickKey clickKey = new ClickKey(player.getUniqueId(), isAttack);
        Long prev = lastClickTimeMs.get(clickKey);
        if (prev != null && (now - prev) < 150L) {
            return;
        }
        lastClickTimeMs.put(clickKey, now);

        player.getScheduler().run(plugin, task -> {
            if (screen.isDestroyed()) return;
            Location eye = player.getEyeLocation();
            if (eye.getWorld() == null || !eye.getWorld().getName().equals(screen.getWorldName())) {
                return;
            }
            Vector dir = eye.getDirection();
            int[] pixel;
            VirtualSeatManager.SeatSession seatSession = seatManager.getSessionForPlayer(player.getUniqueId());
            if (seatSession != null) {
                VirtualScreen seatScreen = byMachineId.get(seatSession.machineId());
                if (seatScreen != null && !seatScreen.isDestroyed()) {
                    Vector3d seatEye = VirtualSeatManager.computeSeatEyePosition(seatScreen);
                    pixel = screen.raycastPixel(
                            seatEye.x, seatEye.y, seatEye.z,
                            dir.getX(), dir.getY(), dir.getZ()
                    );
                } else {
                    pixel = screen.raycastPixel(eye, dir);
                }
            } else {
                pixel = screen.raycastPixel(eye, dir);
            }
            if (pixel != null) {
                clickHandler.onClick(player, screen, pixel[0], pixel[1], isAttack);
            }
        }, null);
    }

    private void handlePlayerInputPacket(PacketReceiveEvent event) {
        Object playerObj = event.getPlayer();
        if (!(playerObj instanceof Player player)) {
            return;
        }
        VirtualSeatManager.SeatSession session = seatManager.getSessionForPlayer(player.getUniqueId());
        if (session == null) {
            return;
        }
        WrapperPlayClientPlayerInput input = new WrapperPlayClientPlayerInput(event);
        boolean forward = input.isForward();
        boolean backward = input.isBackward();
        boolean left = input.isLeft();
        boolean right = input.isRight();
        boolean jump = input.isJump();
        boolean shift = input.isShift();

        SeatInputHandler handler = this.seatInputHandler;
        player.getScheduler().run(plugin, task -> {
            if (shift) {
                if (!seatManager.unseatIfMatches(session, true)) {
                    return;
                }
                if (handler != null) {
                    handler.onSeatInput(player, session.machineId(), false, false, false, false, false, true);
                }
                return;
            }
            if (!session.equals(seatManager.getSessionForPlayer(player.getUniqueId()))) {
                return;
            }
            if (handler != null) {
                handler.onSeatInput(player, session.machineId(), forward, backward, left, right, jump, false);
            }
        }, null);
    }
}
