// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Centralized runtime ID allocator for packet-only virtual entities and virtual maps.
 * <ul>
 *     <li>Entity IDs are allocated from the server's authoritative counter via
 *     {@link org.bukkit.UnsafeValues#nextEntityId(World)} to avoid colliding with real
 *     entities or other packet-entity plugins.</li>
 *     <li>Map IDs are allocated from a randomized negative range per server boot
 *     ({@code -100_000_000} .. {@code -1_000_000}, counting downward) and recycled when
 *     virtual screens are destroyed or unloaded, keeping them disjoint from vanilla maps
 *     ({@code >= 0}) and common map libraries.</li>
 * </ul>
 */
public final class VirtualIdAllocator {
    static final int MAP_ID_INITIAL_MIN = -100_000_000;
    static final int MAP_ID_INITIAL_MAX = -1_000_000;
    static final int MAP_ID_RANGE_MIN = -2_000_000_000;
    static final int MAP_ID_RANGE_MAX = -1_000_000;

    // Used only in headless unit tests or if no Bukkit World is loaded yet
    private static final AtomicInteger FALLBACK_ENTITY_ID = new AtomicInteger(1_900_000_000);
    private static final MapIdPool DEFAULT_MAP_ID_POOL = new MapIdPool(
            ThreadLocalRandom.current().nextInt(MAP_ID_INITIAL_MIN, MAP_ID_INITIAL_MAX)
    );

    private VirtualIdAllocator() {
    }

    @SuppressWarnings("deprecation")
    public static int nextEntityId(@Nullable World world) {
        if (Bukkit.getServer() != null) {
            World target = world;
            if (target == null) {
                List<World> worlds = Bukkit.getWorlds();
                if (!worlds.isEmpty()) {
                    target = worlds.getFirst();
                }
            }
            if (target != null) {
                return Bukkit.getUnsafe().nextEntityId(target);
            }
        }
        return FALLBACK_ENTITY_ID.incrementAndGet();
    }

    public static int nextEntityId(@Nullable String worldName) {
        World world = null;
        if (Bukkit.getServer() != null && worldName != null && !worldName.isEmpty()) {
            world = Bukkit.getWorld(worldName);
        }
        return nextEntityId(world);
    }

    public static int allocateMapId() {
        return DEFAULT_MAP_ID_POOL.allocate();
    }

    public static void releaseMapId(int mapId) {
        DEFAULT_MAP_ID_POOL.release(mapId);
    }

    static final class MapIdPool {
        private final Object lock = new Object();
        private final Set<Integer> inUse = new HashSet<>();
        private final Deque<Integer> freeIds = new ArrayDeque<>();
        private int cursor;

        MapIdPool(int initialCursor) {
            if (initialCursor < MAP_ID_RANGE_MIN || initialCursor > MAP_ID_RANGE_MAX) {
                throw new IllegalArgumentException("initialCursor out of range: " + initialCursor);
            }
            this.cursor = initialCursor;
        }

        int allocate() {
            synchronized (lock) {
                while (!freeIds.isEmpty()) {
                    int recycled = freeIds.removeFirst();
                    if (inUse.add(recycled)) {
                        return recycled;
                    }
                }
                int maxAttempts = (MAP_ID_RANGE_MAX - MAP_ID_RANGE_MIN) + 1;
                for (int attempt = 0; attempt < maxAttempts; attempt++) {
                    int candidate = cursor;
                    cursor = (cursor <= MAP_ID_RANGE_MIN) ? MAP_ID_RANGE_MAX : cursor - 1;
                    if (inUse.add(candidate)) {
                        return candidate;
                    }
                }
                throw new IllegalStateException("Exhausted virtual map ID pool");
            }
        }

        boolean release(int mapId) {
            synchronized (lock) {
                if (!inUse.remove(mapId)) {
                    return false;
                }
                freeIds.addLast(mapId);
                return true;
            }
        }

        int activeCount() {
            synchronized (lock) {
                return inUse.size();
            }
        }
    }
}
