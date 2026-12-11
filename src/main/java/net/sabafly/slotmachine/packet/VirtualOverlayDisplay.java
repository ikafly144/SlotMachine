package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemType;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import net.sabafly.slotmachine.slot.OverlayItem;
import net.sabafly.slotmachine.slot.OverlayLine;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Packet-based TextDisplay and ItemDisplay overlay manager for floating machine HUD, banners, and 3D props.
 * Sends metadata updates only when an overlay element actually changes.
 */
public class VirtualOverlayDisplay {
    private static final AtomicInteger NEXT_OVERLAY_ENTITY_ID = new AtomicInteger(1_700_000_000);

    private static final class TextEntry {
        final int entityId;
        final UUID uuid;
        OverlayLine lastLine;

        TextEntry(int entityId, UUID uuid, OverlayLine lastLine) {
            this.entityId = entityId;
            this.uuid = uuid;
            this.lastLine = lastLine;
        }
    }

    private static final class ItemEntry {
        final int entityId;
        final UUID uuid;
        OverlayItem lastItem;

        ItemEntry(int entityId, UUID uuid, OverlayItem lastItem) {
            this.entityId = entityId;
            this.uuid = uuid;
            this.lastItem = lastItem;
        }
    }

    private final int x;
    private final int y;
    private final int z;
    private final BlockFace facing;
    private final boolean visibleFrame;
    private final Map<String, TextEntry> textEntries = new LinkedHashMap<>();
    private final Map<String, ItemEntry> itemEntries = new LinkedHashMap<>();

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

    public synchronized void update(List<OverlayLine> lines, List<OverlayItem> items, Collection<UUID> viewers) {
        List<Player> onlineViewers = resolveOnlineViewers(viewers);
        var pm = onlineViewers.isEmpty() ? null : PacketEvents.getAPI().getPlayerManager();

        updateTextLines(lines != null ? lines : List.of(), onlineViewers, pm);
        updateItemProps(items != null ? items : List.of(), onlineViewers, pm);
    }

    private void updateTextLines(
            List<OverlayLine> lines,
            List<Player> onlineViewers,
            com.github.retrooper.packetevents.manager.player.PlayerManager pm
    ) {
        Map<String, OverlayLine> incoming = new LinkedHashMap<>();
        for (OverlayLine line : lines) {
            if (line != null && line.text() != null) {
                incoming.put(line.id(), line);
            }
        }

        List<Integer> toDestroy = new ArrayList<>();
        Iterator<Map.Entry<String, TextEntry>> it = textEntries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, TextEntry> e = it.next();
            if (!incoming.containsKey(e.getKey())) {
                toDestroy.add(e.getValue().entityId);
                it.remove();
            }
        }
        if (!toDestroy.isEmpty() && pm != null) {
            WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(
                    toDestroy.stream().mapToInt(Integer::intValue).toArray());
            for (Player player : onlineViewers) {
                pm.sendPacket(player, destroy);
            }
        }

