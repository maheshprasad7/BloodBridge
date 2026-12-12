package com.bloodbridge.common.exception;

/**
 * Thrown when domain or input boundary validation rules are violated.
 */
public class ValidationException extends BloodBridgeException {

    public ValidationException(String message) {
        super(message);
    }

    public ValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
