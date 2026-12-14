// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.function.IntSupplier;
import java.util.function.LongFunction;

/**
 * Renders medals/balls stored in the machine's lower tray using packet-based
 * ItemDisplay (medal/ball pile) and TextDisplay (exact count) entities.
 */
public class VirtualTrayDisplay {
    public static final int MAX_PILE_ITEMS = 5;

    private static final LongFunction<Component> DEFAULT_TEXT_FORMATTER = coins -> Component.text(coins);

    // Local (right, up, forward) offsets for standard slot tray
    private static final double[][] STANDARD_PILE_OFFSETS = {
            {0.00, -0.43, 0.08},
            {-0.13, -0.43, 0.09},
            {0.13, -0.43, 0.09},
            {-0.06, -0.39, 0.11},
            {0.07, -0.39, 0.11}
    };

    // Lower, tucked-in compact offsets for seated pachinko play so the board remains unobstructed
    private static final double[][] COMPACT_PILE_OFFSETS = {
            {0.00, -0.58, 0.05},
            {-0.10, -0.58, 0.05},
            {0.10, -0.58, 0.05},
            {-0.05, -0.55, 0.06},
            {0.05, -0.55, 0.06}
    };

    private final int x;
    private final int y;
    private final int z;
    private final BlockFace facing;
    private final LongFunction<Component> textFormatter;
    private final boolean compact;

    private final int[] itemEntityIds = new int[MAX_PILE_ITEMS];
    private final UUID[] itemEntityUuids = new UUID[MAX_PILE_ITEMS];
    private final int textEntityId;
    private final UUID textEntityUuid;

    private int activePileCount = 0;
    private long lastTrayCoins = 0L;

    public VirtualTrayDisplay(int x, int y, int z, BlockFace facing) {
        this(x, y, z, facing, DEFAULT_TEXT_FORMATTER, false);
    }

    public VirtualTrayDisplay(int x, int y, int z, BlockFace facing, LongFunction<Component> textFormatter) {
        this(x, y, z, facing, textFormatter, false);
    }

    public VirtualTrayDisplay(int x, int y, int z, BlockFace facing, LongFunction<Component> textFormatter, boolean compact) {
        this(x, y, z, facing, textFormatter, compact, () -> VirtualIdAllocator.nextEntityId((String) null));
    }

