// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.sabafly.slotmachine.config.PluginConfig;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager implements AutoCloseable {
    private final HikariDataSource dataSource;
    private final boolean mysql;

    public DatabaseManager(Path dataFolder, PluginConfig.Database config) throws SQLException {
        HikariConfig hikari = new HikariConfig();
        this.mysql = "mysql".equalsIgnoreCase(config.type);
        if (this.mysql) {
            hikari.setJdbcUrl("jdbc:mysql://" + config.host + ":" + config.port + "/" + config.name + "?useSSL=false&allowPublicKeyRetrieval=true");
            hikari.setUsername(config.username);
            hikari.setPassword(config.password);
            hikari.setMaximumPoolSize(10);
        } else {
            Path dbFile = dataFolder.resolve(config.file).toAbsolutePath();
            hikari.setDriverClassName("org.h2.Driver");
            hikari.setJdbcUrl("jdbc:h2:file:" + dbFile + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE");
            hikari.setMaximumPoolSize(5);
        }
        hikari.setPoolName("SlotMachine-Pool");
        this.dataSource = new HikariDataSource(hikari);
        try {
            initializeSchema();
        } catch (SQLException | RuntimeException e) {
            this.dataSource.close();
            throw e;
        }
    }

    public DatabaseManager(String jdbcUrl) throws SQLException {
        this.mysql = jdbcUrl.startsWith("jdbc:mysql:");
        HikariConfig hikari = new HikariConfig();
        if (!this.mysql) {
            hikari.setDriverClassName("org.h2.Driver");
        }
        hikari.setJdbcUrl(jdbcUrl);
        hikari.setMaximumPoolSize(5);
        hikari.setPoolName("SlotMachine-TestPool");
        this.dataSource = new HikariDataSource(hikari);
        try {
            initializeSchema();
        } catch (SQLException | RuntimeException e) {
            this.dataSource.close();
            throw e;
        }
    }

    public boolean isMySql() {
        return mysql;
    }

    private void initializeSchema() throws SQLException {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS slot_medals (
                        player_uuid VARCHAR(36) PRIMARY KEY,
                        player_name VARCHAR(32),
                        balance BIGINT NOT NULL DEFAULT 0,
                        daily_used BIGINT NOT NULL DEFAULT 0,
                        last_used_date DATE
                    )
                    """);
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS slot_balls (
                        player_uuid VARCHAR(36) PRIMARY KEY,
                        player_name VARCHAR(32),
                        balance BIGINT NOT NULL DEFAULT 0,
                        daily_used BIGINT NOT NULL DEFAULT 0,
                        last_used_date DATE
                    )
                    """);
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS slot_machines (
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
                        total_big_bonus_count INT NOT NULL DEFAULT 0,
                        tall_mode BOOLEAN NOT NULL DEFAULT FALSE,
                        stats_history_json TEXT
                    )
                    """);
            ensureColumnExists(conn, stmt, "slot_machines", "tall_mode", "BOOLEAN NOT NULL DEFAULT FALSE");
            ensureColumnExists(conn, stmt, "slot_machines", "stats_history_json", "TEXT");
            ensureLocationIndex(stmt);
        }
    }

    private void ensureColumnExists(Connection conn, Statement stmt, String tableName, String columnName, String columnDef) throws SQLException {
        var meta = conn.getMetaData();
        String catalog = conn.getCatalog();
        String schema = conn.getSchema();
        boolean found = false;
        for (String t : new String[]{tableName, tableName.toUpperCase()}) {
            try (var rs = meta.getColumns(catalog, schema, t, null)) {
                while (rs.next()) {
                    String col = rs.getString("COLUMN_NAME");
                    if (col != null && col.equalsIgnoreCase(columnName)) {
                        found = true;
                        break;
                    }
                }
            }
            if (found) break;
        }
        if (!found) {
            stmt.execute("ALTER TABLE " + tableName + " ADD COLUMN " + columnName + " " + columnDef);
        }
    }

    private void ensureLocationIndex(Statement stmt) throws SQLException {
        if (mysql) {
            try {
                stmt.execute("CREATE INDEX idx_slot_machines_location ON slot_machines (world_name, x, z)");
            } catch (SQLException e) {
                // MySQL error 1061: Duplicate key name (index already exists)
                if (e.getErrorCode() != 1061) {
                    throw e;
                }
            }
        } else {
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_slot_machines_location ON slot_machines (world_name, x, z)");
        }
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    @Override
    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
