package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Blood component types tracked at the individual-unit level.
 * Maps cleanly to the Stage 1 database ENUM codes (e.g. {@code PACKED_RBC}).
 */
public enum BloodComponent {
    WHOLE_BLOOD("WHOLE_BLOOD", "Whole Blood"),
    PACKED_RED_CELLS("PACKED_RBC", "Packed Red Blood Cells"),
    PLATELETS("PLATELETS", "Platelets"),
    FRESH_FROZEN_PLASMA("FRESH_FROZEN_PLASMA", "Fresh Frozen Plasma"),
    CRYOPRECIPITATE("CRYOPRECIPITATE", "Cryoprecipitate");

    private static final Map<String, BloodComponent> BY_DB_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(BloodComponent::dbCode, Function.identity()));

    private final String dbCode;
    private final String displayName;

    BloodComponent(String dbCode, String displayName) {
        this.dbCode = dbCode;
        this.displayName = displayName;
    }

    public String dbCode() {
        return dbCode;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * Resolves a database ENUM value (e.g. {@code "PACKED_RBC"}) to {@link BloodComponent}.
     */
    public static BloodComponent fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Blood component code must not be blank.");
        }
        BloodComponent component = BY_DB_CODE.get(dbCode.trim().toUpperCase());
        if (component == null) {
            throw new ValidationException("Unknown blood component database code: " + dbCode);
        }
        return component;
    }
}
