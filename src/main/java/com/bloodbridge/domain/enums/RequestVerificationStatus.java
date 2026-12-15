package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

/**
 * Verification status governing whether a blood request is confirmed and visible to donors.
 */
public enum RequestVerificationStatus {
    VERIFIED,
    PENDING_VERIFICATION,
    REJECTED;

    public String dbCode() {
        return name();
    }

    public static RequestVerificationStatus fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Verification status must not be blank.");
        }
        try {
            return RequestVerificationStatus.valueOf(dbCode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Unknown verification status: " + dbCode, ex);
        }
    }
}
