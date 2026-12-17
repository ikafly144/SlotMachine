// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemType;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import net.sabafly.slotmachine.slot.OverlayItem;
import net.sabafly.slotmachine.slot.OverlayLine;
import net.sabafly.slotmachine.slot.OverlayMob;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.function.IntSupplier;

/**
 * Packet-based TextDisplay, ItemDisplay, and scaled virtual mob overlay manager for floating machine HUD,
 * banners, 3D props, and miniature corner allies/enemies.
 * Sends metadata/movement updates only when an overlay element actually changes.
 */
public class VirtualOverlayDisplay {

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

    private static final class MobEntry {
        final int entityId;
        final UUID uuid;
        OverlayMob lastMob;

        MobEntry(int entityId, UUID uuid, OverlayMob lastMob) {
            this.entityId = entityId;
            this.uuid = uuid;
            this.lastMob = lastMob;
        }
    }

    private final int x;
    private final int y;
    private final int z;
    private final BlockFace facing;
    private final boolean visibleFrame;
    private final IntSupplier entityIdSupplier;
    private final Function<UUID, @Nullable Player> playerLookup;
    private final Map<String, TextEntry> textEntries = new LinkedHashMap<>();
    private final Map<String, ItemEntry> itemEntries = new LinkedHashMap<>();
    private final Map<String, MobEntry> mobEntries = new LinkedHashMap<>();

    public VirtualOverlayDisplay(int x, int y, int z, BlockFace facing, boolean visibleFrame) {
        this(x, y, z, facing, visibleFrame, () -> VirtualIdAllocator.nextEntityId((String) null), Bukkit::getPlayer);
    }

    public VirtualOverlayDisplay(int x, int y, int z, BlockFace facing, boolean visibleFrame, IntSupplier entityIdSupplier) {
        this(x, y, z, facing, visibleFrame, entityIdSupplier, Bukkit::getPlayer);
    }

