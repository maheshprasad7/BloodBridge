package com.bloodbridge.infrastructure.database;

import com.bloodbridge.common.exception.ConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseConfigTest {

    @Test
    void loadsFromEnvironmentVariablesWithoutPropertiesFile() {
        Map<String, String> env = Map.of(
                DatabaseConfig.ENV_DB_URL, "jdbc:mysql://localhost:3306/bloodbridge",
                DatabaseConfig.ENV_DB_USER, "bb_user",
                DatabaseConfig.ENV_DB_PASSWORD, "synthetic_test_secret",
                DatabaseConfig.ENV_DB_CONNECT_TIMEOUT, "8"
        );

        DatabaseConfig config = DatabaseConfig.load(env, null);

        assertEquals("jdbc:mysql://localhost:3306/bloodbridge", config.url());
        assertEquals("bb_user", config.username());
        assertEquals("synthetic_test_secret", config.password());
        assertEquals(8, config.connectTimeoutSeconds());
    }

    @Test
    void loadsFromPropertiesFileAndAllowsEnvOverride(@TempDir Path tempDir) throws IOException {
        Path configFile = tempDir.resolve("database.properties");
        Files.writeString(configFile, """
                db.url=jdbc:mysql://localhost:3306/bloodbridge_file
                db.username=file_user
                db.password=file_secret
                db.connectTimeoutSeconds=10
                """);

        Map<String, String> env = Map.of(
                DatabaseConfig.ENV_DB_USER, "env_override_user"
        );

        DatabaseConfig config = DatabaseConfig.load(env, configFile);

        assertEquals("jdbc:mysql://localhost:3306/bloodbridge_file", config.url());
        assertEquals("env_override_user", config.username());
        assertEquals("file_secret", config.password());
        assertEquals(10, config.connectTimeoutSeconds());
    }

    @Test
    void rejectsMissingExplicitConfigFile(@TempDir Path tempDir) {
        Path missing = tempDir.resolve("does-not-exist.properties");
        assertThrows(ConfigurationException.class, () -> DatabaseConfig.load(Map.of(), missing));
    }

    @Test
    void rejectsNonMysqlJdbcUrl() {
        assertThrows(ConfigurationException.class, () ->
                new DatabaseConfig("jdbc:postgresql://localhost:5432/db", "user", "pass", 5));
    }

    @Test
    void rejectsBlankPasswordOrNonPositiveTimeout() {
        assertThrows(ConfigurationException.class, () ->
                new DatabaseConfig("jdbc:mysql://localhost:3306/bloodbridge", "user", "   ", 5));
        assertThrows(ConfigurationException.class, () ->
                new DatabaseConfig("jdbc:mysql://localhost:3306/bloodbridge", "user", "pass", 0));
    }

    @Test
    void toStringMasksPassword() {
        DatabaseConfig config = new DatabaseConfig(
                "jdbc:mysql://localhost:3306/bloodbridge",
                "bb_user",
                "super_secret_value",
                5
        );

        String rendered = config.toString();
        assertTrue(rendered.contains("password=****"));
        assertFalse(rendered.contains("super_secret_value"));
    }

    @Test
    void jdbcConnectionFactoryRejectsNullConfig() {
        assertThrows(NullPointerException.class, () -> new JdbcConnectionFactory(null));
    }
}
