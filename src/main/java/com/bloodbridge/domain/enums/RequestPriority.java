package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

/**
 * Priority classification for hospital blood requests.
 */
public enum RequestPriority {
    NORMAL,
    URGENT,
    EMERGENCY;

    public String dbCode() {
        return name();
    }

    /**
     * Resolves a database ENUM value to {@link RequestPriority}, including
     * backward-compatible mappings from Stage 1 demo seed values.
     */
    public static RequestPriority fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Request priority must not be blank.");
        }
        String normalized = dbCode.trim().toUpperCase();
        return switch (normalized) {
            case "NORMAL", "STANDARD", "SCHEDULED" -> NORMAL;
            case "URGENT", "HIGH" -> URGENT;
            case "EMERGENCY", "CRITICAL" -> EMERGENCY;
            default -> throw new ValidationException("Unknown request priority database code: " + dbCode);
        };
    }
}
