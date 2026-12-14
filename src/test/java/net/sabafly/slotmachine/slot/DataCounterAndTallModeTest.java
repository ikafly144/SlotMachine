// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.slot;

import net.sabafly.slotmachine.database.DatabaseManager;
import net.sabafly.slotmachine.database.H2MachineRepository;
import net.sabafly.slotmachine.slot.illusion.IllusionEngine;
import net.sabafly.slotmachine.slot.illusion.IllusionMachineType;
import net.sabafly.slotmachine.slot.illusion.IllusionVariant;
import net.sabafly.slotmachine.slot.pachinko.PachinkoEngine;
import net.sabafly.slotmachine.slot.pachinko.PachinkoMachineType;
import net.sabafly.slotmachine.slot.pachinko.PachinkoState;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DataCounterAndTallModeTest {

    @Test
    void slumpHistoryRecordsCompactsSerializesAndResets() {
        SlotStats stats = new SlotStats();
        for (int g = 1; g <= 150; g++) {
            stats.totalGameCount = g;
            long net = (g % 25 == 0) ? g * 10L : -g * 2L;
            stats.recordSlumpPoint(g, net, g % 25 == 0);
        }

        assertFalse(stats.slumpHistory.isEmpty());
        assertTrue(stats.slumpHistory.size() <= SlotStats.MAX_SLUMP_POINTS);
        assertEquals(150L, stats.slumpHistory.getLast().gameCount());

        String json = stats.serializeHistoryJson();
        SlotStats restored = new SlotStats();
        restored.loadHistoryJson(json);
        assertEquals(stats.slumpHistory, restored.slumpHistory);

        // Legacy array JSON format remains readable
        SlotStats legacyParsed = new SlotStats();
        legacyParsed.loadHistoryJson("[{\"g\":10,\"n\":-30},{\"g\":50,\"n\":120}]");
        assertEquals(2, legacyParsed.slumpHistory.size());
        assertEquals(0L, legacyParsed.baselineMedals);
        assertEquals(120L, legacyParsed.slumpHistory.getLast().netMedals());

        restored.reset(57L);
        assertTrue(restored.slumpHistory.isEmpty());
        assertEquals(0L, restored.totalGameCount);
        assertEquals(0L, restored.totalPayIn);
        assertEquals(0L, restored.totalPayOut);
        assertEquals(57L, restored.baselineMedals);
    }

    @Test
    void databasePersistsTallModeAndHistoryAndMigratesLegacySchema() throws Exception {
        String jdbcUrl = "jdbc:h2:mem:tall_mode_test_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (DatabaseManager db = new DatabaseManager(jdbcUrl)) {
            H2MachineRepository repo = new H2MachineRepository(db);
            UUID id = UUID.randomUUID();
            SlotStats stats = new SlotStats();
            stats.totalPayIn = 200L;
            stats.totalPayOut = 450L;
            stats.totalGameCount = 120L;
            stats.totalBonusCount = 2;
            stats.totalBigBonusCount = 1;
            stats.baselineMedals = 57L;
            stats.recordSlumpPoint(0L, 0L, true);
            stats.recordSlumpPoint(60L, -90L, false);
            stats.recordSlumpPoint(120L, 250L, true);

            MachineRecord rec = new MachineRecord(
                    id, "world", 10, 64, -5, "NORTH",
                    false, true, IllusionVariant.MY_ILLUSION_V.typeId(), 6,
                    12L, 0L, 0L, 120L, "{}", stats, true
            );
            repo.save(rec);

            Optional<MachineRecord> loadedOpt = repo.findById(id);
            assertTrue(loadedOpt.isPresent());
            MachineRecord loaded = loadedOpt.get();
            assertTrue(loaded.tallMode());
            assertEquals(57L, loaded.stats().baselineMedals);
            assertEquals(3, loaded.stats().slumpHistory.size());
            assertEquals(250L, loaded.stats().slumpHistory.getLast().netMedals());

            // Occupancy check must detect both base (y=64) and upper (y=65) of a tall machine
            assertTrue(repo.existsOccupying("world", 10, 64, -5));
            assertTrue(repo.existsOccupying("world", 10, 65, -5));
            assertFalse(repo.existsOccupying("world", 10, 66, -5));
        }

        // Legacy schema without tall_mode / stats_history_json should auto-migrate
        String legacyUrl = "jdbc:h2:mem:legacy_mig_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (Connection raw = java.sql.DriverManager.getConnection(legacyUrl);
             Statement st = raw.createStatement()) {
            st.execute("""
                    CREATE TABLE slot_machines (
                        id VARCHAR(36) PRIMARY KEY,
                        world_name VARCHAR(128) NOT NULL,
                        x INT NOT NULL,
                        y INT NOT NULL,
                        z INT NOT NULL,
                        facing VARCHAR(16) NOT NULL,
                        frame_visible BOOLEAN NOT NULL DEFAULT TRUE,
                        frame_glowing BOOLEAN NOT NULL DEFAULT FALSE,
                        machine_type VARCHAR(128) NOT NULL,
                        setting_id INT NOT NULL,
                        coin BIGINT NOT NULL DEFAULT 0,
                        tray BIGINT NOT NULL DEFAULT 0,
                        pay_out BIGINT NOT NULL DEFAULT 0,
                        game_count BIGINT NOT NULL DEFAULT 0,
                        state_json TEXT,
                        total_pay_in BIGINT NOT NULL DEFAULT 0,
                        total_pay_out BIGINT NOT NULL DEFAULT 0,
                        total_game_count BIGINT NOT NULL DEFAULT 0,
                        total_bonus_count INT NOT NULL DEFAULT 0,
                        total_bonus_pay_out INT NOT NULL DEFAULT 0,
                        total_big_bonus_count INT NOT NULL DEFAULT 0
                    )
                    """);
            st.execute("""
                    INSERT INTO slot_machines (id, world_name, x, y, z, facing, machine_type, setting_id)
                    VALUES ('11111111-1111-1111-1111-111111111111', 'world', 1, 64, 1, 'SOUTH', 'slotmachine:illusion', 3)
                    """);
        }
        try (DatabaseManager migratedDb = new DatabaseManager(legacyUrl)) {
            H2MachineRepository repo = new H2MachineRepository(migratedDb);
            Optional<MachineRecord> migrated = repo.findById(UUID.fromString("11111111-1111-1111-1111-111111111111"));
            assertTrue(migrated.isPresent());
            assertFalse(migrated.get().tallMode());
            assertTrue(migrated.get().stats().slumpHistory.isEmpty());
        }
    }

    @Test
    void resetStatsPreservesHeldMedalsAsBaselineForIllusionAndPachinko() {
        IllusionMachineType myType = new IllusionMachineType(IllusionVariant.MY_ILLUSION_V);
        SlotStats stats = new SlotStats();
        stats.totalPayIn = 100L;
        IllusionEngine illusion = (IllusionEngine) myType.createEngine(6, 50L, 7L, 0L, 30L, null, stats);

        illusion.resetStats();
        assertEquals(0L, illusion.getNetProfitMedals());
        assertEquals(57L, illusion.getStatsSnapshot().baselineMedals);

        // Borrowing another 57 medals without playing must keep net profit at 0
        illusion.addPayInStat(57L);
        illusion.addPayout(57L);
        assertEquals(0L, illusion.getNetProfitMedals());

        // Reloading from serialized history preserves baseline
        String histJson = illusion.getStatsSnapshot().serializeHistoryJson();
        SlotStats reloadedStats = illusion.getStatsSnapshot();
        reloadedStats.loadHistoryJson(histJson);
        IllusionEngine reloaded = (IllusionEngine) myType.createEngine(
                6, illusion.getCredit(), illusion.getTray(), illusion.getPayOut(), 0L, illusion.serializeState(), reloadedStats);
        assertEquals(0L, reloaded.getNetProfitMedals());

        // Pachinko baseline + gamesSinceLastBonus + isBonusActiveForChart
        PachinkoMachineType pType = new PachinkoMachineType(() -> 5);
        PachinkoState pState = new PachinkoState();
        pState.coin = 25; // 5 medals worth of balls
        pState.gamesSinceLastBonus = 18;
        pState.phase = PachinkoState.Phase.JACKPOT_ROUND;
        SlotStats pStats = new SlotStats();
        pStats.totalPayIn = 20L;
        PachinkoEngine pachinko = (PachinkoEngine) pType.createEngine(
                3, pState.coin, 0L, 0L, 18L, pState.toJson(), pStats);

        assertEquals(18L, pachinko.getGamesSinceLastBonus());
        assertTrue(pachinko.isBonusActiveForChart());

        pachinko.resetStats();
        assertEquals(0L, pachinko.getNetProfitMedals());
        assertEquals(25L, pachinko.getStatsSnapshot().baselineMedals);

        pachinko.resetRam();
        assertEquals(0L, pachinko.getGamesSinceLastBonus());
        assertFalse(pachinko.isBonusActiveForChart());
    }

    @Test
    void dataCounterRendererDrawsDistinctPagesAndHandlesSupportsTallMode() {
        IllusionMachineType myType = new IllusionMachineType(IllusionVariant.MY_ILLUSION_V);
        PachinkoMachineType pachinkoType = new PachinkoMachineType(() -> 5);
        assertTrue(myType.supportsTallMode());
        assertTrue(pachinkoType.supportsTallMode());

        SlotStats stats = new SlotStats();
        stats.totalPayIn = 300L;
        stats.totalPayOut = 580L;
        stats.totalGameCount = 250L;
        stats.totalBonusCount = 3;
        stats.totalBigBonusCount = 2;
        stats.recordSlumpPoint(0L, 0L, true);
        stats.recordSlumpPoint(100L, -150L, false);
        stats.recordSlumpPoint(180L, 120L, true);
        stats.recordSlumpPoint(250L, 280L, true);

        IllusionEngine engine = (IllusionEngine) myType.createEngine(6, 15L, 0L, 0L, 250L, null, stats);
        DataCounterRenderer renderer = new DataCounterRenderer();

        byte[] page0 = renderer.render(myType, engine, 10L, 0);
        byte[] page1 = renderer.render(myType, engine, 10L, 1);

        assertEquals(128 * 128, page0.length);
        assertEquals(128 * 128, page1.length);
        assertFalse(Arrays.equals(page0, page1));

        // Reset stats clears slump history and counters
        engine.resetStats();
        assertEquals(0L, engine.getStatsSnapshot().totalGameCount);
        assertTrue(engine.getStatsSnapshot().slumpHistory.isEmpty());
    }

    @Test
    void pachinkoDataCounterRendersThreeDistinctPagesAndPersistsHitHistory() {
        PachinkoMachineType pType = new PachinkoMachineType(() -> 5);
        SlotStats stats = new SlotStats();
        stats.totalPayIn = 2500L;
        stats.totalPayOut = 6250L;
        stats.totalGameCount = 310L;
        stats.totalBonusCount = 4;
        stats.totalBigBonusCount = 3;
        stats.normalGameCount = 190L;
        stats.normalBallsSpent = 2500L;
        stats.recordHit(145L, true, false);
        stats.recordHit(18L, true, true);
        stats.recordHit(22L, true, true);
        stats.recordHit(95L, false, false);
        stats.recordSlumpPoint(0L, 0L, true);
        stats.recordSlumpPoint(145L, -2200L, true);
        stats.recordSlumpPoint(310L, 3750L, true);
        stats.statsVersion = SlotStats.STATS_VERSION_BALL_UNITS;

        String json = stats.serializeHistoryJson();
        SlotStats restored = new SlotStats();
        restored.loadHistoryJson(json);
        assertEquals(4, restored.hitHistory.size());
        assertEquals(3, restored.maxChainCount);
        assertEquals(1, restored.currentChainCount);
        assertEquals(19.0, restored.getRotationRatePer250Balls(), 0.01);

        PachinkoEngine engine = (PachinkoEngine) pType.createEngine(3, 120L, 0L, 0L, 30L, null, restored);
        assertTrue(engine.isBallCurrency());
        assertEquals(3, engine.getDataCounterPageCount());

        DataCounterRenderer renderer = new DataCounterRenderer();
        byte[] p0 = renderer.render(pType, engine, 10L, 0);
        byte[] p1 = renderer.render(pType, engine, 10L, 1);
        byte[] p2 = renderer.render(pType, engine, 10L, 2);

        assertEquals(128 * 128, p0.length);
        assertEquals(128 * 128, p1.length);
        assertEquals(128 * 128, p2.length);
        assertFalse(Arrays.equals(p0, p1));
        assertFalse(Arrays.equals(p1, p2));
        assertFalse(Arrays.equals(p0, p2));

        // Empty hit history still renders page 2 cleanly
        engine.resetStats();
        byte[] emptyP2 = renderer.render(pType, engine, 10L, 2);
        assertEquals(128 * 128, emptyP2.length);
        assertFalse(Arrays.equals(p2, emptyP2));
    }

    @Test
    void legacyPachinkoStatsAutoResetOnMigrationAndPersistBallUnitVersion() {
        PachinkoMachineType pType = new PachinkoMachineType(() -> 5);

        SlotStats legacyStats = new SlotStats();
        legacyStats.totalPayIn = 500L;
        legacyStats.totalGameCount = 200L;
        legacyStats.baselineMedals = 100L;
        legacyStats.recordSlumpPoint(200L, -300L, true);
        assertEquals(0, legacyStats.statsVersion);

        PachinkoEngine migrated = (PachinkoEngine) pType.createEngine(3, 125L, 25L, 0L, 10L, null, legacyStats);
        SlotStats afterMigration = migrated.getStatsSnapshot();
        assertEquals(SlotStats.STATS_VERSION_BALL_UNITS, afterMigration.statsVersion);
        assertEquals(0L, afterMigration.totalPayIn);
        assertEquals(0L, afterMigration.totalGameCount);
        assertEquals(150L, afterMigration.baselineMedals);
        assertTrue(afterMigration.slumpHistory.isEmpty());

        // Subsequent save/reload with v=1 preserves ball-unit stats
        migrated.addPayInStat(250L);
        String savedJson = migrated.getStatsSnapshot().serializeHistoryJson();
        SlotStats reloadedStats = new SlotStats();
        reloadedStats.totalPayIn = 250L;
        reloadedStats.loadHistoryJson(savedJson);
        assertEquals(SlotStats.STATS_VERSION_BALL_UNITS, reloadedStats.statsVersion);

        PachinkoEngine reloaded = (PachinkoEngine) pType.createEngine(3, 125L, 25L, 0L, 10L, null, reloadedStats);
        assertEquals(250L, reloaded.getStatsSnapshot().totalPayIn);
        assertEquals(150L, reloaded.getStatsSnapshot().baselineMedals);
    }

    @Test
    void compactDataCounterIsAtMost64PxTallAndTopHeaderClickTogglesExpandCollapse() {
        assertTrue(DataCounterRenderer.COMPACT_HEIGHT <= 64,
                "Compact data counter height must be <= 64px, got " + DataCounterRenderer.COMPACT_HEIGHT);

        DataCounterRenderer renderer = new DataCounterRenderer();

        // 1. Slot compact rendering: y=0..(COMPACT_TOP_Y-1) transparent (0), y=COMPACT_TOP_Y..127 opaque
        IllusionMachineType slotType = new IllusionMachineType();
        SlotMachineEngine slotEngine = slotType.createEngine(6, 50, 0, 0, 120, null, new SlotStats());
        byte[] slotCompact = renderer.render(slotType, slotEngine, 10L, 0, false);
        byte[] slotExpanded = renderer.render(slotType, slotEngine, 10L, 0, true);
        assertFalse(Arrays.equals(slotCompact, slotExpanded));
        for (int y = 0; y < DataCounterRenderer.COMPACT_TOP_Y; y++) {
            for (int x = 0; x < 128; x++) {
                assertEquals(0, slotCompact[y * 128 + x],
                        "Slot compact upper transparent area must be 0 at (" + x + "," + y + ")");
            }
        }
        boolean slotHasOpaqueBottom = false;
        for (int y = DataCounterRenderer.COMPACT_TOP_Y; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                if (slotCompact[y * 128 + x] != 0) {
                    slotHasOpaqueBottom = true;
                    break;
                }
            }
        }
        assertTrue(slotHasOpaqueBottom, "Slot compact lower panel must render visible pixels");

        // 2. Pachinko compact rendering: y=0..(COMPACT_TOP_Y-1) transparent (0), y=COMPACT_TOP_Y..127 opaque
        PachinkoMachineType pType = new PachinkoMachineType(() -> 5);
        SlotMachineEngine pEngine = pType.createEngine(3, 500, 0, 0, 80, null, new SlotStats());
        byte[] pCompact = renderer.render(pType, pEngine, 10L, 0, false);
        byte[] pExpanded = renderer.render(pType, pEngine, 10L, 0, true);
        assertFalse(Arrays.equals(pCompact, pExpanded));
        for (int y = 0; y < DataCounterRenderer.COMPACT_TOP_Y; y++) {
            for (int x = 0; x < 128; x++) {
                assertEquals(0, pCompact[y * 128 + x],
                        "Pachinko compact upper transparent area must be 0 at (" + x + "," + y + ")");
            }
        }
        boolean pHasOpaqueBottom = false;
        for (int y = DataCounterRenderer.COMPACT_TOP_Y; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                if (pCompact[y * 128 + x] != 0) {
                    pHasOpaqueBottom = true;
                    break;
                }
            }
        }
        assertTrue(pHasOpaqueBottom, "Pachinko compact lower panel must render visible pixels");

        // 3. Click resolution: compact expands only on panel area; expanded collapses on top header and flips pages below
        assertEquals(DataCounterRenderer.TopClickAction.NONE,
                DataCounterRenderer.resolveClick(false, DataCounterRenderer.COMPACT_TOP_Y - 1));
        assertEquals(DataCounterRenderer.TopClickAction.EXPAND,
                DataCounterRenderer.resolveClick(false, DataCounterRenderer.COMPACT_TOP_Y));
        assertEquals(DataCounterRenderer.TopClickAction.EXPAND,
                DataCounterRenderer.resolveClick(false, 120));

        assertEquals(DataCounterRenderer.TopClickAction.COLLAPSE,
                DataCounterRenderer.resolveClick(true, 5));
        assertEquals(DataCounterRenderer.TopClickAction.COLLAPSE,
                DataCounterRenderer.resolveClick(true, DataCounterRenderer.HEADER_BOTTOM_Y - 1));
        assertEquals(DataCounterRenderer.TopClickAction.NEXT_PAGE,
                DataCounterRenderer.resolveClick(true, DataCounterRenderer.HEADER_BOTTOM_Y));
        assertEquals(DataCounterRenderer.TopClickAction.NEXT_PAGE,
                DataCounterRenderer.resolveClick(true, 100));

        // 4. Pixel-width title fitting preserves full "P WITHER BATTLE" & "P MINING RUSH" in expanded header
        int expandedMaxW = 123 - org.bukkit.map.MinecraftFont.Font.getWidth("1/3 -") - 8;
        assertEquals("P WITHER BATTLE", DataCounterRenderer.fitHeaderTitle("P WITHER BATTLE", expandedMaxW));
        assertEquals("P MINING RUSH", DataCounterRenderer.fitHeaderTitle("P MINING RUSH", expandedMaxW));
        String trimmed = DataCounterRenderer.fitHeaderTitle("VERY LONG MACHINE DISPLAY NAME 12345", expandedMaxW);
        assertTrue(org.bukkit.map.MinecraftFont.Font.getWidth(trimmed) <= expandedMaxW,
                "Trimmed title must fit within pixel budget: " + trimmed);
        assertTrue(trimmed.length() < "VERY LONG MACHINE DISPLAY NAME 12345".length());
    }
}
