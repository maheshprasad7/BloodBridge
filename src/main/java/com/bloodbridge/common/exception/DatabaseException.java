package com.bloodbridge.common.exception;

/**
 * Thrown when a database connection, transaction, or SQL operation fails.
 */
public class DatabaseException extends BloodBridgeException {

    public DatabaseException(String message) {
        super(message);
    }

    public DatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
