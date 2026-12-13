package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

/**
 * Lifecycle status of a hospital blood request.
 */
public enum RequestStatus {
    PENDING,
    PARTIALLY_FULFILLED,
    FULFILLED,
    CANCELLED;

    public String dbCode() {
        return name();
    }

    /**
     * Resolves a database ENUM value to {@link RequestStatus}.
     */
    public static RequestStatus fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Request status must not be blank.");
        }
        try {
            return RequestStatus.valueOf(dbCode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Unknown request status database code: " + dbCode, ex);
        }
    }
}
