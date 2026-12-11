package net.sabafly.slotmachine.infrastructure.packet;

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
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongFunction;

public class VirtualScreen {
    private static final AtomicInteger NEXT_ENTITY_ID = new AtomicInteger(1_500_000_000);
    private static final AtomicInteger NEXT_MAP_ID = new AtomicInteger(500_000);

    private final UUID machineId;
    private final int entityId;
    private final UUID entityUuid;
    private final int mapId;
    private final String worldName;
    private final int x;
    private final int y;
    private final int z;
    private final BlockFace facing;
    private final boolean visible;
    private final boolean glowing;
    private final VirtualTrayDisplay trayDisplay;

    private final Object viewerLock = new Object();
    private final Set<UUID> viewers = ConcurrentHashMap.newKeySet();
    private volatile boolean destroyed = false;
    private volatile byte[] currentData = new byte[128 * 128];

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
        this.machineId = machineId;
        this.entityId = NEXT_ENTITY_ID.incrementAndGet();
        this.entityUuid = UUID.randomUUID();
        this.mapId = NEXT_MAP_ID.incrementAndGet();
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.facing = facing;
        this.visible = visible;
        this.glowing = glowing;
        this.trayDisplay = new VirtualTrayDisplay(x, y, z, facing, trayTextFormatter);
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

    public void updateTray(long trayCoins) {
        synchronized (viewerLock) {
            if (destroyed) {
                return;
            }
            trayDisplay.updateTray(trayCoins, viewers);
        }
    }

    public void updateBytes(byte[] newBytes) {
        if (destroyed || Arrays.equals(this.currentData, newBytes)) {
            return;
        }
        this.currentData = Arrays.copyOf(newBytes, newBytes.length);
        WrapperPlayServerMapData mapPacket = createMapPacket(this.currentData);
        for (UUID viewerId : viewers) {
            Player player = Bukkit.getPlayer(viewerId);
            if (player != null && player.isOnline()) {
                PacketEvents.getAPI().getPlayerManager().sendPacket(player, mapPacket);
            }
        }
    }

    public void spawnFor(Player player) {
        synchronized (viewerLock) {
            if (destroyed || !viewers.add(player.getUniqueId())) {
                return;
            }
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
            WrapperPlayServerMapData mapPacket = createMapPacket(this.currentData);

            var pm = PacketEvents.getAPI().getPlayerManager();
            pm.sendPacket(player, spawnPacket);
            pm.sendPacket(player, metaPacket);
            pm.sendPacket(player, mapPacket);
            trayDisplay.spawnFor(player);
        }
    }

    public void destroyFor(Player player) {
        synchronized (viewerLock) {
            if (!viewers.remove(player.getUniqueId())) {
                return;
            }
            WrapperPlayServerDestroyEntities destroyPacket = new WrapperPlayServerDestroyEntities(entityId);
            PacketEvents.getAPI().getPlayerManager().sendPacket(player, destroyPacket);
            trayDisplay.destroyFor(player);
        }
    }

    public void destroyForAll() {
        synchronized (viewerLock) {
            this.destroyed = true;
            Set<UUID> snapshot = Set.copyOf(viewers);
            WrapperPlayServerDestroyEntities destroyPacket = new WrapperPlayServerDestroyEntities(entityId);
            for (UUID viewerId : snapshot) {
                viewers.remove(viewerId);
                Player player = Bukkit.getPlayer(viewerId);
                if (player != null && player.isOnline()) {
                    PacketEvents.getAPI().getPlayerManager().sendPacket(player, destroyPacket);
                }
            }
            trayDisplay.destroyForAll(snapshot);
        }
    }

    public void removeViewerSilently(UUID playerUuid) {
        viewers.remove(playerUuid);
    }

    /**
     * Raycasts player's eye ray against the virtual ItemFrame plane and returns 0..127 pixel coordinates.
     */
    public @Nullable int[] raycastPixel(Location eyeLocation, Vector rayDir) {
        if (rayDir.lengthSquared() == 0) return null;

        // ItemFrame surface sits 1/32 block in front of the supporting block face, i.e. 15/32 from center towards facing
        // Supporting block center is (x + 0.5, y + 0.5, z + 0.5) - facing * 1.0
        // Standard ItemFrame plane is at block center - facing * 0.4375 (7/16 from center towards the wall)
        double nx = facing.getModX();
        double ny = facing.getModY();
        double nz = facing.getModZ();

        double planeCenterX = (x + 0.5) - nx * 0.4375;
        double planeCenterY = (y + 0.5) - ny * 0.4375;
        double planeCenterZ = (z + 0.5) - nz * 0.4375;

        double denom = rayDir.getX() * nx + rayDir.getY() * ny + rayDir.getZ() * nz;
        if (Math.abs(denom) < 1e-6) {
            return null;
        }

        double diffX = planeCenterX - eyeLocation.getX();
        double diffY = planeCenterY - eyeLocation.getY();
        double diffZ = planeCenterZ - eyeLocation.getZ();
        double t = (diffX * nx + diffY * ny + diffZ * nz) / denom;
        if (t < 0 || t > 8.0) {
            return null;
        }

        double hitX = eyeLocation.getX() + rayDir.getX() * t;
        double hitY = eyeLocation.getY() + rayDir.getY() * t;
        double hitZ = eyeLocation.getZ() + rayDir.getZ() * t;

        double relX = hitX - (x + 0.5);
        double relY = hitY - (y + 0.5);
        double relZ = hitZ - (z + 0.5);

        // Map local (u, v) in [-0.5, 0.5]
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

    private WrapperPlayServerMapData createMapPacket(byte[] data) {
        return new WrapperPlayServerMapData(
                mapId,
                (byte) 0,
                true,
                false,
                Collections.emptyList(),
                128,
                128,
                0,
                0,
                data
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