    public VirtualTrayDisplay(int x, int y, int z, BlockFace facing, LongFunction<Component> textFormatter, boolean compact, IntSupplier entityIdSupplier) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.facing = facing;
        this.textFormatter = textFormatter != null ? textFormatter : DEFAULT_TEXT_FORMATTER;
        this.compact = compact;
        IntSupplier idSupplier = entityIdSupplier != null ? entityIdSupplier : () -> VirtualIdAllocator.nextEntityId((String) null);
        for (int i = 0; i < MAX_PILE_ITEMS; i++) {
            this.itemEntityIds[i] = idSupplier.getAsInt();
            this.itemEntityUuids[i] = UUID.randomUUID();
        }
        this.textEntityId = idSupplier.getAsInt();
        this.textEntityUuid = UUID.randomUUID();
    }

    public static int calculatePileCount(long trayCoins) {
        if (trayCoins <= 0) return 0;
        if (trayCoins <= 25) return 1;
        if (trayCoins <= 80) return 2;
        if (trayCoins <= 180) return 3;
        if (trayCoins <= 350) return 4;
        return 5;
    }

    public static float calculateItemScale(long trayCoins) {
        if (trayCoins <= 0) return 0.0f;
        if (trayCoins <= 25) return 0.22f;
        if (trayCoins <= 180) return 0.25f;
        if (trayCoins <= 350) return 0.28f;
        return 0.31f;
    }

    public Vector3d computeOffsetPosition(double rightOffset, double upOffset, double forwardOffset) {
        double nx = facing.getModX();
        double nz = facing.getModZ();
        double rx = nz;
        double rz = -nx;

        double planeCenterX = (x + 0.5) - nx * 0.4375;
        double planeCenterY = y + 0.5;
        double planeCenterZ = (z + 0.5) - nz * 0.4375;

        return new Vector3d(
                planeCenterX + rx * rightOffset + nx * forwardOffset,
                planeCenterY + upOffset,
                planeCenterZ + rz * rightOffset + nz * forwardOffset
        );
    }

    public synchronized void updateTray(long trayCoins, Collection<UUID> viewers) {
        long clamped = Math.max(0L, trayCoins);
        if (clamped == lastTrayCoins) {
            return;
        }
        int prevPile = this.activePileCount;
        int nextPile = calculatePileCount(clamped);
        boolean wasVisible = prevPile > 0;
        boolean nowVisible = nextPile > 0;
        this.lastTrayCoins = clamped;
        this.activePileCount = nextPile;

        if (viewers.isEmpty()) {
            return;
        }

        List<Player> onlineViewers = new ArrayList<>();
        for (UUID viewerId : viewers) {
            Player player = Bukkit.getPlayer(viewerId);
            if (player != null && player.isOnline()) {
                onlineViewers.add(player);
            }
        }
        if (onlineViewers.isEmpty()) {
            return;
        }

        var pm = PacketEvents.getAPI().getPlayerManager();

        if (!nowVisible) {
            if (wasVisible) {
                WrapperPlayServerDestroyEntities destroy = buildDestroyPacket(prevPile, true);
                for (Player player : onlineViewers) {
                    pm.sendPacket(player, destroy);
                }
            }
            return;
        }

        float scale = effectiveItemScale(clamped);
        for (int i = prevPile; i < nextPile; i++) {
            WrapperPlayServerSpawnEntity spawn = buildItemSpawnPacket(i);
            WrapperPlayServerEntityMetadata meta = buildItemMetaPacket(i, scale);
            for (Player player : onlineViewers) {
                pm.sendPacket(player, spawn);
                pm.sendPacket(player, meta);
            }
        }
        if (nextPile < prevPile) {
            int[] toRemove = new int[prevPile - nextPile];
            for (int i = nextPile; i < prevPile; i++) {
                toRemove[i - nextPile] = itemEntityIds[i];
            }
            WrapperPlayServerDestroyEntities destroy = new WrapperPlayServerDestroyEntities(toRemove);
            for (Player player : onlineViewers) {
                pm.sendPacket(player, destroy);
            }
        }
        int surviving = Math.min(prevPile, nextPile);
        for (int i = 0; i < surviving; i++) {
            WrapperPlayServerEntityMetadata meta = buildItemMetaPacket(i, scale);
            for (Player player : onlineViewers) {
                pm.sendPacket(player, meta);
            }
        }

        WrapperPlayServerEntityMetadata textMeta = buildTextMetaPacket(clamped);
        if (!wasVisible) {
            WrapperPlayServerSpawnEntity textSpawn = buildTextSpawnPacket();
            for (Player player : onlineViewers) {
                pm.sendPacket(player, textSpawn);
                pm.sendPacket(player, textMeta);
            }
        } else {
            for (Player player : onlineViewers) {
                pm.sendPacket(player, textMeta);
            }
        }
    }

    public synchronized void spawnFor(Player player) {
        if (activePileCount <= 0) {
            return;
        }
        var pm = PacketEvents.getAPI().getPlayerManager();
        float scale = effectiveItemScale(lastTrayCoins);
        for (int i = 0; i < activePileCount; i++) {
            pm.sendPacket(player, buildItemSpawnPacket(i));
            pm.sendPacket(player, buildItemMetaPacket(i, scale));
        }
        pm.sendPacket(player, buildTextSpawnPacket());
        pm.sendPacket(player, buildTextMetaPacket(lastTrayCoins));
    }

    public synchronized void destroyFor(Player player) {
        if (activePileCount <= 0) {
            return;
        }
        WrapperPlayServerDestroyEntities destroy = buildDestroyPacket(activePileCount, true);
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, destroy);
    }

    public synchronized void destroyForAll(Collection<UUID> viewers) {
        if (activePileCount <= 0) {
            return;
        }
        WrapperPlayServerDestroyEntities destroy = buildDestroyPacket(activePileCount, true);
        var pm = PacketEvents.getAPI().getPlayerManager();
        for (UUID viewerId : viewers) {
            Player player = Bukkit.getPlayer(viewerId);
            if (player != null && player.isOnline()) {
                pm.sendPacket(player, destroy);
            }
        }
    }

    private float effectiveItemScale(long trayCoins) {
        float base = calculateItemScale(trayCoins);
        return compact ? base * 0.62f : base;
    }

    private WrapperPlayServerSpawnEntity buildItemSpawnPacket(int index) {
        double[] off = (compact ? COMPACT_PILE_OFFSETS : STANDARD_PILE_OFFSETS)[index];
        Vector3d pos = computeOffsetPosition(off[0], off[1], off[2]);
        float yaw = toYaw(facing);
        return new WrapperPlayServerSpawnEntity(
                itemEntityIds[index],
                Optional.of(itemEntityUuids[index]),
                EntityTypes.ITEM_DISPLAY,
                pos,
                0f,
                yaw,
                yaw,
                0,
                Optional.empty()
        );
    }

    private WrapperPlayServerEntityMetadata buildItemMetaPacket(int index, float scale) {
        ItemStack item = ItemStack.builder()
                .type(compact ? ItemTypes.IRON_NUGGET : ItemTypes.GOLD_NUGGET)
                .build();
        float angleRad = (index % 2 == 0 ? 1f : -1f) * 0.25f * (index + 1);
        float half = angleRad * 0.5f;
        Quaternion4f rot = new Quaternion4f(0f, (float) Math.sin(half), 0f, (float) Math.cos(half));

        List<EntityData<?>> metadata = List.of(
                new EntityData<>(12, EntityDataTypes.VECTOR3F, new Vector3f(scale, scale, scale)),
                new EntityData<>(13, EntityDataTypes.QUATERNION, rot),
                new EntityData<>(15, EntityDataTypes.BYTE, (byte) 0), // FIXED billboard
                new EntityData<>(23, EntityDataTypes.ITEMSTACK, item),
                new EntityData<>(24, EntityDataTypes.BYTE, (byte) 8) // FIXED display transform
        );
        return new WrapperPlayServerEntityMetadata(itemEntityIds[index], metadata);
    }

    private WrapperPlayServerSpawnEntity buildTextSpawnPacket() {
        Vector3d pos = compact
                ? computeOffsetPosition(0.0, -0.52, 0.07)
                : computeOffsetPosition(0.0, -0.31, 0.13);
        float yaw = toYaw(facing);
        return new WrapperPlayServerSpawnEntity(
                textEntityId,
                Optional.of(textEntityUuid),
                EntityTypes.TEXT_DISPLAY,
                pos,
                0f,
                yaw,
                yaw,
                0,
                Optional.empty()
        );
    }

    private WrapperPlayServerEntityMetadata buildTextMetaPacket(long trayCoins) {
        Component text = textFormatter.apply(trayCoins);
        float textScale = compact ? 0.20f : 0.32f;
        List<EntityData<?>> metadata = List.of(
                new EntityData<>(12, EntityDataTypes.VECTOR3F, new Vector3f(textScale, textScale, textScale)),
                new EntityData<>(15, EntityDataTypes.BYTE, (byte) 0), // FIXED billboard
                new EntityData<>(23, EntityDataTypes.ADV_COMPONENT, text),
                new EntityData<>(25, EntityDataTypes.INT, 0x66000000), // semi-transparent dark bg
                new EntityData<>(27, EntityDataTypes.BYTE, (byte) 0x01) // text shadow
        );
        return new WrapperPlayServerEntityMetadata(textEntityId, metadata);
    }

    private WrapperPlayServerDestroyEntities buildDestroyPacket(int pileCount, boolean includeText) {
        int size = pileCount + (includeText ? 1 : 0);
        int[] ids = new int[size];
        for (int i = 0; i < pileCount; i++) {
            ids[i] = itemEntityIds[i];
        }
        if (includeText) {
            ids[pileCount] = textEntityId;
        }
        return new WrapperPlayServerDestroyEntities(ids);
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
