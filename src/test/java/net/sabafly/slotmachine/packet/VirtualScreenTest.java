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
}
