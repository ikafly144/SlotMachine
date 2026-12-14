// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import net.kyori.adventure.text.Component;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class VirtualIdAllocatorTest {

    @Test
    void allocatesNegativeMapIdsAndRecyclesOnReleaseWithoutDuplicates() {
        VirtualIdAllocator.MapIdPool pool = new VirtualIdAllocator.MapIdPool(-5_000_000);

        int id1 = pool.allocate();
        int id2 = pool.allocate();
        int id3 = pool.allocate();

        assertEquals(-5_000_000, id1);
        assertEquals(-5_000_001, id2);
        assertEquals(-5_000_002, id3);
        assertTrue(id1 < 0 && id2 < 0 && id3 < 0);
        assertEquals(3, pool.activeCount());

        // Releasing an unmanaged ID is ignored
        assertFalse(pool.release(42));
        assertFalse(pool.release(-9_999_999));

        // Release id2 once; second release is a no-op
        assertTrue(pool.release(id2));
        assertFalse(pool.release(id2));
        assertEquals(2, pool.activeCount());

        // Next allocation recycles id2, then resumes downward sequence
        assertEquals(id2, pool.allocate());
        assertEquals(-5_000_003, pool.allocate());
        assertEquals(4, pool.activeCount());
    }

    @Test
    void wrapsAroundMinRangeWithoutCollidingWithActiveIds() {
        VirtualIdAllocator.MapIdPool pool = new VirtualIdAllocator.MapIdPool(VirtualIdAllocator.MAP_ID_RANGE_MIN + 1);

        int a = pool.allocate();
        int b = pool.allocate();
        int c = pool.allocate();

        assertEquals(VirtualIdAllocator.MAP_ID_RANGE_MIN + 1, a);
        assertEquals(VirtualIdAllocator.MAP_ID_RANGE_MIN, b);
        assertEquals(VirtualIdAllocator.MAP_ID_RANGE_MAX, c);
    }

    @Test
    void concurrentAllocateAndReleaseNeverProducesDuplicateActiveIds() throws Exception {
        VirtualIdAllocator.MapIdPool pool = new VirtualIdAllocator.MapIdPool(-10_000_000);
        Set<Integer> globallyActive = ConcurrentHashMap.newKeySet();

        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                tasks.add(() -> {
                    int[] held = new int[32];
                    for (int round = 0; round < 50; round++) {
                        for (int i = 0; i < held.length; i++) {
                            int id = pool.allocate();
                            assertTrue(id <= VirtualIdAllocator.MAP_ID_RANGE_MAX && id >= VirtualIdAllocator.MAP_ID_RANGE_MIN);
                            assertTrue(globallyActive.add(id), "Duplicate active mapId allocated: " + id);
                            held[i] = id;
                        }
                        for (int id : held) {
                            assertTrue(globallyActive.remove(id));
                            assertTrue(pool.release(id));
                        }
                    }
                    return null;
                });
            }
            List<Future<Void>> futures = executor.invokeAll(tasks);
            for (Future<Void> f : futures) {
                f.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(0, pool.activeCount());
        assertTrue(globallyActive.isEmpty());
    }

    @Test
    void defaultAllocatorAndVirtualScreenLifecycleProduceUniqueNegativeMapIdsAndUniqueEntityIds() {
        Set<Integer> entityIds = new HashSet<>();
        for (int i = 0; i < 20; i++) {
            assertTrue(entityIds.add(VirtualIdAllocator.nextEntityId("world")));
        }

        VirtualScreen screen1 = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.NORTH, false, false,
                c -> Component.empty(), false, true
        );
        VirtualScreen screen2 = new VirtualScreen(
                UUID.randomUUID(), "world", 1, 64, 0, BlockFace.NORTH, false, false,
                c -> Component.empty(), false, true
        );

        assertTrue(screen1.getMapId() < 0, "VirtualScreen mapId must be negative");
        assertTrue(screen2.getMapId() < 0, "VirtualScreen mapId must be negative");
        assertNotEquals(screen1.getMapId(), screen2.getMapId());
        assertNotEquals(screen1.getEntityId(), screen2.getEntityId());

        int releasedMapId = screen1.getMapId();
        // Idempotent release: calling twice must not enqueue twice
        screen1.release();
        screen1.release();

        VirtualScreen screen3 = new VirtualScreen(
                UUID.randomUUID(), "world", 2, 64, 0, BlockFace.NORTH, false, false,
                c -> Component.empty(), false, true
        );
        VirtualScreen screen4 = new VirtualScreen(
                UUID.randomUUID(), "world", 3, 64, 0, BlockFace.NORTH, false, false,
                c -> Component.empty(), false, true
        );

        assertEquals(releasedMapId, screen3.getMapId(), "Next screen should recycle released mapId");
        assertNotEquals(screen3.getMapId(), screen4.getMapId(), "Double release must never hand out same mapId twice");

        screen2.release();
        screen3.release();
        screen4.release();
    }
}
