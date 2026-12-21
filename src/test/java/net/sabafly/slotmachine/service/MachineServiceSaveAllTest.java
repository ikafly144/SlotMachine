// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.service;

import net.sabafly.slotmachine.database.DatabaseManager;
import net.sabafly.slotmachine.database.H2MachineRepository;
import net.sabafly.slotmachine.database.MachineRepository;
import net.sabafly.slotmachine.packet.VirtualScreen;
import net.sabafly.slotmachine.slot.MachineRecord;
import net.sabafly.slotmachine.slot.SlotMachineType;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.SlotStatus;
import net.sabafly.slotmachine.slot.illusion.IllusionEngine;
import net.sabafly.slotmachine.slot.illusion.IllusionMachineType;
import net.sabafly.slotmachine.slot.illusion.IllusionRamData;
import net.sabafly.slotmachine.slot.illusion.IllusionVariant;
import org.bukkit.block.BlockFace;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class MachineServiceSaveAllTest {

    private static Plugin dummyPlugin() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.OFF);
        return (Plugin) Proxy.newProxyInstance(
                Plugin.class.getClassLoader(),
                new Class<?>[]{Plugin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "SlotMachine";
                    case "getLogger" -> logger;
                    default -> null;
                }
        );
    }

    private static final class RecordingRepository implements MachineRepository {
        final Map<UUID, MachineRecord> stored = new ConcurrentHashMap<>();
        final AtomicInteger singleSaveCalls = new AtomicInteger();
        final AtomicInteger batchSaveCalls = new AtomicInteger();
        final List<List<MachineRecord>> batchHistory = Collections.synchronizedList(new ArrayList<>());
        volatile Consumer<List<MachineRecord>> onSaveAll;
        volatile Consumer<MachineRecord> onSave;

        @Override
        public List<MachineRecord> findAll() {
            return new ArrayList<>(stored.values());
        }

        @Override
        public List<MachineRecord> findByChunk(String worldName, int chunkX, int chunkZ) {
            return List.of();
        }

        @Override
        public List<ChunkCoord> findOccupiedChunks() {
            return List.of();
        }

        @Override
        public Optional<MachineRecord> findById(UUID id) {
            return Optional.ofNullable(stored.get(id));
        }

        @Override
        public boolean existsAt(String worldName, int x, int y, int z) {
            return false;
        }

        @Override
        public void save(MachineRecord record) {
            singleSaveCalls.incrementAndGet();
            if (onSave != null) {
                onSave.accept(record);
            }
            stored.put(record.id(), record);
        }

        @Override
        public void saveAll(List<MachineRecord> records) {
            batchSaveCalls.incrementAndGet();
            batchHistory.add(List.copyOf(records));
            if (onSaveAll != null) {
                onSaveAll.accept(records);
            }
            for (MachineRecord r : records) {
                stored.put(r.id(), r);
            }
        }

        @Override
        public void delete(UUID id) {
            stored.remove(id);
        }

        @Override
        public boolean deleteById(UUID id) {
            return stored.remove(id) != null;
        }
    }

    private static final class CountingDatabaseManager extends DatabaseManager {
        final AtomicInteger connectionsBorrowed = new AtomicInteger();
        final AtomicInteger sqlExecutions = new AtomicInteger();
        final AtomicInteger batchRows = new AtomicInteger();

        CountingDatabaseManager(String jdbcUrl) throws SQLException {
            super(jdbcUrl);
        }

        void resetCounters() {
            connectionsBorrowed.set(0);
            sqlExecutions.set(0);
            batchRows.set(0);
        }

        @Override
        public Connection getConnection() throws SQLException {
            Connection real = super.getConnection();
            if (connectionsBorrowed == null) {
                return real;
            }
            connectionsBorrowed.incrementAndGet();
            return (Connection) Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        Object res = method.invoke(real, args);
                        if ("prepareStatement".equals(method.getName()) && res instanceof PreparedStatement ps) {
                            return wrapPreparedStatement(ps);
                        }
                        return res;
                    }
            );
        }

        private PreparedStatement wrapPreparedStatement(PreparedStatement real) {
            return (PreparedStatement) Proxy.newProxyInstance(
                    PreparedStatement.class.getClassLoader(),
                    new Class<?>[]{PreparedStatement.class},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "executeUpdate", "executeBatch" -> sqlExecutions.incrementAndGet();
                            case "addBatch" -> batchRows.incrementAndGet();
                            default -> {}
                        }
                        return method.invoke(real, args);
                    }
            );
        }
    }

    private static MachineService newService(MachineRepository repo) {
        return new MachineService(
                dummyPlugin(), null, null, repo, null, null, null, null, null, null, null
        );
    }

    private static MachineService.ManagedMachine newMachine(int index) {
        UUID id = UUID.randomUUID();
        IllusionRamData ram = new IllusionRamData();
        ram.coin = 50;
        ram.tray = 100 + index;
        SlotStats stats = new SlotStats();
        stats.totalGameCount = 10 + index;
        IllusionEngine engine = new IllusionEngine(IllusionVariant.CLASSIC, 3, ram, stats);
        VirtualScreen screen = new VirtualScreen(id, "world", index * 2, 64, 0, BlockFace.NORTH, false, false, null);
        SlotMachineType type = new IllusionMachineType();
        return new MachineService.ManagedMachine(id, type, engine, screen);
    }

    @Test
    void saveAllSkipsCleanMachinesAndBatchesOnlyDirtyMachines() {
        RecordingRepository repo = new RecordingRepository();
        MachineService service = newService(repo);

        MachineService.ManagedMachine clean = newMachine(0);
        MachineService.ManagedMachine dirty1 = newMachine(1);
        MachineService.ManagedMachine dirty2 = newMachine(2);
        service.registerMachineForTest(clean);
        service.registerMachineForTest(dirty1);
        service.registerMachineForTest(dirty2);

        // Nothing dirty -> no DB access at all
        service.saveAll();
        assertEquals(0, repo.batchSaveCalls.get());
        assertEquals(0, repo.singleSaveCalls.get());

        // Mark two machines dirty -> single batch call with only those two
        dirty1.engine().addMedals(10);
        dirty1.markDirty();
        dirty2.engine().addMedals(20);
        dirty2.markDirty();

        service.saveAll();
        assertEquals(1, repo.batchSaveCalls.get());
        assertEquals(0, repo.singleSaveCalls.get());
        assertEquals(2, repo.batchHistory.getFirst().size());
        assertFalse(dirty1.isDirty());
        assertFalse(dirty2.isDirty());
        assertFalse(clean.isDirty());
        assertTrue(repo.stored.containsKey(dirty1.id()));
        assertTrue(repo.stored.containsKey(dirty2.id()));
        assertFalse(repo.stored.containsKey(clean.id()));

        // Next saveAll() does nothing because all machines are now clean
        service.saveAll();
        assertEquals(1, repo.batchSaveCalls.get());
        assertEquals(0, repo.singleSaveCalls.get());
    }

    @Test
    void concurrentMutationDuringInFlightSaveAllPreservesDirtyFlag() {
        RecordingRepository repo = new RecordingRepository();
        MachineService service = newService(repo);

        MachineService.ManagedMachine machine = newMachine(0);
        service.registerMachineForTest(machine);
        machine.engine().addMedals(5);
        machine.markDirty();

        // Simulate a mutation happening while repository.saveAll() is in flight
        repo.onSaveAll = records -> {
            machine.engine().addMedals(7);
            machine.markDirty();
        };

        service.saveAll();
        assertTrue(machine.isDirty(), "Machine mutated during in-flight saveAll must remain dirty");
        assertTrue(machine.stateRevision() > machine.lastSavedRevision());

        // Second saveAll persists the newer state and clears dirty flag
        repo.onSaveAll = null;
        service.saveAll();
        assertFalse(machine.isDirty());
        assertEquals(2, repo.batchSaveCalls.get());
        assertEquals(machine.engine().getTray() + machine.engine().getCredit() + machine.engine().getPayOut(),
                repo.stored.get(machine.id()).tray() + repo.stored.get(machine.id()).coin() + repo.stored.get(machine.id()).payOut());
    }

    @Test
    void saveAllBatchesFailedUnloadSavesWithDirtyLiveMachines() {
        RecordingRepository repo = new RecordingRepository();
        MachineService service = newService(repo);

        MachineService.ManagedMachine liveDirty = newMachine(0);
        MachineService.ManagedMachine unloaded = newMachine(1);
        service.registerMachineForTest(liveDirty);
        liveDirty.markDirty();
        MachineRecord unloadRecord = unloaded.toRecord();
        service.putFailedUnloadSaveForTest(unloaded.id(), unloadRecord);

        service.saveAll();

        assertEquals(1, repo.batchSaveCalls.get());
        assertEquals(2, repo.batchHistory.getFirst().size());
        assertFalse(liveDirty.isDirty());
        assertFalse(service.hasFailedUnloadSaveForTest(unloaded.id()));
        assertTrue(repo.stored.containsKey(liveDirty.id()));
        assertTrue(repo.stored.containsKey(unloaded.id()));
    }

    @Test
    void saveAllFallsBackToSingleRowSavesWhenBatchFails() {
        RecordingRepository repo = new RecordingRepository();
        MachineService service = newService(repo);

        MachineService.ManagedMachine healthy = newMachine(0);
        MachineService.ManagedMachine failing = newMachine(1);
        MachineService.ManagedMachine unloadedRetry = newMachine(2);
        service.registerMachineForTest(healthy);
        service.registerMachineForTest(failing);
        healthy.markDirty();
        failing.markDirty();
        service.putFailedUnloadSaveForTest(unloadedRetry.id(), unloadedRetry.toRecord());

        repo.onSaveAll = records -> {
            throw new RuntimeException("Simulated batch failure");
        };
        repo.onSave = rec -> {
            if (rec.id().equals(failing.id())) {
                throw new RuntimeException("Simulated single-row failure");
            }
        };

        service.saveAll();

        assertEquals(1, repo.batchSaveCalls.get());
        assertEquals(3, repo.singleSaveCalls.get());
        assertFalse(healthy.isDirty(), "Healthy machine must be saved and marked clean by fallback");
        assertTrue(failing.isDirty(), "Failing machine must remain dirty for retry");
        assertFalse(service.hasFailedUnloadSaveForTest(unloadedRetry.id()), "Healthy unload retry must be cleared");
        assertTrue(repo.stored.containsKey(healthy.id()));
        assertTrue(repo.stored.containsKey(unloadedRetry.id()));
        assertFalse(repo.stored.containsKey(failing.id()));
    }

    @Test
    void tickEngineAndTrackDirtyLeavesIdleMachinesCleanAndMarksActiveOrChangedMachinesDirty() {
        RecordingRepository repo = new RecordingRepository();
        MachineService service = newService(repo);

        // Idle machine with no payout -> stays clean across ticks
        MachineService.ManagedMachine idleMachine = newMachine(0);
        assertEquals(SlotStatus.IDLE, idleMachine.engine().getStatus());
        assertEquals(0L, idleMachine.engine().getPayOut());
        service.tickEngineAndTrackDirty(idleMachine, 1L, 1_000L);
        assertFalse(idleMachine.isDirty(), "Idle machine with no state changes must remain clean");

        // Machine with pending payout -> marked dirty on tick
        MachineService.ManagedMachine payoutMachine = newMachine(1);
        payoutMachine.engine().addPayout(10);
        assertFalse(payoutMachine.isDirty());
        service.tickEngineAndTrackDirty(payoutMachine, 2L, 2_000L);
        assertTrue(payoutMachine.isDirty(), "Machine with pending payout must be marked dirty on tick");
    }

    @Test
    void h2SaveAllWith100Machines10DirtyUsesSingleConnectionAndBatchRoundTrip() throws Exception {
        String jdbc = "jdbc:h2:mem:saveall_100_test_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (CountingDatabaseManager db = new CountingDatabaseManager(jdbc)) {
            H2MachineRepository repo = new H2MachineRepository(db);
            MachineService service = newService(repo);

            List<MachineService.ManagedMachine> machines = new ArrayList<>();
            for (int i = 0; i < 100; i++) {
                MachineService.ManagedMachine m = newMachine(i);
                service.registerMachineForTest(m);
                machines.add(m);
            }
            // Initial persist of all 100 machines
            repo.saveAll(machines.stream().map(MachineService.ManagedMachine::toRecord).toList());

            // Mark 10 dirty, leave 90 idle
            for (int i = 0; i < 10; i++) {
                machines.get(i).engine().addMedals(3);
                machines.get(i).markDirty();
            }

            db.resetCounters();
            service.saveAll();

            assertEquals(1, db.connectionsBorrowed.get(), "Expected exactly 1 pooled connection for 10 dirty machines");
            assertEquals(1, db.sqlExecutions.get(), "Expected exactly 1 batched SQL execution for 10 dirty machines");
            assertEquals(10, db.batchRows.get(), "Expected exactly 10 batched rows (90 idle machines skipped)");

            // Subsequent saveAll with 0 dirty machines uses 0 connections and 0 SQL executions
            db.resetCounters();
            service.saveAll();
            assertEquals(0, db.connectionsBorrowed.get());
            assertEquals(0, db.sqlExecutions.get());
        }
    }
}
