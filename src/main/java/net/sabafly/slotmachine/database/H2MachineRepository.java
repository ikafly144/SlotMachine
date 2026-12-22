// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.database;

import net.kyori.adventure.key.Key;
import net.sabafly.slotmachine.slot.MachineRecord;
import net.sabafly.slotmachine.slot.SlotMachineRegistry;
import net.sabafly.slotmachine.slot.SlotStats;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class H2MachineRepository implements MachineRepository {
    static final int CHUNK_BATCH_SIZE = 100;

    private final DatabaseManager db;

    public H2MachineRepository(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public List<MachineRecord> findAll() {
        String sql = "SELECT * FROM slot_machines";
        List<MachineRecord> records = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                records.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load machines", e);
        }
        return records;
    }

    @Override
    public List<MachineRecord> findByChunk(String worldName, int chunkX, int chunkZ) {
        int minX = chunkX << 4;
        int maxX = minX + 15;
        int minZ = chunkZ << 4;
        int maxZ = minZ + 15;
        String sql = "SELECT * FROM slot_machines WHERE world_name = ? AND x BETWEEN ? AND ? AND z BETWEEN ? AND ?";
        List<MachineRecord> records = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, worldName);
            ps.setInt(2, minX);
            ps.setInt(3, maxX);
            ps.setInt(4, minZ);
            ps.setInt(5, maxZ);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    records.add(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load machines for chunk " + worldName + " (" + chunkX + "," + chunkZ + ")", e);
        }
        return records;
    }

    @Override
    public List<MachineRecord> findByChunks(Collection<ChunkCoord> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return List.of();
        }
        Map<String, List<ChunkCoord>> byWorld = new LinkedHashMap<>();
        Set<ChunkCoord> unique = new LinkedHashSet<>();
        for (ChunkCoord chunk : chunks) {
            if (chunk != null && chunk.worldName() != null && unique.add(chunk)) {
                byWorld.computeIfAbsent(chunk.worldName(), k -> new ArrayList<>()).add(chunk);
            }
        }
        if (byWorld.isEmpty()) {
            return List.of();
        }

        List<MachineRecord> records = new ArrayList<>();
        try (Connection conn = db.getConnection()) {
            for (Map.Entry<String, List<ChunkCoord>> entry : byWorld.entrySet()) {
                String worldName = entry.getKey();
                List<ChunkCoord> worldChunks = entry.getValue();
                for (int start = 0; start < worldChunks.size(); start += CHUNK_BATCH_SIZE) {
                    int end = Math.min(start + CHUNK_BATCH_SIZE, worldChunks.size());
                    List<ChunkCoord> batch = worldChunks.subList(start, end);
                    String sql = buildFindByChunksSql(batch.size());
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        int paramIdx = 1;
                        ps.setString(paramIdx++, worldName);
                        for (ChunkCoord coord : batch) {
                            int minX = coord.chunkX() << 4;
                            int maxX = minX + 15;
                            int minZ = coord.chunkZ() << 4;
                            int maxZ = minZ + 15;
                            ps.setInt(paramIdx++, minX);
                            ps.setInt(paramIdx++, maxX);
                            ps.setInt(paramIdx++, minZ);
                            ps.setInt(paramIdx++, maxZ);
                        }
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) {
                                records.add(mapRow(rs));
                            }
                        }
                    }
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load machines for " + unique.size() + " chunk(s)", e);
        }
        return records;
    }

    static String buildFindByChunksSql(int batchSize) {
        StringBuilder sql = new StringBuilder(64 + batchSize * 52);
        sql.append("SELECT * FROM slot_machines WHERE world_name = ? AND (");
        for (int i = 0; i < batchSize; i++) {
            if (i > 0) {
                sql.append(" OR ");
            }
            sql.append("(x BETWEEN ? AND ? AND z BETWEEN ? AND ?)");
        }
        sql.append(')');
        return sql.toString();
    }

    @Override
    public List<ChunkCoord> findOccupiedChunks() {
        String sql = "SELECT world_name, x, z FROM slot_machines";
        Set<ChunkCoord> chunks = new LinkedHashSet<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String worldName = rs.getString("world_name");
                int chunkX = rs.getInt("x") >> 4;
                int chunkZ = rs.getInt("z") >> 4;
                chunks.add(new ChunkCoord(worldName, chunkX, chunkZ));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load occupied machine chunks", e);
        }
        return new ArrayList<>(chunks);
    }

    @Override
    public Optional<MachineRecord> findById(UUID id) {
        String sql = "SELECT * FROM slot_machines WHERE id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to find machine " + id, e);
        }
        return Optional.empty();
    }

    @Override
    public boolean existsAt(String worldName, int x, int y, int z) {
        String sql = "SELECT 1 FROM slot_machines WHERE world_name = ? AND x = ? AND y = ? AND z = ? LIMIT 1";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, worldName);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to check machine existence at " + worldName + " " + x + "," + y + "," + z, e);
        }
    }

    @Override
    public boolean existsOccupying(String worldName, int x, int y, int z) {
        String sql = "SELECT 1 FROM slot_machines WHERE world_name = ? AND x = ? AND z = ? AND (y = ? OR (y = ? AND tall_mode = TRUE)) LIMIT 1";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, worldName);
            ps.setInt(2, x);
            ps.setInt(3, z);
            ps.setInt(4, y);
            ps.setInt(5, y - 1);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to check machine occupancy at " + worldName + " " + x + "," + y + "," + z, e);
        }
    }

    static String buildSaveSql(boolean isMySql) {
        if (isMySql) {
            return """
                    INSERT INTO slot_machines (
                        id, world_name, x, y, z, facing, frame_visible, frame_glowing,
                        machine_type, setting_id,
                        coin, tray, pay_out, game_count, state_json,
                        total_pay_in, total_pay_out, total_game_count,
                        total_bonus_count, total_bonus_pay_out, total_big_bonus_count,
                        tall_mode, stats_history_json
                    ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    ON DUPLICATE KEY UPDATE
                        world_name = VALUES(world_name),
                        x = VALUES(x),
                        y = VALUES(y),
                        z = VALUES(z),
                        facing = VALUES(facing),
                        frame_visible = VALUES(frame_visible),
                        frame_glowing = VALUES(frame_glowing),
                        machine_type = VALUES(machine_type),
                        setting_id = VALUES(setting_id),
                        coin = VALUES(coin),
                        tray = VALUES(tray),
                        pay_out = VALUES(pay_out),
                        game_count = VALUES(game_count),
                        state_json = VALUES(state_json),
                        total_pay_in = VALUES(total_pay_in),
                        total_pay_out = VALUES(total_pay_out),
                        total_game_count = VALUES(total_game_count),
                        total_bonus_count = VALUES(total_bonus_count),
                        total_bonus_pay_out = VALUES(total_bonus_pay_out),
                        total_big_bonus_count = VALUES(total_big_bonus_count),
                        tall_mode = VALUES(tall_mode),
                        stats_history_json = VALUES(stats_history_json)
                    """;
        }
        return """
                MERGE INTO slot_machines (
                    id, world_name, x, y, z, facing, frame_visible, frame_glowing,
                    machine_type, setting_id,
                    coin, tray, pay_out, game_count, state_json,
                    total_pay_in, total_pay_out, total_game_count,
                    total_bonus_count, total_bonus_pay_out, total_big_bonus_count,
                    tall_mode, stats_history_json
                ) KEY (id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """;
    }

    private static void bindSaveParameters(PreparedStatement ps, MachineRecord r) throws SQLException {
        SlotStats stats = r.stats();
        ps.setString(1, r.id().toString());
        ps.setString(2, r.worldName());
        ps.setInt(3, r.x());
        ps.setInt(4, r.y());
        ps.setInt(5, r.z());
        ps.setString(6, r.facing());
        ps.setBoolean(7, r.frameVisible());
        ps.setBoolean(8, r.frameGlowing());
        ps.setString(9, r.machineType().asString());
        ps.setInt(10, r.settingId());
        ps.setLong(11, r.coin());
        ps.setLong(12, r.tray());
        ps.setLong(13, r.payOut());
        ps.setLong(14, r.gameCount());
        if (r.stateJson() != null) {
            ps.setString(15, r.stateJson());
        } else {
            ps.setNull(15, Types.VARCHAR);
        }
        ps.setLong(16, stats.totalPayIn);
        ps.setLong(17, stats.totalPayOut);
        ps.setLong(18, stats.totalGameCount);
        ps.setInt(19, stats.totalBonusCount);
        ps.setInt(20, stats.totalBonusPayOut);
        ps.setInt(21, stats.totalBigBonusCount);
        ps.setBoolean(22, r.tallMode());
        ps.setString(23, stats.serializeHistoryJson());
    }

    @Override
    public void save(MachineRecord r) {
        String sql = buildSaveSql(db.isMySql());
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            bindSaveParameters(ps, r);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save machine " + r.id(), e);
        }
    }

    @Override
    public void saveAll(List<MachineRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        String sql = buildSaveSql(db.isMySql());
        try (Connection conn = db.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (MachineRecord record : records) {
                    bindSaveParameters(ps, record);
                    ps.addBatch();
                }
                ps.executeBatch();
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    e.addSuppressed(rollbackEx);
                }
                if (e instanceof RuntimeException re) {
                    throw re;
                }
                throw new RuntimeException("Failed to batch save " + records.size() + " machine(s)", e);
            } finally {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                    // Connection will be discarded by HikariCP if it is broken
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to batch save " + records.size() + " machine(s)", e);
        }
    }

    @Override
    public void delete(UUID id) {
        deleteById(id);
    }

    @Override
    public boolean deleteById(UUID id) {
        String sql = "DELETE FROM slot_machines WHERE id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id.toString());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete machine " + id, e);
        }
    }

    private MachineRecord mapRow(ResultSet rs) throws SQLException {
        String rawType = rs.getString("machine_type");
        Key typeKey = SlotMachineRegistry.parseKey(rawType);
        if (typeKey == null) {
            throw new SQLException("Invalid machine_type key in database: " + rawType);
        }
        SlotStats stats = new SlotStats();
        stats.totalPayIn = rs.getLong("total_pay_in");
        stats.totalPayOut = rs.getLong("total_pay_out");
        stats.totalGameCount = rs.getLong("total_game_count");
        stats.totalBonusCount = rs.getInt("total_bonus_count");
        stats.totalBonusPayOut = rs.getInt("total_bonus_pay_out");
        stats.totalBigBonusCount = rs.getInt("total_big_bonus_count");
        stats.loadHistoryJson(rs.getString("stats_history_json"));
        boolean tallMode = rs.getBoolean("tall_mode");
        return new MachineRecord(
                UUID.fromString(rs.getString("id")),
                rs.getString("world_name"),
                rs.getInt("x"),
                rs.getInt("y"),
                rs.getInt("z"),
                rs.getString("facing"),
                rs.getBoolean("frame_visible"),
                rs.getBoolean("frame_glowing"),
                typeKey,
                rs.getInt("setting_id"),
                rs.getLong("coin"),
                rs.getLong("tray"),
                rs.getLong("pay_out"),
                rs.getLong("game_count"),
                rs.getString("state_json"),
                stats,
                tallMode
        );
    }
}
