package net.sabafly.slotmachine.database;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.MachineRecord;
import net.sabafly.slotmachine.slot.SlotStats;
import net.sabafly.slotmachine.slot.juggler.Flag;
import net.sabafly.slotmachine.slot.juggler.JugglerMachineType;
import net.sabafly.slotmachine.slot.juggler.JugglerRamData;
import net.sabafly.slotmachine.slot.juggler.SpinOutcome;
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
        }
    }

    @Test
    void machineRepositorySaveFindDeleteWorksWithNamespacedTypeAndStateJson() throws Exception {
        try (DatabaseManager db = new DatabaseManager("jdbc:h2:mem:machine_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")) {
            H2MachineRepository repo = new H2MachineRepository(db);
            UUID id = UUID.randomUUID();
            JugglerRamData ram = new JugglerRamData();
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
                    true, false, JugglerMachineType.ID, 4,
                    ram.coin, ram.tray, ram.payOut, ram.gameCount,
                    ram.toStateJson(), stats
            );
            repo.save(record);

            List<MachineRecord> all = repo.findAll();
            assertEquals(1, all.size());
            MachineRecord loaded = all.getFirst();
            assertEquals(Key.key("slotmachine", "juggler"), loaded.machineType());
            assertEquals(4, loaded.settingId());
            assertEquals(42, loaded.coin());
            assertEquals(150, loaded.tray());
            assertEquals(7, loaded.payOut());
            assertEquals(88, loaded.gameCount());
            assertEquals(123, loaded.stats().totalGameCount);

            JugglerRamData restored = JugglerRamData.fromState(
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
    }
}
