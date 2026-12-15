package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

/**
 * Origin of a blood request: an authorized hospital or a patient's family (subject to verification).
 */
public enum RequestSource {
    HOSPITAL,
    PATIENT_FAMILY;

    public String dbCode() {
        return name();
    }

    public static RequestSource fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Request source must not be blank.");
        }
        try {
            return RequestSource.valueOf(dbCode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Unknown request source: " + dbCode, ex);
        }
    }
}
