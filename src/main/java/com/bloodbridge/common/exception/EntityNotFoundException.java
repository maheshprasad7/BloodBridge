package com.bloodbridge.common.exception;

/**
 * Thrown when a requested domain entity (such as a Hospital or BloodUnit) cannot be found.
 */
public class EntityNotFoundException extends BloodBridgeException {

    public EntityNotFoundException(String message) {
        super(message);
    }

    public EntityNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
