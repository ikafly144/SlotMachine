package net.sabafly.slotmachine.packet;

import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VirtualScreenTest {

    @Test
    void invisibleItemFrameRaycastMatchesRenderedSurfaceAtShallowAngle() {
        // Screen at block (0, 64, 0) facing SOUTH (+Z)
        // Invisible ItemFrame renders map at z = 0.5 - 0.492 = 0.008
        VirtualScreen invisibleScreen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, false, false, null
        );
        VirtualScreen visibleScreen = new VirtualScreen(
                UUID.randomUUID(), "world", 0, 64, 0, BlockFace.SOUTH, true, false, null
        );

        // Target exact center of rendered invisible map: (0.5, 64.5, 0.008)
        // Eye positioned at a shallow 45-degree angle to the right: (1.5, 64.5, 1.008)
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

        // Same ray against a visible frame (offset 0.4375) would intersect earlier and shift right (+7 px)
        int[] visibleHit = visibleScreen.raycastPixel(eyeX, eyeY, eyeZ, -1.0, 0.0, -1.0);
        assertNotNull(visibleHit);
        assertTrue(visibleHit[0] > invisibleHit[0] + 4,
                "Visible frame plane sits further forward than invisible frame plane");
    }
}
