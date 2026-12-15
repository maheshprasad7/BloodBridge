package com.bloodbridge.domain.enums;

import com.bloodbridge.common.exception.ValidationException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Lifecycle status of a donor's volunteer response to a blood request.
 * Enforces allowed transitions from volunteering through hospital coordination and completion.
 */
public enum DonorResponseStatus {
    PENDING,
    CONTACTED,
    ACCEPTED,
    DECLINED,
    WITHDRAWN,
    COMPLETED;

    private static final Map<DonorResponseStatus, Set<DonorResponseStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(DonorResponseStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(PENDING, EnumSet.of(CONTACTED, ACCEPTED, DECLINED, WITHDRAWN));
        ALLOWED_TRANSITIONS.put(CONTACTED, EnumSet.of(ACCEPTED, DECLINED, WITHDRAWN));
        ALLOWED_TRANSITIONS.put(ACCEPTED, EnumSet.of(COMPLETED, DECLINED, WITHDRAWN));
        ALLOWED_TRANSITIONS.put(DECLINED, EnumSet.noneOf(DonorResponseStatus.class));
        ALLOWED_TRANSITIONS.put(WITHDRAWN, EnumSet.noneOf(DonorResponseStatus.class));
        ALLOWED_TRANSITIONS.put(COMPLETED, EnumSet.noneOf(DonorResponseStatus.class));
    }

    public boolean canTransitionTo(DonorResponseStatus target) {
        return target != null && ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    public boolean isActive() {
        return this == PENDING || this == CONTACTED || this == ACCEPTED;
    }

    public String dbCode() {
        return name();
    }

    public static DonorResponseStatus fromDbCode(String dbCode) {
        if (dbCode == null || dbCode.isBlank()) {
            throw new ValidationException("Donor response status must not be blank.");
        }
        try {
            return DonorResponseStatus.valueOf(dbCode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Unknown donor response status: " + dbCode, ex);
        }
    }
}
