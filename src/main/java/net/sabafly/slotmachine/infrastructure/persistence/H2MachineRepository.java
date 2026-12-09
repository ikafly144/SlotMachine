package net.sabafly.slotmachine.infrastructure.persistence;

import net.sabafly.slotmachine.domain.machine.MachineRecord;
import net.sabafly.slotmachine.domain.slot.*;

import java.sql.*;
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

    @Override
    public void save(MachineRecord r) {
        String sql = """
                MERGE INTO slot_machines (
                    id, world_name, x, y, z, facing, frame_visible, frame_glowing,
                    wheel_set, setting_set, setting_id,
                    coin, pay_out, est_flag, est_cherry, est_early, game_count,
                    bonus_coin_count, bonus_flag, bonus_announced, replay,
                    total_pay_in, total_pay_out, total_game_count,
                    total_bonus_count, total_bonus_pay_out, total_big_bonus_count
                ) KEY (id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """;
        SlotRamData ram = r.ramData();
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
            ps.setString(9, r.wheelSet().name());
            ps.setString(10, r.settingSet().name());
            ps.setInt(11, r.settingId());

            ps.setLong(12, ram.coin);
            ps.setLong(13, ram.payOut);
            if (ram.estOutcome != null) {
                ps.setString(14, ram.estOutcome.flag().name());
                ps.setBoolean(15, ram.estOutcome.withCherry());
                ps.setBoolean(16, ram.estOutcome.earlyAnnounce());
            } else {
                ps.setNull(14, Types.VARCHAR);
                ps.setBoolean(15, false);
                ps.setBoolean(16, false);
            }
            ps.setLong(17, ram.gameCount);
            ps.setInt(18, ram.bonusCoinCount);
            if (ram.bonusFlag != null) {
                ps.setString(19, ram.bonusFlag.name());
            } else {
                ps.setNull(19, Types.VARCHAR);
            }
            ps.setBoolean(20, ram.bonusAnnounced);
            ps.setBoolean(21, ram.replay);

            ps.setLong(22, stats.totalPayIn);
            ps.setLong(23, stats.totalPayOut);
            ps.setLong(24, stats.totalGameCount);
            ps.setInt(25, stats.totalBonusCount);
            ps.setInt(26, stats.totalBonusPayOut);
            ps.setInt(27, stats.totalBigBonusCount);

            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save machine: " + r.id(), e);
        }
    }

    @Override
    public void delete(UUID id) {
        String sql = "DELETE FROM slot_machines WHERE id = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id.toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete machine: " + id, e);
        }
    }

    private MachineRecord mapRow(ResultSet rs) throws SQLException {
        SlotRamData ram = new SlotRamData();
        ram.coin = rs.getLong("coin");
        ram.payOut = rs.getLong("pay_out");
        String estFlagStr = rs.getString("est_flag");
        if (estFlagStr != null) {
            ram.estOutcome = new SpinOutcome(
                    Flag.valueOf(estFlagStr),
                    rs.getBoolean("est_cherry"),
                    rs.getBoolean("est_early")
            );
        }
        ram.gameCount = rs.getLong("game_count");
        ram.bonusCoinCount = rs.getInt("bonus_coin_count");
        String bonusFlagStr = rs.getString("bonus_flag");
        if (bonusFlagStr != null) {
            ram.bonusFlag = Flag.valueOf(bonusFlagStr);
        }
        ram.bonusAnnounced = rs.getBoolean("bonus_announced");
        ram.replay = rs.getBoolean("replay");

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
                WheelSet.valueOf(rs.getString("wheel_set")),
                SettingSet.valueOf(rs.getString("setting_set")),
                rs.getInt("setting_id"),
                ram,
                stats
        );
    }
}
