package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

/**
 * Facility classification for registered organizations in the BloodBridge network.
 */
public enum HospitalType {
    HOSPITAL,
    BLOOD_BANK,
    TRAUMA_CENTER;

    public static HospitalType fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Hospital type must not be blank.");
        }
        try {
            return HospitalType.valueOf(dbCode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Unknown hospital type: " + dbCode, ex);
        }
    }
}
