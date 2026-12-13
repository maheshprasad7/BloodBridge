package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.ValidationException;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Domain entity representing an allocation of one physical blood unit to a blood request.
 */
public class BloodAllocation {

    private Long id;
    private String allocationCode;
    private Long requestId;
    private Long bloodUnitId;
    private String bloodUnitCode;
    private LocalDateTime allocatedAt;
    private String allocatedBy;
    private String notes;

    /**
     * Creates a new allocation record prior to database persistence.
     */
    public BloodAllocation(
            String allocationCode,
            Long requestId,
            Long bloodUnitId,
            String bloodUnitCode,
            LocalDateTime allocatedAt,
            String allocatedBy,
            String notes
    ) {
        this(null, allocationCode, requestId, bloodUnitId, bloodUnitCode, allocatedAt, allocatedBy, notes);
    }

    /**
     * Full constructor used when hydrating persisted allocation history records.
     */
    public BloodAllocation(
            Long id,
            String allocationCode,
            Long requestId,
            Long bloodUnitId,
            String bloodUnitCode,
            LocalDateTime allocatedAt,
            String allocatedBy,
            String notes
    ) {
        this.id = id;
        this.allocationCode = allocationCode != null ? allocationCode.trim() : null;
        this.requestId = requestId;
        this.bloodUnitId = bloodUnitId;
        this.bloodUnitCode = bloodUnitCode != null ? bloodUnitCode.trim() : null;
        this.allocatedAt = allocatedAt;
        this.allocatedBy = trimToNull(allocatedBy);
        this.notes = trimToNull(notes);
    }

    public void validate() {
        if (allocationCode == null || allocationCode.isBlank()) {
            throw new ValidationException("Allocation code must not be blank.");
        }
        if (allocationCode.length() > 40) {
            throw new ValidationException("Allocation code must not exceed 40 characters.");
        }
        if (requestId == null || requestId <= 0) {
            throw new ValidationException("Request ID must be a positive identifier.");
        }
        if (bloodUnitId == null || bloodUnitId <= 0) {
            throw new ValidationException("Blood-unit database ID must be a positive identifier.");
        }
        if (allocatedBy != null && allocatedBy.length() > 120) {
            throw new ValidationException("Allocated-by label must not exceed 120 characters.");
        }
        if (notes != null && notes.length() > 500) {
            throw new ValidationException("Allocation notes must not exceed 500 characters.");
        }
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Long getId() {
        return id;
    }

    public String getAllocationCode() {
        return allocationCode;
    }

    public Long getRequestId() {
        return requestId;
    }

    public Long getBloodUnitId() {
        return bloodUnitId;
    }

    public String getBloodUnitCode() {
        return bloodUnitCode;
    }

    public LocalDateTime getAllocatedAt() {
        return allocatedAt;
    }

    public String getAllocatedBy() {
        return allocatedBy;
    }

    public String getNotes() {
        return notes;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BloodAllocation other)) return false;
        return Objects.equals(allocationCode, other.allocationCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(allocationCode);
    }
}
