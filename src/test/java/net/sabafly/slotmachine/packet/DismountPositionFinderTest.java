// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DismountPositionFinderTest {

    private record BlockKey(int x, int y, int z) {
    }

    private static final class FakeWorldProbe implements DismountPositionFinder.BlockProbe {
        private final Map<BlockKey, Double> solidTopOffsets = new HashMap<>();
        private final Set<BlockKey> hazardous = new HashSet<>();
        private final Set<Long> unloadedColumns = new HashSet<>();

        void setFullBlock(int x, int y, int z) {
            solidTopOffsets.put(new BlockKey(x, y, z), 1.0);
        }

        void setPartialBlock(int x, int y, int z, double topOffset) {
            solidTopOffsets.put(new BlockKey(x, y, z), topOffset);
        }

        void setHazard(int x, int y, int z) {
            hazardous.add(new BlockKey(x, y, z));
        }

        void setFloorPlane(int minX, int maxX, int minZ, int maxZ, int y) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    setFullBlock(x, y, z);
                }
            }
        }

        void markUnloaded(int x, int z) {
            unloadedColumns.add((((long) x) << 32) | (z & 0xffffffffL));
        }

        @Override
        public boolean isLoaded(int x, int z) {
            return !unloadedColumns.contains((((long) x) << 32) | (z & 0xffffffffL));
        }

        @Override
        public boolean isPassable(int x, int y, int z) {
            return !solidTopOffsets.containsKey(new BlockKey(x, y, z));
        }

        @Override
        public boolean isHazardous(int x, int y, int z) {
            return hazardous.contains(new BlockKey(x, y, z));
        }

        @Override
        public double supportTopOffset(int x, int y, int z) {
            return solidTopOffsets.getOrDefault(new BlockKey(x, y, z), Double.NaN);
        }
    }

    @Test
    void choosesOneBlockInFrontOfScreenOnFlatFloor() {
        FakeWorldProbe world = new FakeWorldProbe();
        // Screen at (10, 65, 20) facing SOUTH (+Z), floor at y=63
        world.setFloorPlane(8, 12, 18, 24, 63);

        DismountPositionFinder.Position pos = DismountPositionFinder.findSafePosition(10, 65, 20, BlockFace.SOUTH, world);

        assertNotNull(pos);
        assertEquals(10.5, pos.x(), 1e-6);
        assertEquals(64.0, pos.y(), 1e-6);
        assertEquals(21.5, pos.z(), 1e-6);
    }

    @Test
    void respectsBottomSlabAndCarpetHeight() {
        FakeWorldProbe world = new FakeWorldProbe();
        // Screen at (0, 65, 0) facing NORTH (-Z) -> front is (0, *, -1)
        world.setFullBlock(0, 63, -1);
        world.setPartialBlock(0, 64, -1, 0.5); // bottom slab

        DismountPositionFinder.Position slabPos = DismountPositionFinder.findSafePosition(0, 65, 0, BlockFace.NORTH, world);
        assertNotNull(slabPos);
        assertEquals(0.5, slabPos.x(), 1e-6);
        assertEquals(64.5, slabPos.y(), 1e-6);
        assertEquals(-0.5, slabPos.z(), 1e-6);

        // Carpet in a 2-block high room (ceiling at y=66 should still allow standing on y=64.0625)
        FakeWorldProbe carpetWorld = new FakeWorldProbe();
        carpetWorld.setFullBlock(0, 63, -1);
        carpetWorld.setPartialBlock(0, 64, -1, 0.0625);
        carpetWorld.setFullBlock(0, 66, -1);

        DismountPositionFinder.Position carpetPos = DismountPositionFinder.findSafePosition(0, 65, 0, BlockFace.NORTH, carpetWorld);
        assertNotNull(carpetPos);
        assertEquals(64.0625, carpetPos.y(), 1e-6);
    }

    @Test
    void fallsBackToScreenColumnInNarrowAisle() {
        FakeWorldProbe world = new FakeWorldProbe();
        // Screen at (5, 65, 5) facing EAST (+X) -> front is (6, *, 5) which is a solid wall
        world.setFloorPlane(4, 7, 4, 6, 63);
        world.setFullBlock(6, 64, 5);
        world.setFullBlock(6, 65, 5);

        DismountPositionFinder.Position pos = DismountPositionFinder.findSafePosition(5, 65, 5, BlockFace.EAST, world);

        assertNotNull(pos);
        assertEquals(5.5, pos.x(), 1e-6);
        assertEquals(64.0, pos.y(), 1e-6);
        assertEquals(5.5, pos.z(), 1e-6);
    }

    @Test
    void skipsInsufficientCeilingClearanceAndHazards() {
        FakeWorldProbe world = new FakeWorldProbe();
        // Screen at (0, 65, 0) facing WEST (-X)
        // Front (-1, 0): low ceiling at y=65 (only 1 block headroom above y=63 floor)
        world.setFullBlock(-1, 63, 0);
        world.setFullBlock(-1, 65, 0);
        // Screen column (0, 0): lava at y=64
        world.setFullBlock(0, 63, 0);
        world.setHazard(0, 64, 0);
        // Two blocks forward (-2, 0): safe
        world.setFullBlock(-2, 63, 0);

        DismountPositionFinder.Position pos = DismountPositionFinder.findSafePosition(0, 65, 0, BlockFace.WEST, world);

        assertNotNull(pos);
        assertEquals(-1.5, pos.x(), 1e-6);
        assertEquals(64.0, pos.y(), 1e-6);
        assertEquals(0.5, pos.z(), 1e-6);
    }

    @Test
    void returnsNullWhenNoSafePositionExists() {
        FakeWorldProbe world = new FakeWorldProbe();
        // Empty void, no floor anywhere
        DismountPositionFinder.Position pos = DismountPositionFinder.findSafePosition(0, 65, 0, BlockFace.SOUTH, world);
        assertNull(pos);
    }

    @Test
    void skipsUnloadedColumns() {
        FakeWorldProbe world = new FakeWorldProbe();
        world.setFloorPlane(-2, 2, -2, 2, 63);
        world.markUnloaded(0, 1); // front column unloaded

        DismountPositionFinder.Position pos = DismountPositionFinder.findSafePosition(0, 65, 0, BlockFace.SOUTH, world);
        assertNotNull(pos);
        assertEquals(0.5, pos.x(), 1e-6);
        assertEquals(64.0, pos.y(), 1e-6);
        assertEquals(0.5, pos.z(), 1e-6);
    }
}
