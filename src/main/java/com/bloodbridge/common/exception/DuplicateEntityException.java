package com.bloodbridge.common.exception;

/**
 * Thrown when an operation attempts to create a record that violates
 * domain uniqueness constraints (e.g., duplicate hospital or blood-unit ID).
 */
public class DuplicateEntityException extends BloodBridgeException {

    public DuplicateEntityException(String message) {
        super(message);
    }

    public DuplicateEntityException(String message, Throwable cause) {
        super(message, cause);
    }
}
