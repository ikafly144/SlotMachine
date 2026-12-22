// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.database;

import net.sabafly.slotmachine.slot.MachineRecord;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface MachineRepository {
    record ChunkCoord(String worldName, int chunkX, int chunkZ) {
        public static long pack(int chunkX, int chunkZ) {
            return (((long) chunkX) << 32) | (chunkZ & 0xFFFFFFFFL);
        }

        public static int unpackX(long packed) {
            return (int) (packed >> 32);
        }

        public static int unpackZ(long packed) {
            return (int) packed;
        }

        public long packed() {
            return pack(chunkX, chunkZ);
        }
    }

    List<MachineRecord> findAll();

    List<MachineRecord> findByChunk(String worldName, int chunkX, int chunkZ);

    default List<MachineRecord> findByChunks(Collection<ChunkCoord> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return List.of();
        }
        Set<ChunkCoord> unique = new LinkedHashSet<>();
        for (ChunkCoord chunk : chunks) {
            if (chunk != null && chunk.worldName() != null) {
                unique.add(chunk);
            }
        }
        if (unique.isEmpty()) {
            return List.of();
        }
        List<MachineRecord> records = new ArrayList<>();
        for (ChunkCoord coord : unique) {
            records.addAll(findByChunk(coord.worldName(), coord.chunkX(), coord.chunkZ()));
        }
        return records;
    }

    List<ChunkCoord> findOccupiedChunks();

    Optional<MachineRecord> findById(UUID id);

    boolean existsAt(String worldName, int x, int y, int z);

    default boolean existsOccupying(String worldName, int x, int y, int z) {
        return existsAt(worldName, x, y, z);
    }

    void save(MachineRecord record);

    default void saveAll(List<MachineRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        for (MachineRecord record : records) {
            save(record);
        }
    }

    void delete(UUID id);

    boolean deleteById(UUID id);
}
