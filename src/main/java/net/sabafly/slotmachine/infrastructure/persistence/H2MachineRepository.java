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

    static String buildSaveSql(boolean isMySql) {
        if (isMySql) {
            return """
                    INSERT INTO slot_machines (
                        id, world_name, x, y, z, facing, frame_visible, frame_glowing,
                        wheel_set, setting_set, setting_id,
                        coin, tray, pay_out, est_flag, est_cherry, est_early, game_count,
                        bonus_coin_count, bonus_flag, bonus_announced, replay,
                        total_pay_in, total_pay_out, total_game_count,
                        total_bonus_count, total_bonus_pay_out, total_big_bonus_count
                    ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                    ON DUPLICATE KEY UPDATE
                        world_name = VALUES(world_name),
                        x = VALUES(x),
                        y = VALUES(y),
                        z = VALUES(z),
                        facing = VALUES(facing),
                        frame_visible = VALUES(frame_visible),
                        frame_glowing = VALUES(frame_glowing),
                        wheel_set = VALUES(wheel_set),
                        setting_set = VALUES(setting_set),
                        setting_id = VALUES(setting_id),
                        coin = VALUES(coin),
                        tray = VALUES(tray),
                        pay_out = VALUES(pay_out),
                        est_flag = VALUES(est_flag),
                        est_cherry = VALUES(est_cherry),
                        est_early = VALUES(est_early),
                        game_count = VALUES(game_count),
                        bonus_coin_count = VALUES(bonus_coin_count),
                        bonus_flag = VALUES(bonus_flag),
                        bonus_announced = VALUES(bonus_announced),
                        replay = VALUES(replay),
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
                    wheel_set, setting_set, setting_id,
                    coin, tray, pay_out, est_flag, est_cherry, est_early, game_count,
                    bonus_coin_count, bonus_flag, bonus_announced, replay,
                    total_pay_in, total_pay_out, total_game_count,
                    total_bonus_count, total_bonus_pay_out, total_big_bonus_count
                ) KEY (id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """;
    }

    @Override
    public void save(MachineRecord r) {
        String sql = buildSaveSql(db.isMySql());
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
            ps.setLong(13, ram.tray);
            ps.setLong(14, ram.payOut);
            if (ram.estOutcome != null) {
                ps.setString(15, ram.estOutcome.flag().name());
                ps.setBoolean(16, ram.estOutcome.withCherry());
                ps.setBoolean(17, ram.estOutcome.earlyAnnounce());
            } else {
                ps.setNull(15, Types.VARCHAR);
                ps.setBoolean(16, false);
                ps.setBoolean(17, false);
            }
            ps.setLong(18, ram.gameCount);
            ps.setInt(19, ram.bonusCoinCount);
            if (ram.bonusFlag != null) {
                ps.setString(20, ram.bonusFlag.name());
            } else {
                ps.setNull(20, Types.VARCHAR);
            }
            ps.setBoolean(21, ram.bonusAnnounced);
            ps.setBoolean(22, ram.replay);

            ps.setLong(23, stats.totalPayIn);
            ps.setLong(24, stats.totalPayOut);
            ps.setLong(25, stats.totalGameCount);
            ps.setInt(26, stats.totalBonusCount);
            ps.setInt(27, stats.totalBonusPayOut);
            ps.setInt(28, stats.totalBigBonusCount);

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
        ram.tray = rs.getLong("tray");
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
