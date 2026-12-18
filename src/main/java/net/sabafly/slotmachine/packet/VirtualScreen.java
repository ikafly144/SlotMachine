// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMapData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import net.kyori.adventure.text.Component;
import net.sabafly.slotmachine.slot.OverlayItem;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.OverlayMob;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongFunction;

public class VirtualScreen {
    private static final int MAP_SIZE = 128;
    private static final int MAP_PIXELS = MAP_SIZE * MAP_SIZE;

    // Visible ItemFrame map surface sits 7/16 (0.4375) from block center towards supporting wall.
    // Invisible ItemFrame has no wooden backing so the rendered map quad sits flush near 0.492.
    public static final double VISIBLE_FRAME_PLANE_OFFSET = 0.4375;
    public static final double INVISIBLE_FRAME_PLANE_OFFSET = 0.492;

    public record DirtyRect(int x, int y, int width, int height, byte[] data) {}

    private final UUID machineId;
    private final int entityId;
    private final UUID entityUuid;
    private final int mapId;
    private final AtomicBoolean released = new AtomicBoolean(false);
    private final String worldName;
    private final int x;
    private final int y;
    private final int z;
    private final BlockFace facing;
    private final boolean visible;
    private final boolean glowing;
    private final @Nullable VirtualTrayDisplay trayDisplay;
    private final VirtualOverlayDisplay overlayDisplay;

    private final Object viewerLock = new Object();
    private final Set<UUID> viewers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> staleViewers = ConcurrentHashMap.newKeySet();
    private volatile boolean destroyed = false;
    private final byte[] currentData = new byte[MAP_PIXELS];

    public VirtualScreen(
            UUID machineId,
            String worldName,
            int x,
            int y,
            int z,
            BlockFace facing,
            boolean visible,
            boolean glowing,
            LongFunction<Component> trayTextFormatter
    ) {
        this(machineId, worldName, x, y, z, facing, visible, glowing, trayTextFormatter, false);
    }

    public VirtualScreen(
            UUID machineId,
            String worldName,
            int x,
            int y,
            int z,
            BlockFace facing,
            boolean visible,
            boolean glowing,
            LongFunction<Component> trayTextFormatter,
            boolean compactTray
    ) {
        this(machineId, worldName, x, y, z, facing, visible, glowing, trayTextFormatter, compactTray, true);
    }

    public VirtualScreen(
            UUID machineId,
            String worldName,
            int x,
            int y,
            int z,
            BlockFace facing,
            boolean visible,
            boolean glowing,
            LongFunction<Component> trayTextFormatter,
            boolean compactTray,
            boolean showTray
    ) {
        this.machineId = machineId;
        this.entityId = VirtualIdAllocator.nextEntityId(worldName);
        this.entityUuid = UUID.randomUUID();
        this.mapId = VirtualIdAllocator.allocateMapId();
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.facing = facing;
        this.visible = visible;
        this.glowing = glowing;
        java.util.function.IntSupplier entityIdSupplier = () -> VirtualIdAllocator.nextEntityId(worldName);
        this.trayDisplay = showTray ? new VirtualTrayDisplay(x, y, z, facing, trayTextFormatter, compactTray, entityIdSupplier) : null;
        this.overlayDisplay = new VirtualOverlayDisplay(x, y, z, facing, visible, entityIdSupplier);
    }

    public UUID getMachineId() {
        return machineId;
    }

    public int getEntityId() {
        return entityId;
    }

    public int getMapId() {
        return mapId;
    }

    public void release() {
        if (released.compareAndSet(false, true)) {
            VirtualIdAllocator.releaseMapId(mapId);
        }
    }

    public String getWorldName() {
        return worldName;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getZ() {
        return z;
    }

    public int getChunkX() {
        return x >> 4;
    }

    public int getChunkZ() {
        return z >> 4;
    }

    public BlockFace getFacing() {
        return facing;
    }

    public boolean isVisible() {
        return visible;
    }

    public boolean isGlowing() {
        return glowing;
    }

    public boolean isDestroyed() {
        return destroyed;
    }

    public @Nullable Location getBukkitLocation() {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, x + 0.5, y + 0.5, z + 0.5);
    }

    public Set<UUID> getViewers() {
        return Collections.unmodifiableSet(viewers);
    }

    public boolean hasViewers() {
        return !viewers.isEmpty();
    }

    public boolean hasViewer(UUID playerUuid) {
        return viewers.contains(playerUuid);
    }

