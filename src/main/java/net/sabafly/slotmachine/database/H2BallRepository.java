// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.database;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class H2BallRepository implements BallRepository {
    private final DatabaseManager db;

    public H2BallRepository(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public Optional<BallAccount> findByUuid(UUID uuid) {
        String sql = "SELECT player_uuid, player_name, balance, daily_used, last_used_date FROM slot_balls WHERE player_uuid = ?";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to query ball account by uuid: " + uuid, e);
        }
        return Optional.empty();
    }

    @Override
    public Optional<BallAccount> findByName(String name) {
        String sql = "SELECT player_uuid, player_name, balance, daily_used, last_used_date FROM slot_balls WHERE LOWER(player_name) = LOWER(?) LIMIT 1";
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to query ball account by name: " + name, e);
        }
        return Optional.empty();
    }

    @Override
    public List<BallAccount> findAll() {
        String sql = "SELECT player_uuid, player_name, balance, daily_used, last_used_date FROM slot_balls";
        List<BallAccount> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to list ball accounts", e);
        }
        return list;
    }

    static String buildUpsertSql(boolean isMySql) {
        if (isMySql) {
            return """
                    INSERT INTO slot_balls (player_uuid, player_name, balance, daily_used, last_used_date)
                    VALUES (?, ?, ?, ?, ?)
                    ON DUPLICATE KEY UPDATE
                        player_name = VALUES(player_name),
                        balance = VALUES(balance),
                        daily_used = VALUES(daily_used),
                        last_used_date = VALUES(last_used_date)
                    """;
        }
        return """
                MERGE INTO slot_balls (player_uuid, player_name, balance, daily_used, last_used_date)
                KEY (player_uuid)
                VALUES (?, ?, ?, ?, ?)
                """;
    }

    @Override
    public void upsert(BallAccount account) {
        String sql = buildUpsertSql(db.isMySql());
        try (Connection conn = db.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, account.playerUuid().toString());
            ps.setString(2, account.playerName());
            ps.setLong(3, account.balance());
            ps.setLong(4, account.dailyUsed());
            if (account.lastUsedDate() != null) {
                ps.setDate(5, Date.valueOf(account.lastUsedDate()));
            } else {
                ps.setNull(5, Types.DATE);
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to upsert ball account: " + account.playerUuid(), e);
        }
    }

    private BallAccount mapRow(ResultSet rs) throws SQLException {
        Date date = rs.getDate("last_used_date");
        LocalDate localDate = date != null ? date.toLocalDate() : null;
        return new BallAccount(
                UUID.fromString(rs.getString("player_uuid")),
                rs.getString("player_name"),
                rs.getLong("balance"),
                rs.getLong("daily_used"),
                localDate
        );
    }
}
