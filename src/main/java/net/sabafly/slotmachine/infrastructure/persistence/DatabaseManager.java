package net.sabafly.slotmachine.infrastructure.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.sabafly.slotmachine.infrastructure.config.PluginConfig;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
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
                    CREATE TABLE IF NOT EXISTS slot_machines (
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
                        tray BIGINT NOT NULL DEFAULT 0,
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
            if (!hasColumn(conn, "slot_machines", "tray")) {
                stmt.execute("ALTER TABLE slot_machines ADD COLUMN tray BIGINT NOT NULL DEFAULT 0");
            }
        }
    }

    private static boolean hasColumn(Connection conn, String tableName, String columnName) throws SQLException {
        DatabaseMetaData meta = conn.getMetaData();
        String catalog = conn.getCatalog();
        String schema = conn.getSchema();
        for (String tableCandidate : new String[]{tableName, tableName.toUpperCase()}) {
            try (ResultSet rs = meta.getColumns(catalog, schema, tableCandidate, null)) {
                while (rs.next()) {
                    String found = rs.getString("COLUMN_NAME");
                    if (columnName.equalsIgnoreCase(found)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    @Override
    public void close() {
        if (!dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
