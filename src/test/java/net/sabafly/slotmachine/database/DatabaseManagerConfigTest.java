// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ikafly144
package net.sabafly.slotmachine.database;

import com.zaxxer.hikari.HikariConfig;
import net.sabafly.slotmachine.config.PluginConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseManagerConfigTest {

    @Test
    void defaultsUseRequiredSslAndDisablePublicKeyRetrievalWithoutHardcodedQueryFlags() {
        PluginConfig.Database dbConfig = new PluginConfig.Database();
        dbConfig.type = "mysql";
        dbConfig.host = "db.example.com";
        dbConfig.port = 3307;
        dbConfig.name = "slots_prod";
        dbConfig.username = "slotuser";
        dbConfig.password = "secret";

        HikariConfig hikari = DatabaseManager.buildMySqlHikariConfig(dbConfig);

        assertEquals("jdbc:mysql://db.example.com:3307/slots_prod", hikari.getJdbcUrl());
        assertFalse(hikari.getJdbcUrl().contains("?"));
        assertEquals("slotuser", hikari.getUsername());
        assertEquals("secret", hikari.getPassword());
        assertEquals(10, hikari.getMaximumPoolSize());
        assertEquals("REQUIRED", hikari.getDataSourceProperties().getProperty("sslMode"));
        assertEquals("false", hikari.getDataSourceProperties().getProperty("allowPublicKeyRetrieval"));
        assertEquals("true", hikari.getDataSourceProperties().getProperty("rewriteBatchedStatements"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DISABLED", "PREFERRED", "REQUIRED", "VERIFY_CA", "VERIFY_IDENTITY"})
    void acceptsAllAllowedSslModes(String mode) {
        PluginConfig.Database dbConfig = new PluginConfig.Database();
        dbConfig.type = "mysql";
        dbConfig.sslMode = mode;

        HikariConfig hikari = DatabaseManager.buildMySqlHikariConfig(dbConfig);

        assertEquals(mode, hikari.getDataSourceProperties().getProperty("sslMode"));
    }

    @Test
    void supportsExplicitOverridesAndNormalizesSslModeCaseAndWhitespace() {
        PluginConfig.Database dbConfig = new PluginConfig.Database();
        dbConfig.type = "mysql";
        dbConfig.sslMode = "  verify_identity  ";
        dbConfig.allowPublicKeyRetrieval = true;

        HikariConfig hikari = DatabaseManager.buildMySqlHikariConfig(dbConfig);

        assertEquals("VERIFY_IDENTITY", hikari.getDataSourceProperties().getProperty("sslMode"));
        assertEquals("true", hikari.getDataSourceProperties().getProperty("allowPublicKeyRetrieval"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "INVALID", "NONE", "REQUIRED&allowPublicKeyRetrieval=true"})
    void rejectsInvalidSslModeValues(String invalidMode) {
        PluginConfig.Database dbConfig = new PluginConfig.Database();
        dbConfig.type = "mysql";
        dbConfig.sslMode = invalidMode;

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> DatabaseManager.buildMySqlHikariConfig(dbConfig)
        );
        assertTrue(ex.getMessage().contains("Invalid MySQL ssl-mode"));
    }

    @Test
    void rejectsNullSslModeAndNullConfig() {
        PluginConfig.Database dbConfig = new PluginConfig.Database();
        dbConfig.sslMode = null;

        assertThrows(IllegalArgumentException.class, () -> DatabaseManager.buildMySqlHikariConfig(dbConfig));
        assertThrows(IllegalArgumentException.class, () -> DatabaseManager.buildMySqlHikariConfig(null));
    }

    @Test
    void logsStartupWarningsForInsecureSettingsOnNonLoopbackHost() {
        PluginConfig.Database dbConfig = new PluginConfig.Database();
        dbConfig.type = "mysql";
        dbConfig.host = "db.example.com";
        dbConfig.sslMode = "DISABLED";
        dbConfig.allowPublicKeyRetrieval = true;

        List<String> warnings = new ArrayList<>();
        Logger logger = createCapturingLogger(warnings);

        DatabaseManager.buildMySqlHikariConfig(dbConfig, logger);

        assertEquals(2, warnings.size());
        assertTrue(warnings.stream().anyMatch(msg -> msg.contains("ssl-mode=DISABLED") && msg.contains("db.example.com")));
        assertTrue(warnings.stream().anyMatch(msg -> msg.contains("allow-public-key-retrieval=true") && msg.contains("db.example.com")));
    }

    @Test
    void doesNotLogWarningsForSecureDefaultsOnNonLoopbackHost() {
        PluginConfig.Database dbConfig = new PluginConfig.Database();
        dbConfig.type = "mysql";
        dbConfig.host = "db.example.com";

        List<String> warnings = new ArrayList<>();
        Logger logger = createCapturingLogger(warnings);

        DatabaseManager.buildMySqlHikariConfig(dbConfig, logger);

        assertTrue(warnings.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"localhost", "LOCALHOST", "localhost.", "127.0.0.1", "127.0.1.1", "::1", "[::1]", "0:0:0:0:0:0:0:1"})
    void doesNotLogWarningsForLoopbackHosts(String host) {
        PluginConfig.Database dbConfig = new PluginConfig.Database();
        dbConfig.type = "mysql";
        dbConfig.host = host;
        dbConfig.sslMode = "DISABLED";
        dbConfig.allowPublicKeyRetrieval = true;

        List<String> warnings = new ArrayList<>();
        Logger logger = createCapturingLogger(warnings);

        DatabaseManager.buildMySqlHikariConfig(dbConfig, logger);

        assertTrue(warnings.isEmpty(), "Expected no warnings for loopback host: " + host);
    }

    @Test
    void bundledConfigYmlMapsDefaultTlsSettings() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/config.yml")) {
            assertNotNull(in, "Expected /config.yml resource on test classpath");
            YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                    .source(() -> new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
                    .build();
            CommentedConfigurationNode node = loader.load();
            PluginConfig loaded = node.get(PluginConfig.class, new PluginConfig());

            assertEquals("REQUIRED", loaded.database.sslMode);
            assertFalse(loaded.database.allowPublicKeyRetrieval);
        }
    }

    @Test
    void yamlConfigMapsExplicitTlsOverrides() throws Exception {
        String yaml = """
                database:
                  type: mysql
                  host: db.example.com
                  port: 3306
                  name: slotmachine
                  username: root
                  password: "pw"
                  ssl-mode: VERIFY_IDENTITY
                  allow-public-key-retrieval: true
                """;
        YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                .source(() -> new BufferedReader(new StringReader(yaml)))
                .build();
        CommentedConfigurationNode node = loader.load();
        PluginConfig loaded = node.get(PluginConfig.class, new PluginConfig());

        assertEquals("VERIFY_IDENTITY", loaded.database.sslMode);
        assertTrue(loaded.database.allowPublicKeyRetrieval);

        HikariConfig hikari = DatabaseManager.buildMySqlHikariConfig(loaded.database);
        assertEquals("VERIFY_IDENTITY", hikari.getDataSourceProperties().getProperty("sslMode"));
        assertEquals("true", hikari.getDataSourceProperties().getProperty("allowPublicKeyRetrieval"));
    }

    private static Logger createCapturingLogger(List<String> warnings) {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.ALL);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                    warnings.add(record.getMessage());
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        return logger;
    }
}
