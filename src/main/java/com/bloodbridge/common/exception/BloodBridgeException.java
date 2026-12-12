package com.bloodbridge.common.exception;

/**
 * Base runtime exception for all BloodBridge application errors.
 */
public class BloodBridgeException extends RuntimeException {

    public BloodBridgeException(String message) {
        super(message);
    }

    public BloodBridgeException(String message, Throwable cause) {
        super(message, cause);
    }
}