    public boolean hasStaleViewers() {
        return !staleViewers.isEmpty();
    }

    public void updateTray(long trayCoins) {
        synchronized (viewerLock) {
            if (destroyed) {
                return;
            }
            if (trayDisplay != null) {
                trayDisplay.updateTray(trayCoins, viewers);
            }
        }
    }

    public void updateOverlay(List<OverlayLine> lines, List<OverlayItem> items) {
        updateOverlay(lines, items, List.of());
    }

    public void updateOverlay(List<OverlayLine> lines, List<OverlayItem> items, List<OverlayMob> mobs) {
        synchronized (viewerLock) {
            if (destroyed) {
                return;
            }
            overlayDisplay.update(lines, items, mobs, viewers);
        }
    }

    /**
     * Computes the tightest changed bounding box between two 128x128 map buffers,
     * or returns {@code null} when both buffers are identical.
     */
    public static @Nullable DirtyRect computeDirtyRect(byte[] prev, byte[] next) {
        if (prev.length != MAP_PIXELS || next.length != MAP_PIXELS) {
            throw new IllegalArgumentException("Map buffers must be " + MAP_PIXELS + " bytes");
        }
        int minX = MAP_SIZE;
        int minY = MAP_SIZE;
        int maxX = -1;
        int maxY = -1;

        for (int py = 0; py < MAP_SIZE; py++) {
            int rowOffset = py * MAP_SIZE;
            for (int px = 0; px < MAP_SIZE; px++) {
                int idx = rowOffset + px;
                if (prev[idx] != next[idx]) {
                    if (px < minX) minX = px;
                    if (px > maxX) maxX = px;
                    if (py < minY) minY = py;
                    if (py > maxY) maxY = py;
                }
            }
        }

        if (maxX < minX) {
            return null;
        }

        int width = maxX - minX + 1;
        int height = maxY - minY + 1;
        byte[] subData;
        if (width == MAP_SIZE && height == MAP_SIZE) {
            subData = Arrays.copyOf(next, MAP_PIXELS);
        } else {
            subData = new byte[width * height];
            for (int row = 0; row < height; row++) {
                System.arraycopy(next, (minY + row) * MAP_SIZE + minX, subData, row * width, width);
            }
        }
        return new DirtyRect(minX, minY, width, height, subData);
    }

    public void updateBytes(byte[] newBytes) {
        updateBytes(newBytes, null);
    }

    /**
     * Updates the screen buffer and sends a minimal dirty-rect map packet to active recipients.
     * Viewers not in {@code activeRecipients} (when non-null) are skipped to save bandwidth and
     * marked stale so they receive a single full-frame sync once they look back at the screen.
     */
    public void updateBytes(byte[] newBytes, @Nullable Set<UUID> activeRecipients) {
        synchronized (viewerLock) {
            if (destroyed) {
                return;
            }
            DirtyRect dirty = computeDirtyRect(this.currentData, newBytes);
            if (dirty == null) {
                if (!staleViewers.isEmpty()) {
                    syncStaleViewersLocked(activeRecipients != null ? activeRecipients : viewers);
                }
                return;
            }

            System.arraycopy(newBytes, 0, this.currentData, 0, MAP_PIXELS);
            if (viewers.isEmpty()) {
                return;
            }

            WrapperPlayServerMapData[] dirtyPacket = new WrapperPlayServerMapData[1];
            WrapperPlayServerMapData[] fullPacket = new WrapperPlayServerMapData[1];

            for (UUID viewerId : viewers) {
                if (activeRecipients != null && !activeRecipients.contains(viewerId)) {
                    staleViewers.add(viewerId);
                    continue;
                }
                if (staleViewers.remove(viewerId)) {
                    sendFullFrameToViewer(viewerId, fullPacket);
                } else {
                    sendPartialFrameToViewer(viewerId, dirty, dirtyPacket);
                }
            }
        }
    }

    /**
     * Sends a one-shot full-frame sync to any previously throttled viewer that is now actively viewing.
     */
    public void syncStaleViewers(Set<UUID> activeRecipients) {
        if (destroyed || staleViewers.isEmpty() || activeRecipients.isEmpty()) {
            return;
        }
        synchronized (viewerLock) {
            if (destroyed || staleViewers.isEmpty()) {
                return;
            }
            syncStaleViewersLocked(activeRecipients);
        }
    }

