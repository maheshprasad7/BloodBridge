package com.bloodbridge.common.exception;

/**
 * Thrown when required external configuration is missing, unreadable, or invalid.
 */
public class ConfigurationException extends BloodBridgeException {

    public ConfigurationException(String message) {
        super(message);
    }

    public ConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}