    VirtualOverlayDisplay(
            int x,
            int y,
            int z,
            BlockFace facing,
            boolean visibleFrame,
            IntSupplier entityIdSupplier,
            Function<UUID, @Nullable Player> playerLookup
    ) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.facing = facing;
        this.visibleFrame = visibleFrame;
        this.entityIdSupplier = entityIdSupplier != null ? entityIdSupplier : () -> VirtualIdAllocator.nextEntityId((String) null);
        this.playerLookup = playerLookup != null ? playerLookup : Bukkit::getPlayer;
    }

    public Vector3d computePosition(double rightOffset, double upOffset, double forwardOffset) {
        double nx = facing.getModX();
        double nz = facing.getModZ();
        double rx = nz;
        double rz = -nx;

        double baseOffset = visibleFrame
                ? VirtualScreen.VISIBLE_FRAME_PLANE_OFFSET
                : VirtualScreen.INVISIBLE_FRAME_PLANE_OFFSET;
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
        update(lines, items, List.of(), viewers);
    }

    private static final class ViewerDispatch {
        private final Collection<UUID> viewerIds;
        private final Function<UUID, @Nullable Player> playerLookup;
        private boolean resolved;
        private List<Player> onlineViewers = List.of();
        private com.github.retrooper.packetevents.manager.player.PlayerManager pm;

        ViewerDispatch(Collection<UUID> viewerIds, Function<UUID, @Nullable Player> playerLookup) {
            this.viewerIds = viewerIds;
            this.playerLookup = playerLookup;
        }

        boolean ensureReady() {
            if (!resolved) {
                resolved = true;
                if (viewerIds != null && !viewerIds.isEmpty()) {
                    onlineViewers = resolveOnlineViewers(viewerIds, playerLookup);
                    if (!onlineViewers.isEmpty()) {
                        pm = PacketEvents.getAPI().getPlayerManager();
                    }
                }
            }
            return pm != null;
        }

        List<Player> viewers() {
            return onlineViewers;
        }

        com.github.retrooper.packetevents.manager.player.PlayerManager playerManager() {
            return pm;
        }
    }

    public synchronized void update(
            List<OverlayLine> lines,
            List<OverlayItem> items,
            List<OverlayMob> mobs,
            Collection<UUID> viewers
    ) {
        List<OverlayLine> safeLines = lines != null ? lines : List.of();
        List<OverlayItem> safeItems = items != null ? items : List.of();
        List<OverlayMob> safeMobs = mobs != null ? mobs : List.of();

        boolean textEmpty = safeLines.isEmpty() && textEntries.isEmpty();
        boolean itemsEmpty = safeItems.isEmpty() && itemEntries.isEmpty();
        boolean mobsEmpty = safeMobs.isEmpty() && mobEntries.isEmpty();
        if (textEmpty && itemsEmpty && mobsEmpty) {
            return;
        }

        boolean textUnchanged = textEmpty || isTextUnchanged(safeLines);
        boolean itemsUnchanged = itemsEmpty || isItemUnchanged(safeItems);
        boolean mobsUnchanged = mobsEmpty || isMobUnchanged(safeMobs);
        if (textUnchanged && itemsUnchanged && mobsUnchanged) {
            return;
        }

        ViewerDispatch dispatch = new ViewerDispatch(viewers, playerLookup);
        if (!textUnchanged) {
            updateTextLines(safeLines, dispatch);
        }
        if (!itemsUnchanged) {
            updateItemProps(safeItems, dispatch);
        }
        if (!mobsUnchanged) {
            updateMobs(safeMobs, dispatch);
        }
    }

    private boolean isTextUnchanged(List<OverlayLine> lines) {
        if (lines.size() != textEntries.size()) {
            return false;
        }
        int i = 0;
        for (TextEntry entry : textEntries.values()) {
            OverlayLine line = lines.get(i++);
            if (line == null || line.text() == null || !entry.lastLine.equals(line)) {
                return false;
            }
        }
        return true;
    }

    private boolean isItemUnchanged(List<OverlayItem> items) {
        if (items.size() != itemEntries.size()) {
            return false;
        }
        int i = 0;
        for (ItemEntry entry : itemEntries.values()) {
            OverlayItem item = items.get(i++);
            if (item == null || item.itemKey() == null || !entry.lastItem.equals(item)) {
                return false;
            }
        }
        return true;
    }

    private boolean isMobUnchanged(List<OverlayMob> mobs) {
        if (mobs.size() != mobEntries.size()) {
            return false;
        }
        int i = 0;
        for (MobEntry entry : mobEntries.values()) {
            OverlayMob mob = mobs.get(i++);
            if (mob == null || mob.entityKey() == null || !entry.lastMob.equals(mob)) {
                return false;
            }
        }
        return true;
    }

    private void updateTextLines(List<OverlayLine> lines, ViewerDispatch dispatch) {
        if (lines.isEmpty()) {
            if (textEntries.isEmpty()) {
                return;
            }
            int[] ids = new int[textEntries.size()];
            int i = 0;
            for (TextEntry entry : textEntries.values()) {
                ids[i++] = entry.entityId;
            }
            textEntries.clear();
            if (dispatch.ensureReady()) {
                WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
                var pm = dispatch.playerManager();
                for (Player player : dispatch.viewers()) {
                    pm.sendPacket(player, destroy);
                }
            }
            return;
        }

        Map<String, OverlayLine> incoming = new LinkedHashMap<>();
        for (OverlayLine line : lines) {
            if (line != null && line.text() != null) {
                incoming.put(line.id(), line);
            }
        }

        List<Integer> toDestroy = null;
        Iterator<Map.Entry<String, TextEntry>> it = textEntries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, TextEntry> e = it.next();
            if (!incoming.containsKey(e.getKey())) {
                if (toDestroy == null) {
                    toDestroy = new ArrayList<>();
                }
                toDestroy.add(e.getValue().entityId);
                it.remove();
            }
        }
        if (toDestroy != null && dispatch.ensureReady()) {
            int[] ids = new int[toDestroy.size()];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = toDestroy.get(i);
            }
            WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
            var pm = dispatch.playerManager();
            for (Player player : dispatch.viewers()) {
                pm.sendPacket(player, destroy);
            }
        }

        for (OverlayLine line : incoming.values()) {
            TextEntry existing = textEntries.get(line.id());
            if (existing == null) {
                TextEntry created = new TextEntry(entityIdSupplier.getAsInt(), UUID.randomUUID(), line);
                textEntries.put(line.id(), created);
                if (dispatch.ensureReady()) {
                    WrapperPlayServerSpawnEntity spawn = buildTextSpawnPacket(created.entityId, created.uuid, line);
                    WrapperPlayServerEntityMetadata meta = buildTextMetaPacket(created.entityId, line);
                    var pm = dispatch.playerManager();
                    for (Player player : dispatch.viewers()) {
                        pm.sendPacket(player, spawn);
                        pm.sendPacket(player, meta);
                    }
                }
            } else if (!existing.lastLine.equals(line)) {
                boolean moved = existing.lastLine.rightOffset() != line.rightOffset()
                        || existing.lastLine.upOffset() != line.upOffset()
                        || existing.lastLine.forwardOffset() != line.forwardOffset();
                existing.lastLine = line;
                if (dispatch.ensureReady()) {
                    WrapperPlayServerEntityMetadata meta = buildTextMetaPacket(existing.entityId, line);
                    var pm = dispatch.playerManager();
                    if (moved) {
                        Vector3d pos = computePosition(line.rightOffset(), line.upOffset(), line.forwardOffset());
                        WrapperPlayServerEntityTeleport tp = new WrapperPlayServerEntityTeleport(
                                existing.entityId, pos, toYaw(facing), 0f, false);
                        for (Player player : dispatch.viewers()) {
                            pm.sendPacket(player, tp);
                            pm.sendPacket(player, meta);
                        }
                    } else {
                        for (Player player : dispatch.viewers()) {
                            pm.sendPacket(player, meta);
                        }
                    }
                }
            }
        }
    }

    private void updateItemProps(List<OverlayItem> items, ViewerDispatch dispatch) {
        if (items.isEmpty()) {
            if (itemEntries.isEmpty()) {
                return;
            }
            int[] ids = new int[itemEntries.size()];
            int i = 0;
            for (ItemEntry entry : itemEntries.values()) {
                ids[i++] = entry.entityId;
            }
            itemEntries.clear();
            if (dispatch.ensureReady()) {
                WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
                var pm = dispatch.playerManager();
                for (Player player : dispatch.viewers()) {
                    pm.sendPacket(player, destroy);
                }
            }
            return;
        }

        Map<String, OverlayItem> incoming = new LinkedHashMap<>();
        for (OverlayItem item : items) {
            if (item != null && item.itemKey() != null) {
                incoming.put(item.id(), item);
            }
        }

        List<Integer> toDestroy = null;
        Iterator<Map.Entry<String, ItemEntry>> it = itemEntries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ItemEntry> e = it.next();
            if (!incoming.containsKey(e.getKey())) {
                if (toDestroy == null) {
                    toDestroy = new ArrayList<>();
                }
                toDestroy.add(e.getValue().entityId);
                it.remove();
            }
        }
        if (toDestroy != null && dispatch.ensureReady()) {
            int[] ids = new int[toDestroy.size()];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = toDestroy.get(i);
            }
            WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
            var pm = dispatch.playerManager();
            for (Player player : dispatch.viewers()) {
                pm.sendPacket(player, destroy);
            }
        }

        for (OverlayItem item : incoming.values()) {
            ItemEntry existing = itemEntries.get(item.id());
            if (existing == null) {
                ItemEntry created = new ItemEntry(entityIdSupplier.getAsInt(), UUID.randomUUID(), item);
                itemEntries.put(item.id(), created);
                if (dispatch.ensureReady()) {
                    WrapperPlayServerSpawnEntity spawn = buildItemSpawnPacket(created.entityId, created.uuid, item);
                    WrapperPlayServerEntityMetadata meta = buildItemMetaPacket(created.entityId, item);
                    var pm = dispatch.playerManager();
                    for (Player player : dispatch.viewers()) {
                        pm.sendPacket(player, spawn);
                        pm.sendPacket(player, meta);
                    }
                }
            } else if (!existing.lastItem.equals(item)) {
                boolean moved = existing.lastItem.rightOffset() != item.rightOffset()
                        || existing.lastItem.upOffset() != item.upOffset()
                        || existing.lastItem.forwardOffset() != item.forwardOffset();
                existing.lastItem = item;
                if (dispatch.ensureReady()) {
                    WrapperPlayServerEntityMetadata meta = buildItemMetaPacket(existing.entityId, item);
                    var pm = dispatch.playerManager();
                    if (moved) {
                        Vector3d pos = computePosition(item.rightOffset(), item.upOffset(), item.forwardOffset());
                        WrapperPlayServerEntityTeleport tp = new WrapperPlayServerEntityTeleport(
                                existing.entityId, pos, toYaw(facing), 0f, false);
                        for (Player player : dispatch.viewers()) {
                            pm.sendPacket(player, tp);
                            pm.sendPacket(player, meta);
                        }
                    } else {
                        for (Player player : dispatch.viewers()) {
                            pm.sendPacket(player, meta);
                        }
                    }
                }
            }
        }
    }

    private void updateMobs(List<OverlayMob> mobs, ViewerDispatch dispatch) {
        if (mobs.isEmpty()) {
            if (mobEntries.isEmpty()) {
                return;
            }
            int[] ids = new int[mobEntries.size()];
            int i = 0;
            for (MobEntry entry : mobEntries.values()) {
                ids[i++] = entry.entityId;
            }
            mobEntries.clear();
            if (dispatch.ensureReady()) {
                WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
                var pm = dispatch.playerManager();
                for (Player player : dispatch.viewers()) {
                    pm.sendPacket(player, destroy);
                }
            }
            return;
        }

        Map<String, OverlayMob> incoming = new LinkedHashMap<>();
        for (OverlayMob mob : mobs) {
            if (mob != null && mob.entityKey() != null) {
                incoming.put(mob.id(), mob);
            }
        }

        List<Integer> toDestroy = null;
        Iterator<Map.Entry<String, MobEntry>> it = mobEntries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, MobEntry> e = it.next();
            if (!incoming.containsKey(e.getKey())) {
                if (toDestroy == null) {
                    toDestroy = new ArrayList<>();
                }
                toDestroy.add(e.getValue().entityId);
                it.remove();
            }
        }
        if (toDestroy != null && dispatch.ensureReady()) {
            int[] ids = new int[toDestroy.size()];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = toDestroy.get(i);
            }
            WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(ids);
            var pm = dispatch.playerManager();
            for (Player player : dispatch.viewers()) {
                pm.sendPacket(player, destroy);
            }
        }

        for (OverlayMob mob : incoming.values()) {
            MobEntry existing = mobEntries.get(mob.id());
            if (existing == null) {
                MobEntry created = new MobEntry(entityIdSupplier.getAsInt(), UUID.randomUUID(), mob);
                mobEntries.put(mob.id(), created);
                if (dispatch.ensureReady()) {
                    sendMobSpawnPackets(created.entityId, created.uuid, mob, dispatch.viewers(), dispatch.playerManager());
                }
            } else if (!existing.lastMob.equals(mob)) {
                OverlayMob prev = existing.lastMob;
                boolean typeChanged = !Objects.equals(prev.entityKey(), mob.entityKey());
                boolean scaleChanged = Float.compare(prev.scale(), mob.scale()) != 0;
                boolean moved = prev.rightOffset() != mob.rightOffset()
                        || prev.upOffset() != mob.upOffset()
                        || prev.forwardOffset() != mob.forwardOffset()
                        || Float.compare(prev.yawOffsetDegrees(), mob.yawOffsetDegrees()) != 0
                        || Float.compare(prev.pitchDegrees(), mob.pitchDegrees()) != 0;
                existing.lastMob = mob;
                if (dispatch.ensureReady()) {
                    List<Player> onlineViewers = dispatch.viewers();
                    var pm = dispatch.playerManager();
                    if (typeChanged) {
                        WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(existing.entityId);
                        for (Player player : onlineViewers) {
                            pm.sendPacket(player, destroy);
                        }
                        sendMobSpawnPackets(existing.entityId, existing.uuid, mob, onlineViewers, pm);
                    } else {
                        if (moved) {
                            Vector3d pos = computePosition(mob.rightOffset(), mob.upOffset(), mob.forwardOffset());
                            float yaw = normalizeYaw(toYaw(facing) + mob.yawOffsetDegrees());
                            WrapperPlayServerEntityTeleport tp = new WrapperPlayServerEntityTeleport(
                                    existing.entityId, pos, yaw, mob.pitchDegrees(), true);
                            WrapperPlayServerEntityHeadLook headLook = new WrapperPlayServerEntityHeadLook(
                                    existing.entityId, yaw);
                            for (Player player : onlineViewers) {
                                pm.sendPacket(player, tp);
                                pm.sendPacket(player, headLook);
                            }
                        }
                        if (scaleChanged) {
                            WrapperPlayServerUpdateAttributes scalePacket = buildMobScalePacket(existing.entityId, mob.scale());
                            for (Player player : onlineViewers) {
                                pm.sendPacket(player, scalePacket);
                            }
                        }
                    }
                }
            }
        }
    }

    private void sendMobSpawnPackets(
            int entityId,
            UUID uuid,
            OverlayMob mob,
            List<Player> onlineViewers,
            com.github.retrooper.packetevents.manager.player.PlayerManager pm
    ) {
        WrapperPlayServerSpawnEntity spawn = buildMobSpawnPacket(entityId, uuid, mob);
        WrapperPlayServerEntityMetadata meta = buildMobMetaPacket(entityId);
        WrapperPlayServerUpdateAttributes scale = buildMobScalePacket(entityId, mob.scale());
        float yaw = normalizeYaw(toYaw(facing) + mob.yawOffsetDegrees());
        WrapperPlayServerEntityHeadLook headLook = new WrapperPlayServerEntityHeadLook(entityId, yaw);
        for (Player player : onlineViewers) {
            pm.sendPacket(player, spawn);
            pm.sendPacket(player, meta);
            pm.sendPacket(player, scale);
            pm.sendPacket(player, headLook);
        }
    }

    public synchronized void spawnFor(Player player) {
        if (textEntries.isEmpty() && itemEntries.isEmpty() && mobEntries.isEmpty()) {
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
        for (MobEntry e : mobEntries.values()) {
            pm.sendPacket(player, buildMobSpawnPacket(e.entityId, e.uuid, e.lastMob));
            pm.sendPacket(player, buildMobMetaPacket(e.entityId));
            pm.sendPacket(player, buildMobScalePacket(e.entityId, e.lastMob.scale()));
            float yaw = normalizeYaw(toYaw(facing) + e.lastMob.yawOffsetDegrees());
            pm.sendPacket(player, new WrapperPlayServerEntityHeadLook(e.entityId, yaw));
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
        int total = textEntries.size() + itemEntries.size() + mobEntries.size();
        if (total == 0) return new int[0];
        int[] ids = new int[total];
        int i = 0;
        for (TextEntry e : textEntries.values()) {
            ids[i++] = e.entityId;
        }
        for (ItemEntry e : itemEntries.values()) {
            ids[i++] = e.entityId;
        }
        for (MobEntry e : mobEntries.values()) {
            ids[i++] = e.entityId;
        }
        return ids;
    }

    private List<Player> resolveOnlineViewers(Collection<UUID> viewers) {
        return resolveOnlineViewers(viewers, playerLookup);
    }

    private static List<Player> resolveOnlineViewers(
            Collection<UUID> viewers,
            Function<UUID, @Nullable Player> playerLookup
    ) {
        List<Player> list = new ArrayList<>();
        for (UUID id : viewers) {
            Player p = playerLookup.apply(id);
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

        float halfY = item.yawSpinRadians() * 0.5f;
        float halfZ = item.rollRadians() * 0.5f;
        float sy = (float) Math.sin(halfY);
        float cy = (float) Math.cos(halfY);
        float sz = (float) Math.sin(halfZ);
        float cz = (float) Math.cos(halfZ);
        // Compose qY * qZ so rollRadians swings cleanly in the machine screen plane
        Quaternion4f rot = new Quaternion4f(sy * sz, sy * cz, cy * sz, cy * cz);

        List<EntityData<?>> metadata = List.of(
                new EntityData<>(8, EntityDataTypes.INT, 0),  // interpolation delay
                new EntityData<>(9, EntityDataTypes.INT, 5),  // transformation interpolation duration (5 ticks)
                new EntityData<>(10, EntityDataTypes.INT, 5), // pos/rot interpolation duration (5 ticks)
                new EntityData<>(12, EntityDataTypes.VECTOR3F, new Vector3f(item.scale(), item.scale(), item.scale())),
                new EntityData<>(13, EntityDataTypes.QUATERNION, rot),
                new EntityData<>(15, EntityDataTypes.BYTE, (byte) 0), // FIXED billboard
                new EntityData<>(23, EntityDataTypes.ITEMSTACK, stack),
                new EntityData<>(24, EntityDataTypes.BYTE, (byte) 8) // FIXED display transform
        );
        return new WrapperPlayServerEntityMetadata(entityId, metadata);
    }

    private WrapperPlayServerSpawnEntity buildMobSpawnPacket(int entityId, UUID uuid, OverlayMob mob) {
        Vector3d pos = computePosition(mob.rightOffset(), mob.upOffset(), mob.forwardOffset());
        float yaw = normalizeYaw(toYaw(facing) + mob.yawOffsetDegrees());
        EntityType type = resolveEntityType(mob.entityKey());
        return new WrapperPlayServerSpawnEntity(
                entityId,
                Optional.of(uuid),
                type,
                pos,
                mob.pitchDegrees(),
                yaw,
                yaw,
                0,
                Optional.empty()
        );
    }

    private WrapperPlayServerEntityMetadata buildMobMetaPacket(int entityId) {
        List<EntityData<?>> metadata = List.of(
                new EntityData<>(4, EntityDataTypes.BOOLEAN, true), // silent
                new EntityData<>(5, EntityDataTypes.BOOLEAN, true)  // noGravity
        );
        return new WrapperPlayServerEntityMetadata(entityId, metadata);
    }

    private WrapperPlayServerUpdateAttributes buildMobScalePacket(int entityId, float scale) {
        double clamped = Math.max(0.0625, Math.min(2.0, scale));
        WrapperPlayServerUpdateAttributes.Property prop = new WrapperPlayServerUpdateAttributes.Property(
                Attributes.SCALE, clamped, List.of());
        return new WrapperPlayServerUpdateAttributes(entityId, List.of(prop));
    }

    private static EntityType resolveEntityType(String key) {
        if (key == null) return EntityTypes.MANNEQUIN;
        return switch (key) {
            case "mannequin" -> EntityTypes.MANNEQUIN;
            case "axolotl" -> EntityTypes.AXOLOTL;
            case "bee" -> EntityTypes.BEE;
            case "wolf" -> EntityTypes.WOLF;
            case "iron_golem" -> EntityTypes.IRON_GOLEM;
            case "wither_skeleton" -> EntityTypes.WITHER_SKELETON;
            default -> EntityTypes.MANNEQUIN;
        };
    }

    private static final Map<String, java.util.function.Supplier<ItemType>> ITEM_TYPE_RESOLVERS = Map.ofEntries(
            Map.entry("wooden_hoe", () -> ItemTypes.WOODEN_HOE),
            Map.entry("wooden_pickaxe", () -> ItemTypes.WOODEN_PICKAXE),
            Map.entry("stone_pickaxe", () -> ItemTypes.STONE_PICKAXE),
            Map.entry("iron_pickaxe", () -> ItemTypes.IRON_PICKAXE),
            Map.entry("golden_pickaxe", () -> ItemTypes.GOLDEN_PICKAXE),
            Map.entry("diamond_pickaxe", () -> ItemTypes.DIAMOND_PICKAXE),
            Map.entry("netherite_pickaxe", () -> ItemTypes.NETHERITE_PICKAXE),
            Map.entry("tnt", () -> ItemTypes.TNT),
            Map.entry("cobblestone", () -> ItemTypes.COBBLESTONE),
            Map.entry("coal", () -> ItemTypes.COAL),
            Map.entry("raw_iron", () -> ItemTypes.RAW_IRON),
            Map.entry("lapis_lazuli", () -> ItemTypes.LAPIS_LAZULI),
            Map.entry("redstone", () -> ItemTypes.REDSTONE),
            Map.entry("netherite_scrap", () -> ItemTypes.NETHERITE_SCRAP),
            Map.entry("bow", () -> ItemTypes.BOW),
            Map.entry("crossbow", () -> ItemTypes.CROSSBOW),
            Map.entry("chest", () -> ItemTypes.CHEST),
            Map.entry("iron_sword", () -> ItemTypes.IRON_SWORD),
            Map.entry("diamond_sword", () -> ItemTypes.DIAMOND_SWORD),
            Map.entry("netherite_sword", () -> ItemTypes.NETHERITE_SWORD),
            Map.entry("wither_skeleton_skull", () -> ItemTypes.WITHER_SKELETON_SKULL),
            Map.entry("totem_of_undying", () -> ItemTypes.TOTEM_OF_UNDYING),
            Map.entry("beacon", () -> ItemTypes.BEACON),
            Map.entry("player_head", () -> ItemTypes.PLAYER_HEAD),
            Map.entry("gold_ingot", () -> ItemTypes.GOLD_INGOT),
            Map.entry("diamond", () -> ItemTypes.DIAMOND),
            Map.entry("emerald", () -> ItemTypes.EMERALD),
            Map.entry("gold_block", () -> ItemTypes.GOLD_BLOCK),
            Map.entry("emerald_block", () -> ItemTypes.EMERALD_BLOCK)
    );

    public static boolean isKnownItemKey(String key) {
        return key != null && ITEM_TYPE_RESOLVERS.containsKey(key);
    }

    public static ItemType resolveItemType(String key) {
        java.util.function.Supplier<ItemType> resolver = key != null ? ITEM_TYPE_RESOLVERS.get(key) : null;
        return resolver != null ? resolver.get() : ItemTypes.NETHER_STAR;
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

    private static float normalizeYaw(float yaw) {
        float y = yaw % 360f;
        if (y >= 180f) y -= 360f;
        if (y < -180f) y += 360f;
        return y;
    }
}
