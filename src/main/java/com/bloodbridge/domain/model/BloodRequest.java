package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestSource;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.enums.RequestVerificationStatus;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Domain entity representing a blood request submitted either by an authorized hospital
 * or by a patient's family (subject to hospital/coordinator verification).
 */
public class BloodRequest {

    private Long id;
    private String requestCode;
    private RequestSource requestSource;
    private Long hospitalId;
    private String locationCity;
    private String submittedByName;
    private String submittedByContact;
    private BloodGroup bloodGroup;
    private BloodComponent component;
    private int requestedUnits;
    private int fulfilledUnits;
    private RequestPriority priority;
    private RequestStatus status;
    private RequestVerificationStatus verificationStatus;
    private String verifiedBy;
    private LocalDateTime verifiedAt;
    private String verificationNotes;
    private String reason;
    private LocalDateTime requiredBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /**
     * Creates a new hospital-originated blood request starting in {@link RequestStatus#PENDING}
     * and {@link RequestVerificationStatus#VERIFIED}.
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
                RequestSource.HOSPITAL,
                hospitalId,
                null,
                null,
                null,
                bloodGroup,
                component,
                requestedUnits,
                0,
                priority,
                RequestStatus.PENDING,
                RequestVerificationStatus.VERIFIED,
                null,
                null,
                null,
                reason,
                requiredBy,
                null,
                null
        );
    }

    /**
     * Backward-compatible 13-arg constructor defaulting source to {@link RequestSource#HOSPITAL}
     * and verification status to {@link RequestVerificationStatus#VERIFIED}.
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
        this(
                id,
                requestCode,
                RequestSource.HOSPITAL,
                hospitalId,
                null,
                null,
                null,
                bloodGroup,
                component,
                requestedUnits,
                fulfilledUnits,
                priority,
                status,
                RequestVerificationStatus.VERIFIED,
                null,
                null,
                null,
                reason,
                requiredBy,
                createdAt,
                updatedAt
        );
    }

    /**
     * Full constructor used for hydrating persisted blood requests and family requests.
     */
    public BloodRequest(
            Long id,
            String requestCode,
            RequestSource requestSource,
            Long hospitalId,
            String locationCity,
            String submittedByName,
            String submittedByContact,
            BloodGroup bloodGroup,
            BloodComponent component,
            int requestedUnits,
            int fulfilledUnits,
            RequestPriority priority,
            RequestStatus status,
            RequestVerificationStatus verificationStatus,
            String verifiedBy,
            LocalDateTime verifiedAt,
            String verificationNotes,
            String reason,
            LocalDateTime requiredBy,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.id = id;
        this.requestCode = trimToNull(requestCode);
        this.requestSource = requestSource != null ? requestSource : RequestSource.HOSPITAL;
        this.hospitalId = hospitalId;
        this.locationCity = trimToNull(locationCity);
        this.submittedByName = trimToNull(submittedByName);
        this.submittedByContact = trimToNull(submittedByContact);
        this.bloodGroup = bloodGroup;
        this.component = component;
        this.requestedUnits = requestedUnits;
        this.fulfilledUnits = fulfilledUnits;
        this.priority = priority;
        this.status = status != null ? status : RequestStatus.PENDING;
        this.verificationStatus = verificationStatus != null
                ? verificationStatus
                : RequestVerificationStatus.VERIFIED;
        this.verifiedBy = trimToNull(verifiedBy);
        this.verifiedAt = verifiedAt;
        this.verificationNotes = trimToNull(verificationNotes);
        this.reason = trimToNull(reason);
        this.requiredBy = requiredBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /**
     * Factory method for creating a patient's family request starting in {@code PENDING_VERIFICATION}.
     */
    public static BloodRequest familyRequest(
            Long hospitalId,
            String locationCity,
            String submittedByName,
            String submittedByContact,
            BloodGroup bloodGroup,
            BloodComponent component,
            int requestedUnits,
            RequestPriority priority,
            String reason,
            LocalDateTime requiredBy
    ) {
        return new BloodRequest(
                null,
                null,
                RequestSource.PATIENT_FAMILY,
                hospitalId,
                locationCity,
                submittedByName,
                submittedByContact,
                bloodGroup,
                component,
                requestedUnits,
                0,
                priority,
                RequestStatus.PENDING,
                RequestVerificationStatus.PENDING_VERIFICATION,
                null,
                null,
                null,
                reason,
                requiredBy,
                null,
                null
        );
    }

    /**
     * Validates all mandatory fields, quantity bounds, and source-specific requirements.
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
        if (locationCity != null && locationCity.length() > 100) {
            throw new ValidationException("Location city must not exceed 100 characters.");
        }
        if (requestSource == RequestSource.PATIENT_FAMILY) {
            if (submittedByName == null || submittedByName.isBlank()) {
                throw new ValidationException("Requester name is mandatory for family blood requests.");
            }
            if (submittedByContact == null || submittedByContact.isBlank()) {
                throw new ValidationException("Requester contact information is mandatory for family blood requests.");
            }
            if (locationCity == null || locationCity.isBlank()) {
                throw new ValidationException("Location city is mandatory for family blood requests.");
            }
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
        if (requestSource == RequestSource.PATIENT_FAMILY
                && verificationStatus != RequestVerificationStatus.PENDING_VERIFICATION) {
            throw new ValidationException("New family blood requests must start in PENDING_VERIFICATION status.");
        }
    }

    public void assignLocationCityIfMissing(String city) {
        if ((this.locationCity == null || this.locationCity.isBlank()) && city != null && !city.isBlank()) {
            this.locationCity = city.trim();
        }
    }

    /**
     * Verifies a pending family/unverified request so it becomes visible on the donor dashboard.
     */
    public void verify(String verifierName, String notes, LocalDateTime verifiedAt) {
        if (this.status == RequestStatus.CANCELLED) {
            throw new InvalidStateTransitionException("Cancelled requests cannot be verified.");
        }
        if (this.verificationStatus != RequestVerificationStatus.PENDING_VERIFICATION) {
            throw new InvalidStateTransitionException(
                    "Only PENDING_VERIFICATION requests can be verified; current verification status is "
                            + this.verificationStatus + "."
            );
        }
        if (verifierName == null || verifierName.isBlank()) {
            throw new ValidationException("Verifier name is required to verify a blood request.");
        }
        this.verificationStatus = RequestVerificationStatus.VERIFIED;
        this.verifiedBy = verifierName.trim();
        this.verifiedAt = verifiedAt != null ? verifiedAt : LocalDateTime.now();
        this.verificationNotes = trimToNull(notes);
    }

    /**
     * Rejects verification of a pending family request and cancels the request.
     */
    public void rejectVerification(String verifierName, String notes, LocalDateTime verifiedAt) {
        if (this.verificationStatus != RequestVerificationStatus.PENDING_VERIFICATION) {
            throw new InvalidStateTransitionException(
                    "Only PENDING_VERIFICATION requests can be rejected; current verification status is "
                            + this.verificationStatus + "."
            );
        }
        if (verifierName == null || verifierName.isBlank()) {
            throw new ValidationException("Verifier name is required to reject a blood request.");
        }
        this.verificationStatus = RequestVerificationStatus.REJECTED;
        this.verifiedBy = verifierName.trim();
        this.verifiedAt = verifiedAt != null ? verifiedAt : LocalDateTime.now();
        this.verificationNotes = trimToNull(notes);
        if (this.status == RequestStatus.PENDING) {
            this.status = RequestStatus.CANCELLED;
        }
    }

    public boolean isPubliclyVisibleToDonors() {
        return verificationStatus == RequestVerificationStatus.VERIFIED
                && (status == RequestStatus.PENDING || status == RequestStatus.PARTIALLY_FULFILLED);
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
     * Updates fulfilled units and derives the resulting {@link RequestStatus}.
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

    public RequestSource getRequestSource() {
        return requestSource;
    }

    public Long getHospitalId() {
        return hospitalId;
    }

    public String getLocationCity() {
        return locationCity;
    }

    public String getSubmittedByName() {
        return submittedByName;
    }

    public String getSubmittedByContact() {
        return submittedByContact;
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

    public RequestVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public String getVerifiedBy() {
        return verifiedBy;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public String getVerificationNotes() {
        return verificationNotes;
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
