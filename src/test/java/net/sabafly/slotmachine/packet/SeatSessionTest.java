// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import net.sabafly.slotmachine.listener.SeatListener;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SeatSessionTest {

    @Test
    void detectsMovementBeyondThreshold() {
        VirtualSeatManager.SeatSession session = new VirtualSeatManager.SeatSession(
                UUID.randomUUID(),
                UUID.randomUUID(),
                100,
                "world",
                10,
                65,
                20,
                BlockFace.SOUTH,
                10.5,
                64.0,
                21.5
        );

        assertFalse(session.hasMovedBeyond(10.5, 64.0, 21.5, SeatListener.MOVE_DISMOUNT_DISTANCE_SQUARED));
        assertFalse(session.hasMovedBeyond(10.7, 64.0, 21.6, SeatListener.MOVE_DISMOUNT_DISTANCE_SQUARED));
        assertTrue(session.hasMovedBeyond(11.0, 64.0, 21.5, SeatListener.MOVE_DISMOUNT_DISTANCE_SQUARED));
        assertTrue(session.hasMovedBeyond(10.5, 64.5, 21.5, SeatListener.MOVE_DISMOUNT_DISTANCE_SQUARED));
        assertTrue(session.hasMovedBeyond(null, SeatListener.MOVE_DISMOUNT_DISTANCE_SQUARED));
    }
}
