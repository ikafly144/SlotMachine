// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import com.github.retrooper.packetevents.util.Vector3d;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VirtualScreenTest {

    @Test
    void invisibleItemFrameRaycastMatchesRenderedSurfaceAtShallowAngle() {
        VirtualScreen invisibleScreen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, false, false, null
        );
        VirtualScreen visibleScreen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, true, false, null
        );

        double targetX = 0.5;
        double targetY = 64.5;
        double targetZ = 0.5 - VirtualScreen.INVISIBLE_FRAME_PLANE_OFFSET;
        double eyeX = targetX + 1.0;
        double eyeY = targetY;
        double eyeZ = targetZ + 1.0;

        int[] invisibleHit = invisibleScreen.raycastPixel(eyeX, eyeY, eyeZ, -1.0, 0.0, -1.0);
        assertNotNull(invisibleHit);
        assertEquals(64, invisibleHit[0], "Invisible frame shallow-angle ray aimed at center must hit px=64");
        assertEquals(64, invisibleHit[1], "Invisible frame shallow-angle ray aimed at center must hit py=64");

        int[] visibleHit = visibleScreen.raycastPixel(eyeX, eyeY, eyeZ, -1.0, 0.0, -1.0);
        assertNotNull(visibleHit);
        assertTrue(visibleHit[0] > invisibleHit[0] + 4,
                "Visible frame plane sits further forward than invisible frame plane");
    }

    @Test
    void seatedEyePositionRaycastsDeadCenterWhenLookingStraightAtScreen() {
        VirtualScreen screen = new VirtualScreen(
                UUID.randomUUID(), "world", 10, 64, 20, BlockFace.SOUTH, false, false, null
        );
        Vector3d seatEye = VirtualSeatManager.computeSeatEyePosition(screen);
        assertEquals(10.5, seatEye.x, 1e-6);
        assertEquals(64.5, seatEye.y, 1e-6);
        assertEquals(20.5 - VirtualScreen.INVISIBLE_FRAME_PLANE_OFFSET + VirtualSeatManager.SEAT_FORWARD_DISTANCE,
                seatEye.z, 1e-6);

        // Looking straight north (-Z) from the virtual seat hits exact screen center (64, 64)
        int[] centerHit = screen.raycastPixel(seatEye.x, seatEye.y, seatEye.z, 0.0, 0.0, -1.0);
        assertNotNull(centerHit);
        assertEquals(64, centerHit[0]);
        assertEquals(64, centerHit[1]);
    }

    @Test
    void computeDirtyRectReturnsNullWhenUnchangedAndMinimalBoundingBoxWhenModified() {
        byte[] prev = new byte[128 * 128];
        byte[] next = new byte[128 * 128];
        assertNull(VirtualScreen.computeDirtyRect(prev, next), "Identical buffers must produce null dirty rect");

        // Single pixel change at (42, 77)
        next[77 * 128 + 42] = 12;
        VirtualScreen.DirtyRect single = VirtualScreen.computeDirtyRect(prev, next);
        assertNotNull(single);
        assertEquals(42, single.x());
        assertEquals(77, single.y());
        assertEquals(1, single.width());
        assertEquals(1, single.height());
        assertArrayEquals(new byte[]{12}, single.data());

        // Second pixel change at (45, 79) -> 4x3 bounding box covering (42..45, 77..79)
        next[79 * 128 + 45] = 34;
        VirtualScreen.DirtyRect box = VirtualScreen.computeDirtyRect(prev, next);
        assertNotNull(box);
        assertEquals(42, box.x());
        assertEquals(77, box.y());
        assertEquals(4, box.width());
        assertEquals(3, box.height());
        assertEquals(12, box.data().length);
        assertEquals(12, box.data()[0]);             // (42, 77) -> local (0, 0)
        assertEquals(34, box.data()[2 * 4 + 3]);     // (45, 79) -> local (3, 2)
    }

    @Test
    void poseVisibilityCheckDistinguishesFrontFovBehindPlayerBackOfMachineAndDistance() {
        // Screen at (0.5, 64.5, 0.5) facing SOUTH (+Z)
        VirtualScreen screen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, false, false, null
        );
        UUID playerId = UUID.randomUUID();

        // Standing 5 blocks in front (+Z) looking NORTH (-Z) directly at screen -> viewing
        VirtualScreenManager.PlayerPose facingScreen = new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, 5.5, 0.0, 0.0, -1.0
        );
        assertTrue(VirtualScreenManager.isPoseViewingScreen(facingScreen, screen));

        // Standing 5 blocks in front (+Z) looking SOUTH (+Z) away from screen -> NOT viewing
        VirtualScreenManager.PlayerPose lookingAway = new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, 5.5, 0.0, 0.0, 1.0
        );
        assertFalse(VirtualScreenManager.isPoseViewingScreen(lookingAway, screen));

        // Standing 5 blocks behind the machine (-Z) looking SOUTH (+Z) toward its back -> NOT viewing
        VirtualScreenManager.PlayerPose behindScreen = new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, -4.5, 0.0, 0.0, 1.0
        );
        assertFalse(VirtualScreenManager.isPoseViewingScreen(behindScreen, screen));

        // Standing 60 blocks away (>48m max view distance) looking directly at screen -> NOT viewing
        VirtualScreenManager.PlayerPose tooFar = new VirtualScreenManager.PlayerPose(
                playerId, "world", 0.5, 64.5, 60.5, 0.0, 0.0, -1.0
        );
        assertFalse(VirtualScreenManager.isPoseViewingScreen(tooFar, screen));

        // Different world -> NOT viewing
        VirtualScreenManager.PlayerPose otherWorld = new VirtualScreenManager.PlayerPose(
                playerId, "world_nether", 0.5, 64.5, 5.5, 0.0, 0.0, -1.0
        );
        assertFalse(VirtualScreenManager.isPoseViewingScreen(otherWorld, screen));
    }

    @Test
    void poseVisibilityUsesRenderedPlaneOffsetForShallowFrontAngles() {
        // Invisible screen at (0, 64, 0) facing SOUTH (+Z): rendered plane sits at z = 0.5 - 0.492 = 0.008
        VirtualScreen screen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, false, false, null
        );
        UUID playerId = UUID.randomUUID();
        // Eye at (2.5, 64.5, 0.1) looking directly toward screen center (0.5, 64.5, 0.5)
        double dx = 0.5 - 2.5;
        double dz = 0.5 - 0.1;
        double len = Math.hypot(dx, dz);
        VirtualScreenManager.PlayerPose shallowFront = new VirtualScreenManager.PlayerPose(
                playerId, "world", 2.5, 64.5, 0.1, dx / len, 0.0, dz / len
        );
        assertTrue(VirtualScreenManager.isPoseViewingScreen(shallowFront, screen),
                "Player on the front side of the offset invisible frame plane must be counted as viewing");
    }

    @Test
    void illusionAndPachinkoUseGlowingFramesWhileCountersDoNot() {
        var illusion = new net.sabafly.slotmachine.slot.illusion.IllusionMachineType();
        var pachinko = new net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType(() -> 5);
        var prize = new net.sabafly.slotmachine.slot.counter.PrizeCounterMachineType();
        var exchange = new net.sabafly.slotmachine.slot.counter.ExchangeBoothMachineType();

        assertTrue(illusion.glowingFrame(), "Illusion should use a glowing item frame");
        assertTrue(pachinko.glowingFrame(), "Pachinko should use a glowing item frame");
        assertFalse(prize.glowingFrame(), "Prize counter should use a normal item frame");
        assertFalse(exchange.glowingFrame(), "Exchange booth should use a normal item frame");

        VirtualScreen glowScreen = new VirtualScreen(
                java.util.UUID.randomUUID(), "world", 0, 64, 0,
                org.bukkit.block.BlockFace.NORTH, false, illusion.glowingFrame(), null
        );
        assertTrue(glowScreen.isGlowing());
    }
}
