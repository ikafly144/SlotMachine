// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.packet;

import org.bukkit.block.BlockFace;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VirtualSeatManagerTest {

    private static Plugin dummyPlugin() {
        return (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(),
                new Class<?>[]{Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "SlotMachine";
                    case "isEnabled" -> false;
                    default -> null;
                }
        );
    }

    private static VirtualSeatManager.SeatSession session(UUID playerId, UUID machineId) {
        return new VirtualSeatManager.SeatSession(
                playerId,
                machineId,
                1001,
                "world",
                10,
                65,
                20,
                BlockFace.SOUTH,
                10.5,
                64.0,
                21.5
        );
    }

    @Test
    void isOccupiedByOtherReturnsFalseWhenUnoccupiedOrSamePlayer() {
        Set<UUID> online = new HashSet<>();
        UUID occupant = UUID.randomUUID();
        UUID machineId = UUID.randomUUID();
        online.add(occupant);

        VirtualSeatManager manager = new VirtualSeatManager(dummyPlugin(), online::contains);
        assertFalse(manager.isOccupiedByOther(machineId, occupant));
        assertFalse(manager.isOccupiedByOther(null, occupant));
        assertFalse(manager.isOccupiedByOther(machineId, null));

        manager.putSessionForTest(session(occupant, machineId));
        assertFalse(manager.isOccupiedByOther(machineId, occupant));
        assertNotNull(manager.getSessionForMachine(machineId));
    }

    @Test
    void isOccupiedByOtherReturnsTrueForOnlineOccupantAndPreservesSession() {
        Set<UUID> online = new HashSet<>();
        UUID occupant = UUID.randomUUID();
        UUID bystander = UUID.randomUUID();
        UUID machineId = UUID.randomUUID();
        online.add(occupant);
        online.add(bystander);

        VirtualSeatManager manager = new VirtualSeatManager(dummyPlugin(), online::contains);
        VirtualSeatManager.SeatSession seatSession = session(occupant, machineId);
        manager.putSessionForTest(seatSession);

        assertTrue(manager.isOccupiedByOther(machineId, bystander));
        assertEquals(seatSession, manager.getSessionForMachine(machineId));
        assertEquals(seatSession, manager.getSessionForPlayer(occupant));
    }

    @Test
    void isOccupiedByOtherClearsStaleSessionForOfflineOccupant() {
        Set<UUID> online = new HashSet<>();
        UUID offlineOccupant = UUID.randomUUID();
        UUID newPlayer = UUID.randomUUID();
        UUID machineId = UUID.randomUUID();
        online.add(newPlayer);

        VirtualSeatManager manager = new VirtualSeatManager(dummyPlugin(), online::contains);
        manager.putSessionForTest(session(offlineOccupant, machineId));

        assertFalse(manager.isOccupiedByOther(machineId, newPlayer));
        assertNull(manager.getSessionForMachine(machineId), "Stale machine session must be cleared");
        assertNull(manager.getSessionForPlayer(offlineOccupant), "Stale player session must be cleared");
    }
}