        for (OverlayLine line : incoming.values()) {
            TextEntry existing = textEntries.get(line.id());
            if (existing == null) {
                TextEntry created = new TextEntry(NEXT_OVERLAY_ENTITY_ID.incrementAndGet(), UUID.randomUUID(), line);
                textEntries.put(line.id(), created);
                if (pm != null) {
                    WrapperPlayServerSpawnEntity spawn = buildTextSpawnPacket(created.entityId, created.uuid, line);
                    WrapperPlayServerEntityMetadata meta = buildTextMetaPacket(created.entityId, line);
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
                        WrapperPlayServerSpawnEntity spawn = buildTextSpawnPacket(existing.entityId, existing.uuid, line);
                        WrapperPlayServerEntityMetadata meta = buildTextMetaPacket(existing.entityId, line);
                        for (Player player : onlineViewers) {
                            pm.sendPacket(player, destroy);
                            pm.sendPacket(player, spawn);
                            pm.sendPacket(player, meta);
                        }
                    } else {
                        WrapperPlayServerEntityMetadata meta = buildTextMetaPacket(existing.entityId, line);
                        for (Player player : onlineViewers) {
                            pm.sendPacket(player, meta);
                        }
                    }
                }
            }
        }
    }

    private void updateItemProps(
            List<OverlayItem> items,
            List<Player> onlineViewers,
            com.github.retrooper.packetevents.manager.player.PlayerManager pm
    ) {
        Map<String, OverlayItem> incoming = new LinkedHashMap<>();
        for (OverlayItem item : items) {
            if (item != null && item.itemKey() != null) {
                incoming.put(item.id(), item);
            }
        }

        List<Integer> toDestroy = new ArrayList<>();
        Iterator<Map.Entry<String, ItemEntry>> it = itemEntries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ItemEntry> e = it.next();
            if (!incoming.containsKey(e.getKey())) {
                toDestroy.add(e.getValue().entityId);
                it.remove();
            }
        }
        if (!toDestroy.isEmpty() && pm != null) {
            WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(
                    toDestroy.stream().mapToInt(Integer::intValue).toArray());
            for (Player player : onlineViewers) {
                pm.sendPacket(player, destroy);
            }
        }

        for (OverlayItem item : incoming.values()) {
            ItemEntry existing = itemEntries.get(item.id());
            if (existing == null) {
                ItemEntry created = new ItemEntry(NEXT_OVERLAY_ENTITY_ID.incrementAndGet(), UUID.randomUUID(), item);
                itemEntries.put(item.id(), created);
                if (pm != null) {
                    WrapperPlayServerSpawnEntity spawn = buildItemSpawnPacket(created.entityId, created.uuid, item);
                    WrapperPlayServerEntityMetadata meta = buildItemMetaPacket(created.entityId, item);
                    for (Player player : onlineViewers) {
                        pm.sendPacket(player, spawn);
                        pm.sendPacket(player, meta);
                    }
                }
            } else if (!existing.lastItem.equals(item)) {
                boolean moved = existing.lastItem.rightOffset() != item.rightOffset()
                        || existing.lastItem.upOffset() != item.upOffset()
                        || existing.lastItem.forwardOffset() != item.forwardOffset();
                existing.lastItem = item;
                if (pm != null) {
                    if (moved) {
                        WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(existing.entityId);
                        WrapperPlayServerSpawnEntity spawn = buildItemSpawnPacket(existing.entityId, existing.uuid, item);
                        WrapperPlayServerEntityMetadata meta = buildItemMetaPacket(existing.entityId, item);
                        for (Player player : onlineViewers) {
                            pm.sendPacket(player, destroy);
                            pm.sendPacket(player, spawn);
                            pm.sendPacket(player, meta);
                        }
                    } else {
                        WrapperPlayServerEntityMetadata meta = buildItemMetaPacket(existing.entityId, item);
                        for (Player player : onlineViewers) {
                            pm.sendPacket(player, meta);
                        }
                    }
                }
            }
        }
    }

    public synchronized void spawnFor(Player player) {
        if (textEntries.isEmpty() && itemEntries.isEmpty()) {
            return;
        }
        var pm = PacketEvents.getAPI().getPlayerManager();
        for (TextEntry e : textEntries.values()) {
            pm.sendPacket(player, buildTextSpawnPacket(e.entityId, e.uuid, e.lastLine));
            pm.sendPacket(player, buildTextMetaPacket(e.entityId, e.lastLine));
        }
        for (ItemEntry e : itemEntries.values()) {
            pm.sendPacket(player, buildItemSpawnPacket(e.entityId, e.uuid, e.lastItem));
            pm.sendPacket(player, buildItemMetaPacket(e.entityId, e.lastItem));
        }
    }

    public synchronized void destroyFor(Player player) {
        int[] ids = collectAllEntityIds();
        if (ids.length == 0) {
            return;
        }
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerDestroyEntities(ids));
    }

    public synchronized void destroyForAll(Collection<UUID> viewers) {
        int[] ids = collectAllEntityIds();
        if (ids.length == 0) {
            return;
        }
        List<Player> onlineViewers = resolveOnlineViewers(viewers);
        if (onlineViewers.isEmpty()) {
            return;
        }
        WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
        var pm = PacketEvents.getAPI().getPlayerManager();
        for (Player player : onlineViewers) {
            pm.sendPacket(player, destroy);
        }
    }

    private int[] collectAllEntityIds() {
        int total = textEntries.size() + itemEntries.size();
        if (total == 0) return new int[0];
        int[] ids = new int[total];
        int i = 0;
        for (TextEntry e : textEntries.values()) {
            ids[i++] = e.entityId;
        }
        for (ItemEntry e : itemEntries.values()) {
            ids[i++] = e.entityId;
        }
        return ids;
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

    private WrapperPlayServerSpawnEntity buildTextSpawnPacket(int entityId, UUID uuid, OverlayLine line) {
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

    private WrapperPlayServerEntityMetadata buildTextMetaPacket(int entityId, OverlayLine line) {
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

    private WrapperPlayServerSpawnEntity buildItemSpawnPacket(int entityId, UUID uuid, OverlayItem item) {
        Vector3d pos = computePosition(item.rightOffset(), item.upOffset(), item.forwardOffset());
        float yaw = toYaw(facing);
        return new WrapperPlayServerSpawnEntity(
                entityId,
                Optional.of(uuid),
                EntityTypes.ITEM_DISPLAY,
                pos,
                0f,
                yaw,
                yaw,
                0,
                Optional.empty()
        );
    }

    private WrapperPlayServerEntityMetadata buildItemMetaPacket(int entityId, OverlayItem item) {
        ItemType type = resolveItemType(item.itemKey());
        ItemStack.Builder builder = ItemStack.builder().type(type);
        if (item.glint()) {
            builder.component(ComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        ItemStack stack = builder.build();

        float half = item.yawSpinRadians() * 0.5f;
        Quaternion4f rot = new Quaternion4f(0f, (float) Math.sin(half), 0f, (float) Math.cos(half));

        List<EntityData<?>> metadata = List.of(
                new EntityData<>(12, EntityDataTypes.VECTOR3F, new Vector3f(item.scale(), item.scale(), item.scale())),
                new EntityData<>(13, EntityDataTypes.QUATERNION, rot),
                new EntityData<>(15, EntityDataTypes.BYTE, (byte) 0), // FIXED billboard
                new EntityData<>(23, EntityDataTypes.ITEMSTACK, stack),
                new EntityData<>(24, EntityDataTypes.BYTE, (byte) 8) // FIXED display transform
        );
        return new WrapperPlayServerEntityMetadata(entityId, metadata);
    }

    private static ItemType resolveItemType(String key) {
        if (key == null) return ItemTypes.NETHER_STAR;
        return switch (key) {
            case "wooden_hoe" -> ItemTypes.WOODEN_HOE;
            case "stone_pickaxe" -> ItemTypes.STONE_PICKAXE;
            case "bow" -> ItemTypes.BOW;
            case "crossbow" -> ItemTypes.CROSSBOW;
            case "chest" -> ItemTypes.CHEST;
            case "iron_sword" -> ItemTypes.IRON_SWORD;
            case "diamond_sword" -> ItemTypes.DIAMOND_SWORD;
            case "netherite_sword" -> ItemTypes.NETHERITE_SWORD;
            case "wither_skeleton_skull" -> ItemTypes.WITHER_SKELETON_SKULL;
            case "totem_of_undying" -> ItemTypes.TOTEM_OF_UNDYING;
            case "beacon" -> ItemTypes.BEACON;
            default -> ItemTypes.NETHER_STAR;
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
}
