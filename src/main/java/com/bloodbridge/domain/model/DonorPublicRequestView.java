package com.bloodbridge.domain.model;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestSource;
import com.bloodbridge.domain.enums.RequestStatus;

import java.time.LocalDateTime;

/**
 * Privacy-safe projection of a verified, active blood request displayed on the Donor Dashboard.
 * Excludes private family submitter contact numbers and personal donor details.
 */
public record DonorPublicRequestView(
        Long requestId,
        String requestCode,
        Long hospitalId,
        String hospitalName,
        String locationCity,
        BloodGroup bloodGroup,
        BloodComponent component,
        int requestedUnits,
        int fulfilledUnits,
        int remainingUnits,
        RequestPriority priority,
        RequestStatus status,
        RequestSource requestSource,
        LocalDateTime requiredBy,
        String reason
) {
}
