// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.sabafly.slotmachine.database.DatabaseManager;
import net.sabafly.slotmachine.database.H2MachineRepository;
import net.sabafly.slotmachine.database.MachineRepository;
import net.sabafly.slotmachine.packet.VirtualScreenManager;
import net.sabafly.slotmachine.packet.VirtualSeatManager;
import net.sabafly.slotmachine.packet.VirtualSeatManagerTestAccess;
import net.sabafly.slotmachine.slot.MachineRecord;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.illusion.IllusionMachineType;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MachineServiceStartupBatchTest {

    private static final class CountingDatabaseManager extends DatabaseManager {
        private final AtomicInteger connectionCount = new AtomicInteger();
        private final AtomicInteger queryCount = new AtomicInteger();

        CountingDatabaseManager(String jdbcUrl) throws SQLException {
            super(jdbcUrl);
        }

        void resetCounters() {
            connectionCount.set(0);
            queryCount.set(0);
        }

        int getConnectionCount() {
            return connectionCount.get();
        }

        int getQueryCount() {
            return queryCount.get();
        }

        @Override
        public Connection getConnection() throws SQLException {
            if (connectionCount == null) {
                return super.getConnection();
            }
            connectionCount.incrementAndGet();
            Connection delegate = super.getConnection();
            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        Object result = method.invoke(delegate, args);
                        if ("prepareStatement".equals(method.getName()) && result instanceof PreparedStatement ps) {
                            return wrapPreparedStatement(ps);
                        }
                        return result;
                    }
            );
        }

        private PreparedStatement wrapPreparedStatement(PreparedStatement delegate) {
            return (PreparedStatement) Proxy.newProxyInstance(
                    PreparedStatement.class.getClassLoader(),
                    new Class<?>[]{PreparedStatement.class},
                    (proxy, method, args) -> {
                        if ("executeQuery".equals(method.getName())) {
                            queryCount.incrementAndGet();
                        }
                        return method.invoke(delegate, args);
                    }
            );
        }
    }

    private static Plugin dummyPlugin() {
        Logger logger = Logger.getLogger("SlotMachineStartupBatchTest");
        return (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(),
                new Class<?>[]{Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "SlotMachine";
                    case "namespace" -> "slotmachine";
                    case "getLogger" -> logger;
                    case "isEnabled" -> true;
                    default -> null;
                }
        );
    }

    private static Chunk dummyChunk(int x, int z) {
        return (Chunk) Proxy.newProxyInstance(
                Chunk.class.getClassLoader(),
                new Class<?>[]{Chunk.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getX" -> x;
                    case "getZ" -> z;
                    default -> null;
                }
        );
    }

    private static World dummyWorld(String name, Chunk[] loadedChunks) {
        return (World) Proxy.newProxyInstance(
                World.class.getClassLoader(),
                new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> name;
                    case "getLoadedChunks" -> loadedChunks;
                    default -> null;
                }
        );
    }

    private static MachineService createService(MachineRepository repo) {
        Plugin plugin = dummyPlugin();
        SlotMachineRegistry registry = new SlotMachineRegistry();
        registry.register(new IllusionMachineType());
        VirtualSeatManager seatManager = VirtualSeatManagerTestAccess.createSeatManager(plugin, id -> false);
        VirtualScreenManager screenManager = VirtualSeatManagerTestAccess.createScreenManager(
                plugin,
                (p, s, px, py, atk) -> {},
                seatManager
        );
        return new MachineService(
                plugin,
                null,
                null,
                repo,
                screenManager,
                null,
                null,
                null,
                null,
                null,
                registry
        );
    }

    private static MachineRecord recordAt(UUID id, String world, int x, int y, int z) {
        return new MachineRecord(
                id,
                world,
                x,
                y,
                z,
                "NORTH",
                true,
                false,
                IllusionMachineType.ID,
                3,
                0,
                0,
                0,
                0,
                null,
                new SlotStats()
        );
    }

    @Test
    void startupBatchesSingleBatchLoadedChunksAndDefersUnloadedChunks() throws Exception {
        String jdbcUrl = "jdbc:h2:mem:startup_batch_single_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (CountingDatabaseManager db = new CountingDatabaseManager(jdbcUrl)) {
            H2MachineRepository repo = new H2MachineRepository(db);
            int loadedOccupiedCount = 50;
            int unloadedOccupiedCount = 15;
            Set<UUID> expectedLoadedIds = new HashSet<>();
            Set<UUID> expectedDeferredIds = new HashSet<>();
            List<Chunk> loadedChunkList = new ArrayList<>();

            // Populate 50 occupied loaded chunks (including negative chunk coordinates and multiple machines per chunk)
            for (int i = 0; i < loadedOccupiedCount; i++) {
                int cx = i - 25;
                int cz = (i % 7) - 3;
                int blockX = (cx << 4) + (i % 16);
                int blockZ = (cz << 4) + ((i * 3) % 16);
                UUID id1 = UUID.randomUUID();
                repo.save(recordAt(id1, "world", blockX, 64, blockZ));
                expectedLoadedIds.add(id1);
                if (i % 10 == 0) {
                    UUID id2 = UUID.randomUUID();
                    repo.save(recordAt(id2, "world", blockX, 68, blockZ));
                    expectedLoadedIds.add(id2);
                }
                loadedChunkList.add(dummyChunk(cx, cz));
            }
            // Also add 20 loaded chunks with no machines
            for (int i = 0; i < 20; i++) {
                loadedChunkList.add(dummyChunk(500 + i, 500 + i));
            }
            // Populate 15 occupied unloaded chunks that must stay deferred
            for (int i = 0; i < unloadedOccupiedCount; i++) {
                int cx = 1000 + i;
                int cz = -1000 - i;
                UUID deferredId = UUID.randomUUID();
                repo.save(recordAt(deferredId, "world", cx << 4, 64, cz << 4));
                expectedDeferredIds.add(deferredId);
            }

            World world = dummyWorld("world", loadedChunkList.toArray(new Chunk[0]));

            // Baseline (before): 1 findOccupiedChunks() + C per-chunk findByChunk() calls = 1 + 50 = 51
            db.resetCounters();
            List<MachineRepository.ChunkCoord> occupied = repo.findOccupiedChunks();
            Set<Long> occupiedSet = new HashSet<>();
            for (MachineRepository.ChunkCoord coord : occupied) {
                if ("world".equals(coord.worldName())) {
                    occupiedSet.add(coord.packed());
                }
            }
            int unbatchedLoaded = 0;
            for (Chunk c : world.getLoadedChunks()) {
                if (occupiedSet.contains(MachineRepository.ChunkCoord.pack(c.getX(), c.getZ()))) {
                    unbatchedLoaded += repo.findByChunk("world", c.getX(), c.getZ()).size();
                }
            }
            assertEquals(expectedLoadedIds.size(), unbatchedLoaded);
            assertEquals(1 + loadedOccupiedCount, db.getConnectionCount(), "Unbatched startup borrows 1 + C connections");
            assertEquals(1 + loadedOccupiedCount, db.getQueryCount(), "Unbatched startup runs 1 + C SQL queries");

            // Batched (after): MachineService startup drops from 1 + C (51) to 2 connections & 2 SQL queries
            MachineService service = createService(repo);
            db.resetCounters();
            service.loadOccupiedChunkIndex();
            service.loadInitiallyLoadedChunks(List.of(world));

            assertEquals(2, db.getConnectionCount(), "Batched single-batch startup must borrow exactly 2 connections");
            assertEquals(2, db.getQueryCount(), "Batched single-batch startup must execute exactly 2 SQL queries");
            assertEquals(expectedLoadedIds.size(), service.getAllMachines().size());
            for (UUID id : expectedLoadedIds) {
                assertNotNull(service.getMachine(id), "Loaded chunk machine should be activated: " + id);
            }
            for (UUID id : expectedDeferredIds) {
                assertNull(service.getMachine(id), "Unloaded chunk machine must remain lazily deferred: " + id);
            }
        }
    }

    @Test
    void startupZeroLoadedOccupiedChunksSkipsFindByChunksConnection() throws Exception {
        String jdbcUrl = "jdbc:h2:mem:startup_batch_empty_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (CountingDatabaseManager db = new CountingDatabaseManager(jdbcUrl)) {
            H2MachineRepository repo = new H2MachineRepository(db);
            for (int i = 0; i < 20; i++) {
                repo.save(recordAt(UUID.randomUUID(), "world", (200 + i) << 4, 64, (200 + i) << 4));
            }
            Chunk[] emptyLoadedChunks = new Chunk[10];
            for (int i = 0; i < 10; i++) {
                emptyLoadedChunks[i] = dummyChunk(i, i);
            }
            World world = dummyWorld("world", emptyLoadedChunks);

            MachineService service = createService(repo);
            db.resetCounters();
            service.loadOccupiedChunkIndex();
            service.loadInitiallyLoadedChunks(List.of(world));

            assertEquals(1, db.getConnectionCount(), "Zero occupied loaded chunks must only borrow 1 connection for findOccupiedChunks");
            assertEquals(1, db.getQueryCount(), "Zero occupied loaded chunks must only execute 1 SQL query");
            assertTrue(service.getAllMachines().isEmpty());
        }
    }

    @Test
    void startupMicrobenchmark50To200OccupiedChunks() throws Exception {
        for (int chunkCount : new int[]{50, 200}) {
            String jdbcUrl = "jdbc:h2:mem:startup_bench_" + chunkCount + "_" + UUID.randomUUID()
                    + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
            try (CountingDatabaseManager db = new CountingDatabaseManager(jdbcUrl)) {
                H2MachineRepository repo = new H2MachineRepository(db);
                List<Chunk> loadedChunks = new ArrayList<>(chunkCount);
                for (int i = 0; i < chunkCount; i++) {
                    int cx = i - (chunkCount / 2);
                    int cz = i % 10;
                    repo.save(recordAt(UUID.randomUUID(), "world", (cx << 4) + 3, 64, (cz << 4) + 5));
                    loadedChunks.add(dummyChunk(cx, cz));
                }
                World world = dummyWorld("world", loadedChunks.toArray(new Chunk[0]));

                // Warmup
                for (int w = 0; w < 3; w++) {
                    runUnbatchedStartupQuery(repo, world);
                    runBatchedStartup(repo, world);
                }

                // Measure unbatched (before)
                db.resetCounters();
                long unbatchedStart = System.nanoTime();
                int unbatchedRecords = runUnbatchedStartupQuery(repo, world);
                long unbatchedNanos = System.nanoTime() - unbatchedStart;
                int unbatchedConnections = db.getConnectionCount();
                int unbatchedQueries = db.getQueryCount();

                // Measure batched (after)
                db.resetCounters();
                long batchedStart = System.nanoTime();
                int batchedRecords = runBatchedStartup(repo, world);
                long batchedNanos = System.nanoTime() - batchedStart;
                int batchedConnections = db.getConnectionCount();
                int batchedQueries = db.getQueryCount();

                int expectedBatches = (chunkCount + 99) / 100;
                assertEquals(chunkCount, unbatchedRecords);
                assertEquals(chunkCount, batchedRecords);
                assertEquals(1 + chunkCount, unbatchedConnections);
                assertEquals(1 + chunkCount, unbatchedQueries);
                assertEquals(2, batchedConnections, "Batched startup must reuse one connection for all chunk batches");
                assertEquals(1 + expectedBatches, batchedQueries, "Batched startup query count must equal 1 + ceil(C / 100)");

                System.out.printf(
                        "Startup benchmark (C=%d): unbatched=[conns=%d, queries=%d, %.2f ms] vs batched=[conns=%d, queries=%d, %.2f ms]%n",
                        chunkCount,
                        unbatchedConnections,
                        unbatchedQueries,
                        unbatchedNanos / 1_000_000.0,
                        batchedConnections,
                        batchedQueries,
                        batchedNanos / 1_000_000.0
                );
            }
        }
    }

    private static int runUnbatchedStartupQuery(MachineRepository repo, World world) {
        List<MachineRepository.ChunkCoord> occupied = repo.findOccupiedChunks();
        Set<Long> occupiedSet = new HashSet<>(occupied.size() * 2);
        for (MachineRepository.ChunkCoord coord : occupied) {
            if (world.getName().equals(coord.worldName())) {
                occupiedSet.add(coord.packed());
            }
        }
        int total = 0;
        for (Chunk c : world.getLoadedChunks()) {
            if (occupiedSet.contains(MachineRepository.ChunkCoord.pack(c.getX(), c.getZ()))) {
                total += repo.findByChunk(world.getName(), c.getX(), c.getZ()).size();
            }
        }
        return total;
    }

    private static int runBatchedStartup(MachineRepository repo, World world) {
        MachineService service = createService(repo);
        service.loadOccupiedChunkIndex();
        service.loadInitiallyLoadedChunks(List.of(world));
        return service.getAllMachines().size();
    }
}
