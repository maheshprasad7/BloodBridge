package com.bloodbridge.common.exception;

/**
 * Thrown when an operation violates a domain business rule
 * (e.g., registering inventory under an inactive hospital).
 */
public class BusinessRuleException extends BloodBridgeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
