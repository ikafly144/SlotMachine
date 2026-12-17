// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.util.Vector3d;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VirtualTrayDisplayTest {

    @Test
    void calculatePileCountScalesWithTrayCoins() {
        assertEquals(0, VirtualTrayDisplay.calculatePileCount(-10));
        assertEquals(0, VirtualTrayDisplay.calculatePileCount(0));
        assertEquals(1, VirtualTrayDisplay.calculatePileCount(1));
        assertEquals(1, VirtualTrayDisplay.calculatePileCount(25));
        assertEquals(2, VirtualTrayDisplay.calculatePileCount(26));
        assertEquals(2, VirtualTrayDisplay.calculatePileCount(80));
        assertEquals(3, VirtualTrayDisplay.calculatePileCount(81));
        assertEquals(3, VirtualTrayDisplay.calculatePileCount(180));
        assertEquals(4, VirtualTrayDisplay.calculatePileCount(181));
        assertEquals(4, VirtualTrayDisplay.calculatePileCount(350));
        assertEquals(5, VirtualTrayDisplay.calculatePileCount(351));
        assertEquals(5, VirtualTrayDisplay.calculatePileCount(10_000));
    }

    @Test
    void calculateItemScaleScalesMonotonically() {
        assertEquals(0.0f, VirtualTrayDisplay.calculateItemScale(0));
        float s1 = VirtualTrayDisplay.calculateItemScale(10);
        float s2 = VirtualTrayDisplay.calculateItemScale(100);
        float s3 = VirtualTrayDisplay.calculateItemScale(250);
        float s4 = VirtualTrayDisplay.calculateItemScale(500);
        assertTrue(s1 > 0f && s1 < s2 && s2 < s3 && s3 < s4);
    }

    @Test
    void computeOffsetPositionProjectsCorrectlyForAllHorizontalFacings() {
        double eps = 1e-6;

        // SOUTH: normal = (0, 0, +1), right = (+1, 0, 0)
        VirtualTrayDisplay south = new VirtualTrayDisplay(10, 64, 20, BlockFace.SOUTH);
        Vector3d southPos = south.computeOffsetPosition(0.1, -0.4, 0.1);
        assertEquals(10.5 + 0.1, southPos.getX(), eps);
        assertEquals(64.5 - 0.4, southPos.getY(), eps);
        assertEquals(20.5 - 0.4375 + 0.1, southPos.getZ(), eps);

        // NORTH: normal = (0, 0, -1), right = (-1, 0, 0)
        VirtualTrayDisplay north = new VirtualTrayDisplay(10, 64, 20, BlockFace.NORTH);
        Vector3d northPos = north.computeOffsetPosition(0.1, -0.4, 0.1);
        assertEquals(10.5 - 0.1, northPos.getX(), eps);
        assertEquals(64.5 - 0.4, northPos.getY(), eps);
        assertEquals(20.5 + 0.4375 - 0.1, northPos.getZ(), eps);

        // EAST: normal = (+1, 0, 0), right = (0, 0, -1)
        VirtualTrayDisplay east = new VirtualTrayDisplay(10, 64, 20, BlockFace.EAST);
        Vector3d eastPos = east.computeOffsetPosition(0.1, -0.4, 0.1);
        assertEquals(10.5 - 0.4375 + 0.1, eastPos.getX(), eps);
        assertEquals(64.5 - 0.4, eastPos.getY(), eps);
        assertEquals(20.5 - 0.1, eastPos.getZ(), eps);

        // WEST: normal = (-1, 0, 0), right = (0, 0, +1)
        VirtualTrayDisplay west = new VirtualTrayDisplay(10, 64, 20, BlockFace.WEST);
        Vector3d westPos = west.computeOffsetPosition(0.1, -0.4, 0.1);
        assertEquals(10.5 + 0.4375 - 0.1, westPos.getX(), eps);
        assertEquals(64.5 - 0.4, westPos.getY(), eps);
        assertEquals(20.5 + 0.1, westPos.getZ(), eps);
    }
}
