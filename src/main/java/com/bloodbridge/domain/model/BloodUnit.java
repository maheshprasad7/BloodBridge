package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Domain entity representing an individual physical blood unit tracked in inventory.
 */
public class BloodUnit {

    private Long id;
    private String unitId;
    private BloodGroup bloodGroup;
    private BloodComponent component;
    private LocalDate collectionDate;
    private LocalDate expiryDate;
    private Long hospitalId;
    private InventoryStatus status;
    private String quarantineReason;
    private int version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * Creates a new blood unit with initial status {@link InventoryStatus#AVAILABLE}.
     */
    public BloodUnit(
            String unitId,
            BloodGroup bloodGroup,
            BloodComponent component,
            LocalDate collectionDate,
            LocalDate expiryDate,
            Long hospitalId
    ) {
        this(
                null,
                unitId,
                bloodGroup,
                component,
                collectionDate,
                expiryDate,
                hospitalId,
                InventoryStatus.AVAILABLE,
                null,
                1,
                null,
                null
        );
    }

    /**
     * Full constructor used for hydrating persisted blood units or specifying explicit initial status.
     */
    public BloodUnit(
            Long id,
            String unitId,
            BloodGroup bloodGroup,
            BloodComponent component,
            LocalDate collectionDate,
            LocalDate expiryDate,
            Long hospitalId,
            InventoryStatus status,
            String quarantineReason,
            int version,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.unitId = unitId != null ? unitId.trim() : null;
        this.bloodGroup = bloodGroup;
        this.component = component;
        this.collectionDate = collectionDate;
        this.expiryDate = expiryDate;
        this.hospitalId = hospitalId;
        this.status = status != null ? status : InventoryStatus.AVAILABLE;
        this.quarantineReason = quarantineReason != null && !quarantineReason.isBlank()
                ? quarantineReason.trim()
                : null;
        this.version = Math.max(1, version);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /**
     * Validates core blood-unit fields and collection/expiry dates relative to {@code referenceDate}.
     */
    public void validateForPersistence(LocalDate referenceDate) {
        Objects.requireNonNull(referenceDate, "Reference date must not be null");
        if (unitId == null || unitId.isBlank()) {
            throw new ValidationException("Blood-unit ID must not be empty.");
        }
        if (unitId.length() > 40) {
            throw new ValidationException("Blood-unit ID must not exceed 40 characters.");
        }
        if (bloodGroup == null) {
            throw new ValidationException("Blood group must not be null.");
        }
        if (component == null) {
            throw new ValidationException("Blood component must not be null.");
        }
        if (hospitalId == null || hospitalId <= 0) {
            throw new ValidationException("Hospital ID must be a positive identifier.");
        }
        if (status == null) {
            throw new ValidationException("Inventory status must not be null.");
        }
        validateDates(referenceDate);
    }

    /**
     * Validates that collection date is not in the future and expiry date is strictly after collection date.
     */
    public void validateDates(LocalDate referenceDate) {
        if (collectionDate == null) {
            throw new ValidationException("Collection date must not be null.");
        }
        if (expiryDate == null) {
            throw new ValidationException("Expiry date must not be null.");
        }
        if (collectionDate.isAfter(referenceDate)) {
            throw new ValidationException("Collection date cannot be in the future (" + collectionDate + ").");
        }
        if (!expiryDate.isAfter(collectionDate)) {
            throw new ValidationException("Expiry date must be strictly after collection date.");
        }
    }

    /**
     * A unit is considered valid through its {@code expiryDate} and expired once
     * {@code referenceDate} moves past {@code expiryDate}.
     */
    public boolean isExpiredAsOf(LocalDate referenceDate) {
        Objects.requireNonNull(referenceDate, "Reference date must not be null");
        return expiryDate.isBefore(referenceDate);
    }

    /**
     * Returns true only when this unit's status is {@link InventoryStatus#AVAILABLE}
     * and it has not expired as of {@code referenceDate}.
     */
    public boolean isAvailableAsOf(LocalDate referenceDate) {
        return status == InventoryStatus.AVAILABLE && !isExpiredAsOf(referenceDate);
    }

    /**
     * Updates permitted mutable attributes (blood group, component, collection/expiry dates)
     * and re-validates date rules.
     */
    public void updatePermittedDetails(
            BloodGroup bloodGroup,
            BloodComponent component,
            LocalDate collectionDate,
            LocalDate expiryDate,
            LocalDate referenceDate
    ) {
        if (status == InventoryStatus.ALLOCATED || status == InventoryStatus.UNAVAILABLE) {
            throw new BusinessRuleException("Cannot modify details of a unit in status " + status + ".");
        }
        this.bloodGroup = Objects.requireNonNull(bloodGroup, "Blood group must not be null");
        this.component = Objects.requireNonNull(component, "Blood component must not be null");
        this.collectionDate = collectionDate;
        this.expiryDate = expiryDate;
        validateForPersistence(referenceDate);
    }

    /**
     * Transitions this unit's status according to {@link InventoryStatus#canTransitionTo(InventoryStatus)}
     * and expiry safety rules.
     */
    public void transitionStatus(InventoryStatus targetStatus, String reason, LocalDate referenceDate) {
        Objects.requireNonNull(referenceDate, "Reference date must not be null");
        if (targetStatus == null) {
            throw new ValidationException("Target inventory status must not be null.");
        }
        if (this.status == targetStatus) {
            return;
        }
        if (!this.status.canTransitionTo(targetStatus)) {
            throw new InvalidStateTransitionException(
                    "Invalid status transition from " + this.status + " to " + targetStatus + " for unit " + unitId
            );
        }
        if (targetStatus == InventoryStatus.AVAILABLE && isExpiredAsOf(referenceDate)) {
            throw new BusinessRuleException(
                    "Expired blood unit " + unitId + " cannot be marked as AVAILABLE."
            );
        }
        if (targetStatus == InventoryStatus.QUARANTINED && (reason == null || reason.isBlank())) {
            throw new ValidationException("A quarantine reason is required when marking a unit QUARANTINED.");
        }

        this.status = targetStatus;
        if (targetStatus == InventoryStatus.QUARANTINED) {
            this.quarantineReason = reason.trim();
        } else if (targetStatus == InventoryStatus.AVAILABLE) {
            this.quarantineReason = null;
        }
    }

    public Long getId() {
        return id;
    }

    public void assignId(Long id) {
        this.id = id;
    }

    public String getUnitId() {
        return unitId;
    }

    public BloodGroup getBloodGroup() {
        return bloodGroup;
    }

    public BloodComponent getComponent() {
        return component;
    }

    public LocalDate getCollectionDate() {
        return collectionDate;
    }

    public LocalDate getExpiryDate() {
        return expiryDate;
    }

    public Long getHospitalId() {
        return hospitalId;
    }

    public InventoryStatus getStatus() {
        return status;
    }

    public String getQuarantineReason() {
        return quarantineReason;
    }

    public int getVersion() {
        return version;
    }

    public void incrementVersion() {
        this.version++;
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
        if (!(o instanceof BloodUnit other)) return false;
        return Objects.equals(unitId, other.unitId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(unitId);
    }
}
