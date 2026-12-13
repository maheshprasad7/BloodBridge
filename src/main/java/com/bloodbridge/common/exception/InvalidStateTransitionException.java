package com.bloodbridge.common.exception;

/**
 * Thrown when a requested entity lifecycle status transition violates domain rules
 * (e.g., returning an ALLOCATED or EXPIRED blood unit directly to AVAILABLE).
 */
public class InvalidStateTransitionException extends BloodBridgeException {

    public InvalidStateTransitionException(String message) {
        super(message);
    }
}
