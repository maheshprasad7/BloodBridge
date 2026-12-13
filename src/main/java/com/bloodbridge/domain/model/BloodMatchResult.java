package com.bloodbridge.domain.model;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Immutable result of matching eligible blood inventory against a {@link BloodRequest}.
 * Eligible units are ordered by earliest expiry date first (FEFO).
 */
public final class BloodMatchResult {

    private final String requestCode;
    private final BloodGroup requestedBloodGroup;
    private final BloodComponent requestedComponent;
    private final int requiredQuantity;
    private final List<MatchedUnit> eligibleUnits;
    private final boolean eligibilityConfigured;
    private final String eligibilityMessage;

    public BloodMatchResult(
            String requestCode,
            BloodGroup requestedBloodGroup,
            BloodComponent requestedComponent,
            int requiredQuantity,
            List<MatchedUnit> eligibleUnits,
            boolean eligibilityConfigured,
            String eligibilityMessage
    ) {
        this.requestCode = Objects.requireNonNull(requestCode, "Request code must not be null");
        this.requestedBloodGroup = Objects.requireNonNull(requestedBloodGroup, "Blood group must not be null");
        this.requestedComponent = Objects.requireNonNull(requestedComponent, "Blood component must not be null");
        this.requiredQuantity = requiredQuantity;
        this.eligibleUnits = List.copyOf(Objects.requireNonNull(eligibleUnits, "Eligible units must not be null"));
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

    public int getRequiredQuantity() {
        return requiredQuantity;
    }

    public int getEligibleUnitsFound() {
        return eligibleUnits.size();
    }

    public List<MatchedUnit> getEligibleUnits() {
        return eligibleUnits;
    }

    public List<String> getEligibleUnitIds() {
        return eligibleUnits.stream().map(MatchedUnit::unitId).toList();
    }

    public boolean isEligibilityConfigured() {
        return eligibilityConfigured;
    }

    public String getEligibilityMessage() {
        return eligibilityMessage;
    }

    /**
     * Details of an eligible blood unit sorted by FEFO expiry order.
     */
    public record MatchedUnit(
            String unitId,
            Long hospitalId,
            String hospitalName,
            LocalDate collectionDate,
            LocalDate expiryDate
    ) {
    }
}
