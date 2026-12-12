package com.bloodbridge.infrastructure.database;

import com.bloodbridge.common.exception.ConfigurationException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

/**
 * Immutable database connection settings loaded from environment variables
 * and/or an external properties file. Credentials are never hardcoded or
 * included in {@link #toString()}.
 */
public final class DatabaseConfig {

    public static final String ENV_DB_URL = "BLOODBRIDGE_DB_URL";
    public static final String ENV_DB_USER = "BLOODBRIDGE_DB_USER";
    public static final String ENV_DB_PASSWORD = "BLOODBRIDGE_DB_PASSWORD";
    public static final String ENV_DB_CONNECT_TIMEOUT = "BLOODBRIDGE_DB_CONNECT_TIMEOUT_SECONDS";
    public static final String ENV_DB_CONFIG_PATH = "BLOODBRIDGE_DB_CONFIG";

    public static final String PROP_URL = "db.url";
    public static final String PROP_USERNAME = "db.username";
    public static final String PROP_PASSWORD = "db.password";
    public static final String PROP_CONNECT_TIMEOUT = "db.connectTimeoutSeconds";

    public static final Path DEFAULT_CONFIG_PATH = Path.of("config", "database.properties");
    public static final int DEFAULT_CONNECT_TIMEOUT_SECONDS = 5;

    private final String url;
    private final String username;
    private final String password;
    private final int connectTimeoutSeconds;

    public DatabaseConfig(String url, String username, String password, int connectTimeoutSeconds) {
        this.url = requireNonBlank(url, "Database URL (db.url / BLOODBRIDGE_DB_URL)");
        if (!this.url.startsWith("jdbc:mysql:")) {
            throw new ConfigurationException("Database URL must be a MySQL JDBC URL starting with 'jdbc:mysql:'.");
        }
        this.username = requireNonBlank(username, "Database username (db.username / BLOODBRIDGE_DB_USER)");
        if (password == null || password.isBlank()) {
            throw new ConfigurationException("Database password (db.password / BLOODBRIDGE_DB_PASSWORD) must not be blank.");
        }
        if (connectTimeoutSeconds <= 0) {
            throw new ConfigurationException("Database connect timeout must be greater than 0 seconds.");
        }
        this.password = password;
        this.connectTimeoutSeconds = connectTimeoutSeconds;
    }

    /**
     * Loads configuration from the runtime environment and default properties file.
     * Environment variables take precedence over file properties.
     */
    public static DatabaseConfig load() {
        return load(System.getenv(), null);
    }

    /**
     * Loads configuration using the supplied environment map and optional explicit
     * properties file path. Exposed for deterministic testing without mutating process env.
     */
    public static DatabaseConfig load(Map<String, String> env, Path explicitConfigPath) {
        Objects.requireNonNull(env, "Environment map must not be null");
        Properties fileProps = loadPropertiesIfAvailable(env, explicitConfigPath);

        String url = resolveValue(env, ENV_DB_URL, fileProps, PROP_URL);
        String username = resolveValue(env, ENV_DB_USER, fileProps, PROP_USERNAME);
        String password = resolveValue(env, ENV_DB_PASSWORD, fileProps, PROP_PASSWORD);
        String timeoutRaw = resolveValue(env, ENV_DB_CONNECT_TIMEOUT, fileProps, PROP_CONNECT_TIMEOUT);

        int timeoutSeconds = parseTimeout(timeoutRaw);
        return new DatabaseConfig(url, username, password, timeoutSeconds);
    }

    private static Properties loadPropertiesIfAvailable(Map<String, String> env, Path explicitConfigPath) {
        Properties props = new Properties();
        Path targetPath = explicitConfigPath;
        boolean pathWasExplicit = explicitConfigPath != null;

        if (targetPath == null) {
            String envPath = env.get(ENV_DB_CONFIG_PATH);
            if (envPath != null && !envPath.isBlank()) {
                targetPath = Path.of(envPath.trim());
                pathWasExplicit = true;
            } else {
                targetPath = DEFAULT_CONFIG_PATH;
            }
        }

        if (!Files.exists(targetPath)) {
            if (pathWasExplicit) {
                throw new ConfigurationException("Database configuration file not found: " + targetPath);
            }
            return props;
        }

        try (InputStream in = Files.newInputStream(targetPath)) {
            props.load(in);
            return props;
        } catch (IOException ex) {
            throw new ConfigurationException("Failed to read database configuration file: " + targetPath, ex);
        }
    }

    private static String resolveValue(Map<String, String> env, String envKey, Properties props, String propKey) {
        String envVal = env.get(envKey);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        String propVal = props.getProperty(propKey);
        return propVal != null ? propVal.trim() : null;
    }

    private static int parseTimeout(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_CONNECT_TIMEOUT_SECONDS;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw new ConfigurationException("Invalid connect timeout value: '" + raw + "'", ex);
        }
    }

    private static String requireNonBlank(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ConfigurationException(label + " is required but was missing or blank.");
        }
        return value.trim();
    }

    public String url() {
        return url;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public int connectTimeoutSeconds() {
        return connectTimeoutSeconds;
    }

    @Override
    public String toString() {
        return "DatabaseConfig[url=" + url
                + ", username=" + username
                + ", password=****"
                + ", connectTimeoutSeconds=" + connectTimeoutSeconds + "]";
    }
}
