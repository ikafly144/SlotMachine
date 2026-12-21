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
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

public class DatabaseManager implements AutoCloseable {
    private static final List<String> ALLOWED_SSL_MODE_LIST = List.of(
            "DISABLED",
            "PREFERRED",
            "REQUIRED",
            "VERIFY_CA",
            "VERIFY_IDENTITY"
    );
    private static final Set<String> ALLOWED_SSL_MODES = Set.copyOf(ALLOWED_SSL_MODE_LIST);

    private final HikariDataSource dataSource;
    private final boolean mysql;

    public DatabaseManager(Path dataFolder, PluginConfig.Database config) throws SQLException {
        this(dataFolder, config, Logger.getLogger(DatabaseManager.class.getName()));
    }

    public DatabaseManager(Path dataFolder, PluginConfig.Database config, Logger logger) throws SQLException {
        this.mysql = "mysql".equalsIgnoreCase(config.type);
        HikariConfig hikari;
        if (this.mysql) {
            hikari = buildMySqlHikariConfig(config, logger);
        } else {
            hikari = new HikariConfig();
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

    static HikariConfig buildMySqlHikariConfig(PluginConfig.Database config) {
        return buildMySqlHikariConfig(config, Logger.getLogger(DatabaseManager.class.getName()));
    }

    static HikariConfig buildMySqlHikariConfig(PluginConfig.Database config, Logger logger) {
        if (config == null) {
            throw new IllegalArgumentException("Database configuration must not be null");
        }
        String normalizedSslMode = config.sslMode == null ? "" : config.sslMode.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_SSL_MODES.contains(normalizedSslMode)) {
            throw new IllegalArgumentException(
                    "Invalid MySQL ssl-mode '" + config.sslMode + "'. Allowed values: " + String.join(", ", ALLOWED_SSL_MODE_LIST)
            );
        }

        if (logger != null && !isLoopbackHost(config.host)) {
            if ("DISABLED".equals(normalizedSslMode)) {
                logger.warning("MySQL connection to non-loopback host '" + config.host
                        + "' has ssl-mode=DISABLED; database traffic will not be encrypted.");
            }
            if (config.allowPublicKeyRetrieval) {
                logger.warning("MySQL connection to non-loopback host '" + config.host
                        + "' has allow-public-key-retrieval=true; unauthenticated RSA public key retrieval is enabled.");
            }
        }

        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl("jdbc:mysql://" + config.host + ":" + config.port + "/" + config.name);
        hikari.setUsername(config.username);
        hikari.setPassword(config.password);
        hikari.setMaximumPoolSize(10);
        hikari.addDataSourceProperty("sslMode", normalizedSslMode);
        hikari.addDataSourceProperty("allowPublicKeyRetrieval", String.valueOf(config.allowPublicKeyRetrieval));
        hikari.addDataSourceProperty("rewriteBatchedStatements", "true");
        return hikari;
    }

    static boolean isLoopbackHost(String host) {
        if (host == null) {
            return false;
        }
        String normalized = host.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return false;
        }
        if (normalized.startsWith("[") && normalized.endsWith("]") && normalized.length() > 2) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        if ("localhost".equals(normalized) || "localhost.".equals(normalized)
                || "::1".equals(normalized) || "0:0:0:0:0:0:0:1".equals(normalized)) {
            return true;
        }
        String[] parts = normalized.split("\\.", -1);
        if (parts.length == 4) {
            try {
                int first = Integer.parseInt(parts[0]);
                int second = Integer.parseInt(parts[1]);
                int third = Integer.parseInt(parts[2]);
                int fourth = Integer.parseInt(parts[3]);
                return first == 127
                        && second >= 0 && second <= 255
                        && third >= 0 && third <= 255
                        && fourth >= 0 && fourth <= 255;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        return false;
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
