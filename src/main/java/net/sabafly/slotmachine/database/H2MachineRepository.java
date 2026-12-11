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
import java.util.List;
import java.util.UUID;

public class H2MachineRepository implements MachineRepository {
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

    static String buildSaveSql(boolean isMySql) {
        if (isMySql) {
            return """
                    INSERT INTO slot_machines (
                        id, world_name, x, y, z, facing, frame_visible, frame_glowing,
                        machine_type, setting_id,
                        coin, tray, pay_out, game_count, state_json,
                        total_pay_in, total_pay_out, total_game_count,
                        total_bonus_count, total_bonus_pay_out, total_big_bonus_count
                    ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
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
                        total_big_bonus_count = VALUES(total_big_bonus_count)
                    """;
        }
        return """
                MERGE INTO slot_machines (
                    id, world_name, x, y, z, facing, frame_visible, frame_glowing,
                    machine_type, setting_id,
                    coin, tray, pay_out, game_count, state_json,
                    total_pay_in, total_pay_out, total_game_count,
                    total_bonus_count, total_bonus_pay_out, total_big_bonus_count
                ) KEY (id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """;
    }

    @Override
    public void save(MachineRecord r) {
        String sql = buildSaveSql(db.isMySql());
        SlotStats stats = r.stats();
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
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
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save machine " + r.id(), e);
        }
    }

    @Override
    public void delete(UUID id) {
        String sql = "DELETE FROM slot_machines WHERE id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id.toString());
            ps.executeUpdate();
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
                stats
        );
    }
}
