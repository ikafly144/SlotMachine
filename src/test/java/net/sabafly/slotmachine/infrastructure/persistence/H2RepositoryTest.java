package net.sabafly.slotmachine.infrastructure.persistence;

import net.sabafly.slotmachine.domain.machine.MachineRecord;
import net.sabafly.slotmachine.domain.slot.*;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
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
        }
    }

    @Test
    void machineRepositorySaveFindDeleteWorks() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:machine_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            H2MachineRepository repo = new H2MachineRepository(db);
            UUID id = UUID.randomUUID();
            SlotRamData ram = new SlotRamData();
            ram.coin = 42;
            ram.tray = 150;
            ram.estOutcome = new SpinOutcome(Flag.F_BB, true, false);
            SlotStats stats = new SlotStats();
            stats.totalGameCount = 123;

            MachineRecord record = new MachineRecord(
                    id, "world", 10, 64, -20, "NORTH",
                    true, false, WheelSet.JUGGLER, SettingSet.JUGGLER, 4, ram, stats
            );
            repo.save(record);

            List<MachineRecord> all = repo.findAll();
            assertEquals(1, all.size());
            assertEquals(42, all.getFirst().ramData().coin);
            assertEquals(150, all.getFirst().ramData().tray);
            assertNotNull(all.getFirst().ramData().estOutcome);
            assertEquals(Flag.F_BB, all.getFirst().ramData().estOutcome.flag());
            assertTrue(all.getFirst().ramData().estOutcome.withCherry());
            assertEquals(123, all.getFirst().stats().totalGameCount);

            repo.delete(id);
            assertTrue(repo.findAll().isEmpty());
        }
    }

    @Test
    void upsertSqlSwitchesBetweenH2AndMySqlDialects() {
        String h2MachineSql = H2MachineRepository.buildSaveSql(false);
        assertTrue(h2MachineSql.contains("MERGE INTO slot_machines"));
        assertTrue(h2MachineSql.contains("KEY (id)"));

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
    }

    @Test
    void databaseManagerAddsMissingTrayColumnToExistingTable() throws Exception {
        String url = "jdbc:h2:mem:legacy_tray_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (Connection conn = DriverManager.getConnection(url); Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE slot_machines (
                        id VARCHAR(36) PRIMARY KEY,
                        world_name VARCHAR(128) NOT NULL,
                        x INT NOT NULL,
                        y INT NOT NULL,
                        z INT NOT NULL,
                        facing VARCHAR(16) NOT NULL,
                        frame_visible BOOLEAN NOT NULL DEFAULT TRUE,
                        frame_glowing BOOLEAN NOT NULL DEFAULT FALSE,
                        wheel_set VARCHAR(32) NOT NULL,
                        setting_set VARCHAR(32) NOT NULL,
                        setting_id INT NOT NULL,
                        coin BIGINT NOT NULL DEFAULT 0,
                        pay_out BIGINT NOT NULL DEFAULT 0,
                        est_flag VARCHAR(32),
                        est_cherry BOOLEAN NOT NULL DEFAULT FALSE,
                        est_early BOOLEAN NOT NULL DEFAULT FALSE,
                        game_count BIGINT NOT NULL DEFAULT 0,
                        bonus_coin_count INT NOT NULL DEFAULT 0,
                        bonus_flag VARCHAR(32),
                        bonus_announced BOOLEAN NOT NULL DEFAULT FALSE,
                        replay BOOLEAN NOT NULL DEFAULT FALSE,
                        total_pay_in BIGINT NOT NULL DEFAULT 0,
                        total_pay_out BIGINT NOT NULL DEFAULT 0,
                        total_game_count BIGINT NOT NULL DEFAULT 0,
                        total_bonus_count INT NOT NULL DEFAULT 0,
                        total_bonus_pay_out INT NOT NULL DEFAULT 0,
                        total_big_bonus_count INT NOT NULL DEFAULT 0
                    )
                    """);
        }

        try (DatabaseManager db = new DatabaseManager(url)) {
            H2MachineRepository repo = new H2MachineRepository(db);
            UUID id = UUID.randomUUID();
            SlotRamData ram = new SlotRamData();
            ram.coin = 10;
            ram.tray = 33;
            repo.save(new MachineRecord(
                    id, "world", 1, 2, 3, "NORTH", true, false,
                    WheelSet.JUGGLER, SettingSet.JUGGLER, 1, ram, new SlotStats()
            ));
            List<MachineRecord> all = repo.findAll();
            assertEquals(1, all.size());
            assertEquals(33, all.getFirst().ramData().tray);
        }
    }
}
