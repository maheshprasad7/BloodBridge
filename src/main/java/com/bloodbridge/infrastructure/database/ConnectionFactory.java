package com.bloodbridge.infrastructure.database;

import java.sql.Connection;

/**
 * Abstraction for obtaining managed JDBC connections to the BloodBridge database.
 */
public interface ConnectionFactory {

    /**
     * Opens and returns a new JDBC {@link Connection}.
     * Callers are responsible for closing the connection via try-with-resources.
     *
     * @return an open JDBC connection
     */
    Connection getConnection();

    /**
     * Verifies database connectivity and query execution using a lightweight validation query.
     */
    void verifyConnectivity();
}