    private void syncStaleViewersLocked(Set<UUID> activeRecipients) {
        WrapperPlayServerMapData[] fullPacket = new WrapperPlayServerMapData[1];
        for (UUID viewerId : activeRecipients) {
            if (!viewers.contains(viewerId) || !staleViewers.remove(viewerId)) {
                continue;
            }
            sendFullFrameToViewer(viewerId, fullPacket);
        }
    }

    protected void sendFullFrameToViewer(UUID viewerId, WrapperPlayServerMapData[] cachedPacket) {
        Player player = Bukkit.getPlayer(viewerId);
        if (player == null || !player.isOnline()) {
            return;
        }
        if (cachedPacket[0] == null) {
            cachedPacket[0] = createFullMapPacket(Arrays.copyOf(this.currentData, MAP_PIXELS));
        }
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, cachedPacket[0]);
    }

    protected void sendPartialFrameToViewer(UUID viewerId, DirtyRect dirty, WrapperPlayServerMapData[] cachedPacket) {
        Player player = Bukkit.getPlayer(viewerId);
        if (player == null || !player.isOnline()) {
            return;
        }
        if (cachedPacket[0] == null) {
            cachedPacket[0] = createPartialMapPacket(dirty);
        }
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, cachedPacket[0]);
    }

    protected byte[] snapshotCurrentDataForTest() {
        synchronized (viewerLock) {
            return Arrays.copyOf(this.currentData, MAP_PIXELS);
        }
    }

    protected void registerViewerForTest(UUID viewerId) {
        synchronized (viewerLock) {
            if (!destroyed) {
                viewers.add(viewerId);
                staleViewers.remove(viewerId);
            }
        }
    }

    public void spawnFor(Player player) {
        synchronized (viewerLock) {
            if (destroyed || !viewers.add(player.getUniqueId())) {
                return;
            }
            staleViewers.remove(player.getUniqueId());
            EntityType type = glowing ? EntityTypes.GLOW_ITEM_FRAME : EntityTypes.ITEM_FRAME;
            int orientationData = toItemFrameOrientationData(facing);
            float yaw = toYaw(facing);
            float pitch = toPitch(facing);

            Vector3d spawnPos = new Vector3d(x + 0.5, y + 0.5, z + 0.5);
            WrapperPlayServerSpawnEntity spawnPacket = new WrapperPlayServerSpawnEntity(
                    entityId,
                    Optional.of(entityUuid),
                    type,
                    spawnPos,
                    pitch,
                    yaw,
                    yaw,
                    orientationData,
                    Optional.empty()
            );

            ItemStack mapItem = ItemStack.builder()
                    .type(ItemTypes.FILLED_MAP)
                    .component(ComponentTypes.MAP_ID, mapId)
                    .build();

            List<EntityData<?>> metadata = new ArrayList<>();
            if (!visible) {
                metadata.add(new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0x20));
            }
            int itemDataIndex = PacketEvents.getAPI().getServerManager().getVersion()
                    .isNewerThanOrEquals(ServerVersion.V_1_21_6) ? 9 : 8;
            metadata.add(new EntityData<>(itemDataIndex, EntityDataTypes.ITEMSTACK, mapItem));

            WrapperPlayServerEntityMetadata metaPacket = new WrapperPlayServerEntityMetadata(entityId, metadata);
            WrapperPlayServerMapData mapPacket = createFullMapPacket(Arrays.copyOf(this.currentData, MAP_PIXELS));

            var pm = PacketEvents.getAPI().getPlayerManager();
            pm.sendPacket(player, spawnPacket);
            pm.sendPacket(player, metaPacket);
            pm.sendPacket(player, mapPacket);
            if (trayDisplay != null) {
                trayDisplay.spawnFor(player);
            }
            overlayDisplay.spawnFor(player);
        }
    }

    public void destroyFor(Player player) {
        synchronized (viewerLock) {
            staleViewers.remove(player.getUniqueId());
            if (!viewers.remove(player.getUniqueId())) {
                return;
            }
            WrapperPlayServerDestroyEntities destroyPacket = new WrapperPlayServerDestroyEntities(entityId);
            PacketEvents.getAPI().getPlayerManager().sendPacket(player, destroyPacket);
            if (trayDisplay != null) {
                trayDisplay.destroyFor(player);
            }
            overlayDisplay.destroyFor(player);
        }
    }

    public void destroyForAll() {
        synchronized (viewerLock) {
            this.destroyed = true;
            Set<UUID> snapshot = Set.copyOf(viewers);
            staleViewers.clear();
            WrapperPlayServerDestroyEntities destroyPacket = new WrapperPlayServerDestroyEntities(entityId);
            for (UUID viewerId : snapshot) {
                viewers.remove(viewerId);
                Player player = Bukkit.getPlayer(viewerId);
                if (player != null && player.isOnline()) {
                    PacketEvents.getAPI().getPlayerManager().sendPacket(player, destroyPacket);
                }
            }
            if (trayDisplay != null) {
                trayDisplay.destroyForAll(snapshot);
            }
            overlayDisplay.destroyForAll(snapshot);
        }
    }

    public void removeViewerSilently(UUID playerUuid) {
        viewers.remove(playerUuid);
        staleViewers.remove(playerUuid);
    }

    /**
     * Raycasts player's eye ray against the actual rendered map surface plane and returns 0..127 pixel coordinates.
     */
    public @Nullable int[] raycastPixel(Location eyeLocation, Vector rayDir) {
        return raycastPixel(eyeLocation.getX(), eyeLocation.getY(), eyeLocation.getZ(),
                rayDir.getX(), rayDir.getY(), rayDir.getZ());
    }

    public @Nullable int[] raycastPixel(
            double eyeX, double eyeY, double eyeZ,
            double dirX, double dirY, double dirZ
    ) {
        if ((dirX * dirX + dirY * dirY + dirZ * dirZ) == 0.0) return null;

        double nx = facing.getModX();
        double ny = facing.getModY();
        double nz = facing.getModZ();

        double planeOffset = visible ? VISIBLE_FRAME_PLANE_OFFSET : INVISIBLE_FRAME_PLANE_OFFSET;
        double planeCenterX = (x + 0.5) - nx * planeOffset;
        double planeCenterY = (y + 0.5) - ny * planeOffset;
        double planeCenterZ = (z + 0.5) - nz * planeOffset;

        double denom = dirX * nx + dirY * ny + dirZ * nz;
        if (Math.abs(denom) < 1e-6) {
            return null;
        }

        double diffX = planeCenterX - eyeX;
        double diffY = planeCenterY - eyeY;
        double diffZ = planeCenterZ - eyeZ;
        double t = (diffX * nx + diffY * ny + diffZ * nz) / denom;
        if (t < 0 || t > 8.0) {
            return null;
        }

        double hitX = eyeX + dirX * t;
        double hitY = eyeY + dirY * t;
        double hitZ = eyeZ + dirZ * t;

        double relX = hitX - (x + 0.5);
        double relY = hitY - (y + 0.5);
        double relZ = hitZ - (z + 0.5);

        double u;
        double v = 0.5 - relY; // top = 0, bottom = 1

        switch (facing) {
            case NORTH -> u = 0.5 - relX;
            case SOUTH -> u = 0.5 + relX;
            case WEST -> u = 0.5 + relZ;
            case EAST -> u = 0.5 - relZ;
            default -> {
                return null;
            }
        }

        if (u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0) {
            return null;
        }

        int px = Math.clamp((int) (u * 128.0), 0, 127);
        int py = Math.clamp((int) (v * 128.0), 0, 127);
        return new int[]{px, py};
    }

    private WrapperPlayServerMapData createFullMapPacket(byte[] data) {
        return new WrapperPlayServerMapData(
                mapId,
                (byte) 0,
                true,
                false,
                Collections.emptyList(),
                MAP_SIZE,
                MAP_SIZE,
                0,
                0,
                data
        );
    }

    private WrapperPlayServerMapData createPartialMapPacket(DirtyRect dirty) {
        return new WrapperPlayServerMapData(
                mapId,
                (byte) 0,
                true,
                false,
                Collections.emptyList(),
                dirty.width(),
                dirty.height(),
                dirty.x(),
                dirty.y(),
                dirty.data()
        );
    }

    private static int toItemFrameOrientationData(BlockFace face) {
        return switch (face) {
            case DOWN -> 0;
            case UP -> 1;
            case NORTH -> 2;
            case SOUTH -> 3;
            case WEST -> 4;
            case EAST -> 5;
            default -> 2;
        };
    }

    private static float toYaw(BlockFace face) {
        return switch (face) {
            case SOUTH -> 0f;
            case WEST -> 90f;
            case NORTH -> 180f;
            case EAST -> -90f;
            default -> 0f;
        };
    }

    private static float toPitch(BlockFace face) {
        return switch (face) {
            case UP -> -90f;
            case DOWN -> 90f;
            default -> 0f;
        };
    }
}
