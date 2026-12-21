// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.database;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.MachineRecord;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.illusion.Flag;
import net.sabafly.slotmachine.slot.illusion.IllusionMachineType;
import net.sabafly.slotmachine.slot.illusion.IllusionRamData;
import net.sabafly.slotmachine.slot.illusion.SpinOutcome;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class H2RepositoryTest {

    @Test
    void medalRepositoryUpsertAndQueryWorks() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:medal_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            H2MedalRepository repo = new H2MedalRepository(db);
            UUID uuid = UUID.randomUUID();
            LocalDate today = LocalDate.of(2026, 12, 10);

            repo.upsert(new MedalRepository.MedalAccount(uuid, "ikafly144", 500L, 100L, today));
            Optional<MedalRepository.MedalAccount> found = repo.findByUuid(uuid);
            assertTrue(found.isPresent());
            assertEquals(500L, found.get().balance());
            assertEquals(100L, found.get().dailyUsed());
            assertEquals(today, found.get().lastUsedDate());

            Optional<MedalRepository.MedalAccount> byName = repo.findByName("IKAFLY144");
            assertTrue(byName.isPresent());
            assertEquals(uuid, byName.get().playerUuid());

            H2BallRepository ballRepo = new H2BallRepository(db);
            ballRepo.upsert(new BallRepository.BallAccount(uuid, "ikafly144", 2500L, 500L, today));
            Optional<BallRepository.BallAccount> foundBall = ballRepo.findByUuid(uuid);
            assertTrue(foundBall.isPresent());
            assertEquals(2500L, foundBall.get().balance());
            assertEquals(500L, foundBall.get().dailyUsed());
        }
    }

    @Test
    void machineRepositorySaveFindDeleteWorksWithNamespacedTypeAndStateJson() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:machine_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            H2MachineRepository repo = new H2MachineRepository(db);
            UUID id = UUID.randomUUID();
            IllusionRamData ram = new IllusionRamData();
            ram.coin = 42;
            ram.tray = 150;
            ram.payOut = 7;
            ram.gameCount = 88;
            ram.estOutcome = new SpinOutcome(Flag.F_BB, true, false);
            ram.bonusAnnounced = true;
            SlotStats stats = new SlotStats();
            stats.totalGameCount = 123;

            MachineRecord record = new MachineRecord(
                    id, "world", 10, 64, -20, "NORTH",
                    true, false, IllusionMachineType.ID, 4,
                    ram.coin, ram.tray, ram.payOut, ram.gameCount,
                    ram.toStateJson(), stats
            );
            repo.save(record);

            List<MachineRecord> all = repo.findAll();
            assertEquals(1, all.size());
            MachineRecord loaded = all.getFirst();
            assertEquals(Key.key("slotmachine", "illusion"), loaded.machineType());
            assertEquals(4, loaded.settingId());
            assertEquals(42, loaded.coin());
            assertEquals(150, loaded.tray());
            assertEquals(7, loaded.payOut());
            assertEquals(88, loaded.gameCount());
            assertEquals(123, loaded.stats().totalGameCount);

            IllusionRamData restored = IllusionRamData.fromState(
                    loaded.coin(), loaded.tray(), loaded.payOut(), loaded.gameCount(), loaded.stateJson()
            );
            assertNotNull(restored.estOutcome);
            assertEquals(Flag.F_BB, restored.estOutcome.flag());
            assertTrue(restored.estOutcome.withCherry());
            assertTrue(restored.bonusAnnounced);

            repo.delete(id);
            assertTrue(repo.findAll().isEmpty());
        }
    }

    @Test
    void upsertSqlSwitchesBetweenH2AndMySqlDialects() {
        String h2MachineSql = H2MachineRepository.buildSaveSql(false);
        assertTrue(h2MachineSql.contains("MERGE INTO slot_machines"));
        assertTrue(h2MachineSql.contains("KEY (id)"));
        assertTrue(h2MachineSql.contains("machine_type"));
        assertTrue(h2MachineSql.contains("state_json"));

        String mysqlMachineSql = H2MachineRepository.buildSaveSql(true);
        assertTrue(mysqlMachineSql.contains("INSERT INTO slot_machines"));
        assertTrue(mysqlMachineSql.contains("ON DUPLICATE KEY UPDATE"));
        assertFalse(mysqlMachineSql.contains("MERGE INTO"));

        String h2MedalSql = H2MedalRepository.buildUpsertSql(false);
        assertTrue(h2MedalSql.contains("MERGE INTO slot_medals"));

        String mysqlMedalSql = H2MedalRepository.buildUpsertSql(true);
        assertTrue(mysqlMedalSql.contains("INSERT INTO slot_medals"));
        assertTrue(mysqlMedalSql.contains("ON DUPLICATE KEY UPDATE"));
        assertFalse(mysqlMedalSql.contains("MERGE INTO"));

        String h2BallSql = H2BallRepository.buildUpsertSql(false);
        assertTrue(h2BallSql.contains("MERGE INTO slot_balls"));

        String mysqlBallSql = H2BallRepository.buildUpsertSql(true);
        assertTrue(mysqlBallSql.contains("INSERT INTO slot_balls"));
        assertTrue(mysqlBallSql.contains("ON DUPLICATE KEY UPDATE"));
        assertFalse(mysqlBallSql.contains("MERGE INTO"));
    }

    @Test
    void chunkQueriesHandleNegativeCoordinatesOccupiedIndexAndDeleteById() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:chunk_query_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            H2MachineRepository repo = new H2MachineRepository(db);
            // Negative boundary: (-16, -1) belongs to chunk (-1, -1); (-17, 0) belongs to (-2, 0); (0, 0) belongs to (0, 0)
            UUID negEdge = UUID.randomUUID();
            UUID negOther = UUID.randomUUID();
            UUID posOrigin = UUID.randomUUID();

            repo.save(new MachineRecord(
                    negEdge, "world", -1, 64, -16, "SOUTH",
                    false, false, IllusionMachineType.ID, 1, 0, 0, 0, 0, null, new SlotStats()
            ));
            repo.save(new MachineRecord(
                    negOther, "world", -17, 64, 0, "SOUTH",
                    false, false, IllusionMachineType.ID, 1, 0, 0, 0, 0, null, new SlotStats()
            ));
            repo.save(new MachineRecord(
                    posOrigin, "world_nether", 0, 70, 15, "NORTH",
                    false, false, IllusionMachineType.ID, 2, 0, 0, 0, 0, null, new SlotStats()
            ));

            List<MachineRecord> negChunk = repo.findByChunk("world", -1, -1);
            assertEquals(1, negChunk.size());
            assertEquals(negEdge, negChunk.getFirst().id());

            assertTrue(repo.findByChunk("world", 0, 0).isEmpty());
            assertEquals(1, repo.findByChunk("world", -2, 0).size());
            assertEquals(1, repo.findByChunk("world_nether", 0, 0).size());

            List<MachineRepository.ChunkCoord> occupied = repo.findOccupiedChunks();
            assertEquals(3, occupied.size());
            assertTrue(occupied.contains(new MachineRepository.ChunkCoord("world", -1, -1)));
            assertTrue(occupied.contains(new MachineRepository.ChunkCoord("world", -2, 0)));
            assertTrue(occupied.contains(new MachineRepository.ChunkCoord("world_nether", 0, 0)));

            assertTrue(repo.existsAt("world", -1, 64, -16));
            assertFalse(repo.existsAt("world", -1, 65, -16));
            assertTrue(repo.findById(negEdge).isPresent());
            assertTrue(repo.deleteById(negEdge));
            assertFalse(repo.deleteById(negEdge));
            assertTrue(repo.findByChunk("world", -1, -1).isEmpty());
        }
    }

    @Test
    void machineRepositorySaveAllBatchUpsertsAndHandlesEmptyList() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:batch_save_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            H2MachineRepository repo = new H2MachineRepository(db);

            // Empty and null lists are no-ops
            repo.saveAll(List.of());
            repo.saveAll(null);
            assertTrue(repo.findAll().isEmpty());

            UUID id1 = UUID.randomUUID();
            UUID id2 = UUID.randomUUID();
            UUID id3 = UUID.randomUUID();

            SlotStats stats1 = new SlotStats();
            stats1.totalGameCount = 10;
            SlotStats stats2 = new SlotStats();
            stats2.totalGameCount = 20;
            SlotStats stats3 = new SlotStats();
            stats3.totalGameCount = 30;

            MachineRecord rec1 = new MachineRecord(
                    id1, "world", 1, 64, 1, "NORTH",
                    true, false, IllusionMachineType.ID, 1, 10, 20, 0, 5, "{\"a\":1}", stats1, false
            );
            MachineRecord rec2 = new MachineRecord(
                    id2, "world", 2, 64, 2, "SOUTH",
                    false, true, IllusionMachineType.ID, 2, 30, 40, 1, 15, null, stats2, true
            );
            repo.saveAll(List.of(rec1, rec2));

            assertEquals(2, repo.findAll().size());
            assertEquals(20, repo.findById(id1).orElseThrow().tray());
            assertTrue(repo.findById(id2).orElseThrow().tallMode());

            // Upsert existing row + insert new row in a single batch
            MachineRecord rec1Updated = new MachineRecord(
                    id1, "world", 1, 64, 1, "NORTH",
                    true, false, IllusionMachineType.ID, 6, 99, 250, 3, 55, "{\"a\":2}", stats1, true
            );
            MachineRecord rec3 = new MachineRecord(
                    id3, "world", 3, 64, 3, "EAST",
                    true, false, IllusionMachineType.ID, 3, 5, 15, 0, 2, null, stats3, false
            );
            repo.saveAll(List.of(rec1Updated, rec3));

            assertEquals(3, repo.findAll().size());
            MachineRecord loaded1 = repo.findById(id1).orElseThrow();
            assertEquals(6, loaded1.settingId());
            assertEquals(99, loaded1.coin());
            assertEquals(250, loaded1.tray());
            assertEquals(55, loaded1.gameCount());
            assertTrue(loaded1.tallMode());
            assertEquals(15, repo.findById(id3).orElseThrow().tray());
        }
    }

    @Test
    void machineRepositorySaveAllRollsBackTransactionAndRestoresAutoCommitOnFailure() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:batch_rollback_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            H2MachineRepository repo = new H2MachineRepository(db);

            UUID goodId = UUID.randomUUID();
            UUID badId = UUID.randomUUID();

            MachineRecord good = new MachineRecord(
                    goodId, "world", 10, 64, 10, "NORTH",
                    true, false, IllusionMachineType.ID, 1, 10, 20, 0, 1, null, new SlotStats(), false
            );
            // world_name is NOT NULL in schema, so null triggers a constraint violation mid-batch
            MachineRecord bad = new MachineRecord(
                    badId, null, 11, 64, 11, "NORTH",
                    true, false, IllusionMachineType.ID, 1, 10, 20, 0, 1, null, new SlotStats(), false
            );

            assertThrows(RuntimeException.class, () -> repo.saveAll(List.of(good, bad)));

            // Entire transaction must have rolled back — good record must not be persisted
            assertTrue(repo.findById(goodId).isEmpty(), "Earlier row in failed batch must be rolled back");
            assertTrue(repo.findById(badId).isEmpty());

            // Pooled connection must have autoCommit restored so subsequent single-row saves commit normally
            try (var conn = db.getConnection()) {
                assertTrue(conn.getAutoCommit(), "Pooled connection autoCommit must be restored after rollback");
            }
            repo.save(good);
            assertTrue(repo.findById(goodId).isPresent(), "Subsequent single-row save must succeed after batch rollback");
        }
    }
}
