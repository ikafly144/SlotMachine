package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import net.sabafly.slotmachine.slot.OverlayLine;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Packet-based TextDisplay overlay manager for floating machine HUD, banners, and staging callouts.
 * Sends metadata updates only when an overlay line's text or style actually changes.
 */
public class VirtualOverlayDisplay {
    private static final AtomicInteger NEXT_OVERLAY_ENTITY_ID = new AtomicInteger(1_700_000_000);

    private static final class Entry {
        final int entityId;
        final UUID uuid;
        OverlayLine lastLine;

        Entry(int entityId, UUID uuid, OverlayLine lastLine) {
            this.entityId = entityId;
            this.uuid = uuid;
            this.lastLine = lastLine;
        }
    }

    private final int x;
    private final int y;
    private final int z;
    private final BlockFace facing;
    private final boolean visibleFrame;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public VirtualOverlayDisplay(int x, int y, int z, BlockFace facing, boolean visibleFrame) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.facing = facing;
        this.visibleFrame = visibleFrame;
    }

    public Vector3d computePosition(double rightOffset, double upOffset, double forwardOffset) {
        double nx = facing.getModX();
        double nz = facing.getModZ();
        double rx = nz;
        double rz = -nx;

        double baseOffset = visibleFrame ? 0.4375 : 0.492;
        double planeCenterX = (x + 0.5) - nx * baseOffset;
        double planeCenterY = y + 0.5;
        double planeCenterZ = (z + 0.5) - nz * baseOffset;

        return new Vector3d(
                planeCenterX + rx * rightOffset + nx * forwardOffset,
                planeCenterY + upOffset,
                planeCenterZ + rz * rightOffset + nz * forwardOffset
        );
    }

    public synchronized void update(List<OverlayLine> lines, Collection<UUID> viewers) {
        if (lines == null) {
            lines = List.of();
        }
        Map<String, OverlayLine> incoming = new LinkedHashMap<>();
        for (OverlayLine line : lines) {
            if (line != null && line.text() != null) {
                incoming.put(line.id(), line);
            }
        }

        List<Player> onlineViewers = resolveOnlineViewers(viewers);
        var pm = onlineViewers.isEmpty() ? null : PacketEvents.getAPI().getPlayerManager();

        // Remove disappeared lines
        List<Integer> toDestroy = new ArrayList<>();
        Iterator<Map.Entry<String, Entry>> it = entries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Entry> e = it.next();
            if (!incoming.containsKey(e.getKey())) {
                toDestroy.add(e.getValue().entityId);
                it.remove();
            }
        }
        if (!toDestroy.isEmpty() && pm != null) {
            int[] ids = toDestroy.stream().mapToInt(Integer::intValue).toArray();
            WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
            for (Player player : onlineViewers) {
                pm.sendPacket(player, destroy);
            }
        }

        // Spawn new or update changed lines
        for (OverlayLine line : incoming.values()) {
            Entry existing = entries.get(line.id());
            if (existing == null) {
                Entry created = new Entry(NEXT_OVERLAY_ENTITY_ID.incrementAndGet(), UUID.randomUUID(), line);
                entries.put(line.id(), created);
                if (pm != null) {
                    WrapperPlayServerSpawnEntity spawn = buildSpawnPacket(created.entityId, created.uuid, line);
                    WrapperPlayServerEntityMetadata meta = buildMetaPacket(created.entityId, line);
                    for (Player player : onlineViewers) {
                        pm.sendPacket(player, spawn);
                        pm.sendPacket(player, meta);
                    }
                }
            } else if (!existing.lastLine.equals(line)) {
                boolean moved = existing.lastLine.rightOffset() != line.rightOffset()
                        || existing.lastLine.upOffset() != line.upOffset()
                        || existing.lastLine.forwardOffset() != line.forwardOffset();
                existing.lastLine = line;
                if (pm != null) {
                    if (moved) {
                        WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(existing.entityId);
                        WrapperPlayServerSpawnEntity spawn = buildSpawnPacket(existing.entityId, existing.uuid, line);
                        WrapperPlayServerEntityMetadata meta = buildMetaPacket(existing.entityId, line);
                        for (Player player : onlineViewers) {
                            pm.sendPacket(player, destroy);
                            pm.sendPacket(player, spawn);
                            pm.sendPacket(player, meta);
                        }
                    } else {
                        WrapperPlayServerEntityMetadata meta = buildMetaPacket(existing.entityId, line);
                        for (Player player : onlineViewers) {
                            pm.sendPacket(player, meta);
                        }
                    }
                }
            }
        }
    }

    public synchronized void spawnFor(Player player) {
        if (entries.isEmpty()) {
            return;
        }
        var pm = PacketEvents.getAPI().getPlayerManager();
        for (Entry e : entries.values()) {
            pm.sendPacket(player, buildSpawnPacket(e.entityId, e.uuid, e.lastLine));
            pm.sendPacket(player, buildMetaPacket(e.entityId, e.lastLine));
        }
    }

    public synchronized void destroyFor(Player player) {
        if (entries.isEmpty()) {
            return;
        }
        int[] ids = entries.values().stream().mapToInt(e -> e.entityId).toArray();
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerDestroyEntities(ids));
    }

    public synchronized void destroyForAll(Collection<UUID> viewers) {
        if (entries.isEmpty()) {
            return;
        }
        List<Player> onlineViewers = resolveOnlineViewers(viewers);
        if (onlineViewers.isEmpty()) {
            return;
        }
        int[] ids = entries.values().stream().mapToInt(e -> e.entityId).toArray();
        WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
        var pm = PacketEvents.getAPI().getPlayerManager();
        for (Player player : onlineViewers) {
            pm.sendPacket(player, destroy);
        }
    }

    private List<Player> resolveOnlineViewers(Collection<UUID> viewers) {
        List<Player> list = new ArrayList<>();
        for (UUID id : viewers) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) {
                list.add(p);
            }
        }
        return list;
    }

    private WrapperPlayServerSpawnEntity buildSpawnPacket(int entityId, UUID uuid, OverlayLine line) {
        Vector3d pos = computePosition(line.rightOffset(), line.upOffset(), line.forwardOffset());
        float yaw = toYaw(facing);
        return new WrapperPlayServerSpawnEntity(
                entityId,
                Optional.of(uuid),
                EntityTypes.TEXT_DISPLAY,
                pos,
                0f,
                yaw,
                yaw,
                0,
                Optional.empty()
        );
    }

    private WrapperPlayServerEntityMetadata buildMetaPacket(int entityId, OverlayLine line) {
        byte flags = line.shadow() ? (byte) 0x01 : (byte) 0x00;
        List<EntityData<?>> metadata = List.of(
                new EntityData<>(12, EntityDataTypes.VECTOR3F, new Vector3f(line.scale(), line.scale(), line.scale())),
                new EntityData<>(15, EntityDataTypes.BYTE, (byte) 0), // FIXED billboard
                new EntityData<>(23, EntityDataTypes.ADV_COMPONENT, line.text()),
                new EntityData<>(25, EntityDataTypes.INT, line.backgroundArgb()),
                new EntityData<>(27, EntityDataTypes.BYTE, flags)
        );
        return new WrapperPlayServerEntityMetadata(entityId, metadata);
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
}
