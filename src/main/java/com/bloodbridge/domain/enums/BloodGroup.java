package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * ABO/Rh blood group classifications used across BloodBridge.
 * Maps cleanly to the Stage 1 database ENUM codes (e.g. {@code A_POS}).
 */
public enum BloodGroup {
    A_POSITIVE("A_POS", "A+"),
    A_NEGATIVE("A_NEG", "A-"),
    B_POSITIVE("B_POS", "B+"),
    B_NEGATIVE("B_NEG", "B-"),
    AB_POSITIVE("AB_POS", "AB+"),
    AB_NEGATIVE("AB_NEG", "AB-"),
    O_POSITIVE("O_POS", "O+"),
    O_NEGATIVE("O_NEG", "O-");

    private static final Map<String, BloodGroup> BY_DB_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(BloodGroup::dbCode, Function.identity()));

    private final String dbCode;
    private final String displayLabel;

    BloodGroup(String dbCode, String displayLabel) {
        this.dbCode = dbCode;
        this.displayLabel = displayLabel;
    }

    public String dbCode() {
        return dbCode;
    }

    public String displayLabel() {
        return displayLabel;
    }

    /**
     * Resolves a database ENUM value (e.g. {@code "O_POS"}) to the corresponding {@link BloodGroup}.
     */
    public static BloodGroup fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Blood group code must not be blank.");
        }
        BloodGroup group = BY_DB_CODE.get(dbCode.trim().toUpperCase());
        if (group == null) {
            throw new ValidationException("Unknown blood group database code: " + dbCode);
        }
        return group;
    }
}
