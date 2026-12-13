package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle status of an individual blood unit in inventory.
 * Encapsulates allowed state transitions to prevent invalid lifecycle changes.
 */
public enum InventoryStatus {
    AVAILABLE,
    RESERVED,
    ALLOCATED,
    EXPIRED,
    QUARANTINED,
    UNAVAILABLE;

    private static final Map<InventoryStatus, Set<InventoryStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(InventoryStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(AVAILABLE, EnumSet.of(RESERVED, ALLOCATED, EXPIRED, QUARANTINED, UNAVAILABLE));
        ALLOWED_TRANSITIONS.put(RESERVED, EnumSet.of(AVAILABLE, ALLOCATED, EXPIRED, QUARANTINED, UNAVAILABLE));
        // Allocated units cannot be casually returned to AVAILABLE or RESERVED.
        ALLOWED_TRANSITIONS.put(ALLOCATED, EnumSet.of(EXPIRED, UNAVAILABLE));
        // Quarantined units may be cleared back to AVAILABLE (subject to expiry checks) or retired.
        ALLOWED_TRANSITIONS.put(QUARANTINED, EnumSet.of(AVAILABLE, EXPIRED, UNAVAILABLE));
        ALLOWED_TRANSITIONS.put(EXPIRED, EnumSet.of(UNAVAILABLE));
        ALLOWED_TRANSITIONS.put(UNAVAILABLE, EnumSet.noneOf(InventoryStatus.class));
    }

    /**
     * Returns true if transitioning from this status to {@code target} is permitted by domain rules.
     */
    public boolean canTransitionTo(InventoryStatus target) {
        if (target == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    public String dbCode() {
        return name();
    }

    /**
     * Maps a database ENUM status string to {@link InventoryStatus}, including
     * Stage 1 compatibility mappings ({@code DISPATCHED -> ALLOCATED}, {@code USED/DISCARDED -> UNAVAILABLE}).
     */
    public static InventoryStatus fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Inventory status must not be blank.");
        }
        String normalized = dbCode.trim().toUpperCase();
        return switch (normalized) {
            case "AVAILABLE" -> AVAILABLE;
            case "RESERVED" -> RESERVED;
            case "ALLOCATED", "DISPATCHED" -> ALLOCATED;
            case "EXPIRED" -> EXPIRED;
            case "QUARANTINED" -> QUARANTINED;
            case "UNAVAILABLE", "USED", "DISCARDED" -> UNAVAILABLE;
            default -> throw new ValidationException("Unknown inventory status database code: " + dbCode);
        };
    }
}
