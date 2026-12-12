package com.bloodbridge.infrastructure.database;

import com.bloodbridge.common.exception.DatabaseException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Properties;

/**
 * JDBC {@link ConnectionFactory} backed by {@link DriverManager} and {@link DatabaseConfig}.
 */
public final class JdbcConnectionFactory implements ConnectionFactory {

    private final DatabaseConfig config;

    public JdbcConnectionFactory(DatabaseConfig config) {
        this.config = Objects.requireNonNull(config, "DatabaseConfig must not be null");
    }

    @Override
    public Connection getConnection() {
        Properties props = new Properties();
        props.setProperty("user", config.username());
        props.setProperty("password", config.password());
        props.setProperty("connectTimeout", String.valueOf(config.connectTimeoutSeconds() * 1000L));

        try {
            return DriverManager.getConnection(config.url(), props);
        } catch (SQLException ex) {
            throw new DatabaseException(
                    "Unable to establish JDBC connection to " + config.url()
                            + " (SQLState=" + ex.getSQLState() + ", errorCode=" + ex.getErrorCode() + ")",
                    ex
            );
        }
    }

    @Override
    public void verifyConnectivity() {
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT 1");
             ResultSet resultSet = statement.executeQuery()) {
            if (!resultSet.next() || resultSet.getInt(1) != 1) {
                throw new DatabaseException("Database connectivity check returned an unexpected result.");
            }
        } catch (SQLException ex) {
            throw new DatabaseException(
                    "Database connectivity verification failed (SQLState=" + ex.getSQLState() + ")",
                    ex
            );
        }
    }
}
