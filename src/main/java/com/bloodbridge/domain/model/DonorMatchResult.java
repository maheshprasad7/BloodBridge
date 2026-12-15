package com.bloodbridge.domain.model;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Result of smart donor matching for a verified blood request.
 * Treats all matches strictly as potential donors requiring professional clinical screening.
 */
public final class DonorMatchResult {

    public static final String SCREENING_DISCLAIMER =
            "Potential donors only — medical screening and blood compatibility verification by qualified clinical staff are required before donation.";

    private final String requestCode;
    private final BloodGroup requestedBloodGroup;
    private final BloodComponent requestedComponent;
    private final String requestCity;
    private final List<MatchedDonorCandidate> potentialDonors;
    private final boolean eligibilityConfigured;
    private final String eligibilityMessage;

    public DonorMatchResult(
            String requestCode,
            BloodGroup requestedBloodGroup,
            BloodComponent requestedComponent,
            String requestCity,
            List<MatchedDonorCandidate> potentialDonors,
            boolean eligibilityConfigured,
            String eligibilityMessage
    ) {
        this.requestCode = Objects.requireNonNull(requestCode, "Request code must not be null");
        this.requestedBloodGroup = Objects.requireNonNull(requestedBloodGroup, "Blood group must not be null");
        this.requestedComponent = Objects.requireNonNull(requestedComponent, "Component must not be null");
        this.requestCity = requestCity;
        this.potentialDonors = List.copyOf(Objects.requireNonNull(potentialDonors, "Potential donors must not be null"));
        this.eligibilityConfigured = eligibilityConfigured;
        this.eligibilityMessage = Objects.requireNonNull(eligibilityMessage, "Eligibility message must not be null");
    }

    public String getRequestCode() {
        return requestCode;
    }

    public BloodGroup getRequestedBloodGroup() {
        return requestedBloodGroup;
    }

    public BloodComponent getRequestedComponent() {
        return requestedComponent;
    }

    public String getRequestCity() {
        return requestCity;
    }

    public int getPotentialDonorsFound() {
        return potentialDonors.size();
    }

    public List<MatchedDonorCandidate> getPotentialDonors() {
        return potentialDonors;
    }

    public boolean isEligibilityConfigured() {
        return eligibilityConfigured;
    }

    public String getEligibilityMessage() {
        return eligibilityMessage;
    }

    /**
     * Privacy-safe summary of a potential matching donor (no phone or email exposed).
     */
    public record MatchedDonorCandidate(
            Long donorId,
            String donorCode,
            String donorName,
            BloodGroup bloodGroup,
            String city,
            boolean sameCityMatch,
            DonorAvailabilityStatus availabilityStatus,
            LocalDate lastDonationDate
    ) {
    }
}
