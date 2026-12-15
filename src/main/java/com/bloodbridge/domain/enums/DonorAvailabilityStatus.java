package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

/**
 * Availability state of a registered blood donor.
 */
public enum DonorAvailabilityStatus {
    AVAILABLE,
    TEMPORARILY_UNAVAILABLE,
    INACTIVE;

    public String dbCode() {
        return name();
    }

    public static DonorAvailabilityStatus fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Donor availability status must not be blank.");
        }
        try {
            return DonorAvailabilityStatus.valueOf(dbCode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Unknown donor availability status: " + dbCode, ex);
        }
    }
}
