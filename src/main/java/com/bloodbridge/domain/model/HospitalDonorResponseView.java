package com.bloodbridge.domain.model;

import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.enums.DonorResponseStatus;

import java.time.LocalDateTime;

/**
 * Hospital coordination view of a donor's response.
 * Donor contact details are masked unless both donor consent and authorized hospital access hold.
 */
public record HospitalDonorResponseView(
        Long responseId,
        String responseCode,
        Long requestId,
        String requestCode,
        Long donorId,
        String donorCode,
        String donorName,
        BloodGroup bloodGroup,
        String donorCity,
        DonorAvailabilityStatus availabilityStatus,
        DonorResponseStatus responseStatus,
        boolean contactShared,
        String contactPhone,
        String contactEmail,
        String donorMessage,
        String hospitalNotes,
        String reviewedBy,
        LocalDateTime respondedAt
) {
}
