package com.bloodbridge.domain.model;

import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Immutable record of a completed blood donation confirmed by an authorized hospital.
 */
public class DonationHistoryRecord {

    private final Long id;
    private final String donationCode;
    private final Long donorId;
    private final Long requestId;
    private final Long donorResponseId;
    private final Long hospitalId;
    private final BloodGroup bloodGroup;
    private final BloodComponent component;
    private final LocalDate donationDate;
    private final int unitsDonated;
    private final String confirmedBy;
    private final String outcomeNotes;
    private final LocalDateTime createdAt;

    public DonationHistoryRecord(
            Long id,
            String donationCode,
            Long donorId,
            Long requestId,
            Long donorResponseId,
            Long hospitalId,
            BloodGroup bloodGroup,
            BloodComponent component,
            LocalDate donationDate,
            int unitsDonated,
            String confirmedBy,
            String outcomeNotes,
            LocalDateTime createdAt
    ) {
        this.id = id;
        this.donationCode = donationCode != null ? donationCode.trim() : null;
        this.donorId = donorId;
        this.requestId = requestId;
        this.donorResponseId = donorResponseId;
        this.hospitalId = hospitalId;
        this.bloodGroup = bloodGroup;
        this.component = component;
        this.donationDate = donationDate;
        this.unitsDonated = unitsDonated;
        this.confirmedBy = confirmedBy != null ? confirmedBy.trim() : null;
        this.outcomeNotes = outcomeNotes != null && !outcomeNotes.isBlank() ? outcomeNotes.trim() : null;
        this.createdAt = createdAt;
    }

    public void validate(LocalDate referenceDate) {
        Objects.requireNonNull(referenceDate, "Reference date must not be null");
        if (donationCode == null || donationCode.isBlank()) {
            throw new ValidationException("Donation code must not be blank.");
        }
        if (donorId == null || donorId <= 0) {
            throw new ValidationException("Donor ID must be positive.");
        }
        if (hospitalId == null || hospitalId <= 0) {
            throw new ValidationException("Hospital ID must be positive.");
        }
        if (bloodGroup == null || component == null) {
            throw new ValidationException("Blood group and component are required.");
        }
        if (donationDate == null || donationDate.isAfter(referenceDate)) {
            throw new ValidationException("Donation date cannot be null or in the future.");
        }
        if (unitsDonated <= 0) {
            throw new ValidationException("Units donated must be greater than zero.");
        }
        if (confirmedBy == null || confirmedBy.isBlank()) {
            throw new ValidationException("Hospital confirmation operator name is required.");
        }
    }

    public Long getId() {
        return id;
    }

    public String getDonationCode() {
        return donationCode;
    }

    public Long getDonorId() {
        return donorId;
    }

    public Long getRequestId() {
        return requestId;
    }

    public Long getDonorResponseId() {
        return donorResponseId;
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

    public LocalDate getDonationDate() {
        return donationDate;
    }

    public int getUnitsDonated() {
        return unitsDonated;
    }

    public String getConfirmedBy() {
        return confirmedBy;
    }

    public String getOutcomeNotes() {
        return outcomeNotes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
