package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Domain entity representing a hospital's request for blood units.
 * Enforces lifecycle, quantity, and status invariants without allocating inventory.
 */
public class BloodRequest {

    private Long id;
    private String requestCode;
    private Long hospitalId;
    private BloodGroup bloodGroup;
    private BloodComponent component;
    private int requestedUnits;
    private int fulfilledUnits;
    private RequestPriority priority;
    private RequestStatus status;
    private String reason;
    private LocalDateTime requiredBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * Creates a new blood request starting in {@link RequestStatus#PENDING} with zero fulfilled units.
     */
    public BloodRequest(
            Long hospitalId,
            BloodGroup bloodGroup,
            BloodComponent component,
            int requestedUnits,
            RequestPriority priority,
            String reason,
            LocalDateTime requiredBy
    ) {
        this(
                null,
                null,
                hospitalId,
                bloodGroup,
                component,
                requestedUnits,
                0,
                priority,
                RequestStatus.PENDING,
                reason,
                requiredBy,
                null,
                null
        );
    }

    /**
     * Full constructor used for hydrating persisted blood requests.
     */
    public BloodRequest(
            Long id,
            String requestCode,
            Long hospitalId,
            BloodGroup bloodGroup,
            BloodComponent component,
            int requestedUnits,
            int fulfilledUnits,
            RequestPriority priority,
            RequestStatus status,
            String reason,
            LocalDateTime requiredBy,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.requestCode = trimToNull(requestCode);
        this.hospitalId = hospitalId;
        this.bloodGroup = bloodGroup;
        this.component = component;
        this.requestedUnits = requestedUnits;
        this.fulfilledUnits = fulfilledUnits;
        this.priority = priority;
        this.status = status != null ? status : RequestStatus.PENDING;
        this.reason = trimToNull(reason);
        this.requiredBy = requiredBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /**
     * Validates all mandatory fields, quantity bounds, and initial request state.
     */
    public void validate() {
        if (hospitalId == null || hospitalId <= 0) {
            throw new ValidationException("Hospital ID must be a positive identifier.");
        }
        if (bloodGroup == null) {
            throw new ValidationException("Blood group is mandatory.");
        }
        if (component == null) {
            throw new ValidationException("Blood component is mandatory.");
        }
        if (priority == null) {
            throw new ValidationException("Request priority is mandatory.");
        }
        if (requestedUnits <= 0) {
            throw new ValidationException("Requested units must be greater than zero.");
        }
        if (fulfilledUnits < 0) {
            throw new ValidationException("Fulfilled units cannot be negative.");
        }
        if (fulfilledUnits > requestedUnits) {
            throw new ValidationException("Fulfilled units cannot exceed requested units.");
        }
        if (reason != null && reason.length() > 500) {
            throw new ValidationException("Reason must not exceed 500 characters.");
        }
        if (requestCode != null && requestCode.length() > 40) {
            throw new ValidationException("Request code must not exceed 40 characters.");
        }
    }

    /**
     * Validates that a newly created request starts in PENDING status with zero fulfilled units.
     */
    public void validateForCreation() {
        validate();
        if (status != RequestStatus.PENDING) {
            throw new ValidationException("New requests must start in PENDING status.");
        }
        if (fulfilledUnits != 0) {
            throw new ValidationException("New requests must start with zero fulfilled units.");
        }
    }

    /**
     * Updates mutable request details. Allowed only while status is {@link RequestStatus#PENDING}.
     */
    public void updateDetails(
            BloodGroup bloodGroup,
            BloodComponent component,
            int requestedUnits,
            RequestPriority priority,
            String reason,
            LocalDateTime requiredBy
    ) {
        if (this.status != RequestStatus.PENDING) {
            throw new BusinessRuleException(
                    "Only PENDING requests can be updated; current status is " + this.status + "."
            );
        }
        this.bloodGroup = bloodGroup;
        this.component = component;
        this.requestedUnits = requestedUnits;
        this.priority = priority;
        this.reason = trimToNull(reason);
        this.requiredBy = requiredBy;
        validate();
    }

    /**
     * Cancels this request. Allowed only while status is {@link RequestStatus#PENDING}.
     */
    public void cancel() {
        if (this.status != RequestStatus.PENDING) {
            throw new InvalidStateTransitionException(
                    "Only PENDING requests can be cancelled; current status is " + this.status + "."
            );
        }
        this.status = RequestStatus.CANCELLED;
    }

    /**
     * Updates fulfilled units (simulated/manual pre-Stage-4 update) and derives the resulting
     * {@link RequestStatus} automatically from {@code newFulfilledUnits}.
     */
    public void applyFulfilledUnits(int newFulfilledUnits) {
        if (this.status == RequestStatus.CANCELLED) {
            throw new InvalidStateTransitionException("Cancelled requests cannot be fulfilled.");
        }
        if (newFulfilledUnits < 0) {
            throw new ValidationException("Fulfilled units cannot be negative.");
        }
        if (newFulfilledUnits > this.requestedUnits) {
            throw new ValidationException(
                    "Fulfilled units (" + newFulfilledUnits + ") cannot exceed requested units (" + this.requestedUnits + ")."
            );
        }

        this.fulfilledUnits = newFulfilledUnits;
        if (newFulfilledUnits == 0) {
            this.status = RequestStatus.PENDING;
        } else if (newFulfilledUnits < this.requestedUnits) {
            this.status = RequestStatus.PARTIALLY_FULFILLED;
        } else {
            this.status = RequestStatus.FULFILLED;
        }
    }

    public void assignRequestCodeIfMissing(String generatedCode) {
        if (this.requestCode == null || this.requestCode.isBlank()) {
            this.requestCode = generatedCode;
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

    public void assignId(Long id) {
        this.id = id;
    }

    public String getRequestCode() {
        return requestCode;
    }

    public Long getHospitalId() {
        return hospitalId;
    }

    public BloodGroup getBloodGroup() {
        return bloodGroup;
    }

    public BloodComponent getComponent() {
        return component;
    }

    public int getRequestedUnits() {
        return requestedUnits;
    }

    public int getFulfilledUnits() {
        return fulfilledUnits;
    }

    public RequestPriority getPriority() {
        return priority;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getRequiredBy() {
        return requiredBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BloodRequest other)) return false;
        if (id != null && other.id != null) {
            return Objects.equals(id, other.id);
        }
        return Objects.equals(requestCode, other.requestCode);
    }

    @Override
    public int hashCode() {
        return id != null ? Objects.hash(id) : Objects.hash(requestCode);
    }
}
