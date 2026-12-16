package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.domain.model.DonorResponse;

import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link DonorResponse} records and atomic completed-donation confirmation.
 */
public interface DonorResponseRepository {

    DonorResponse save(DonorResponse response);

    Optional<DonorResponse> findById(long id);

    Optional<DonorResponse> findActiveByDonorAndRequest(long donorId, long requestId);

    List<DonorResponse> findByDonorId(long donorId);

    List<DonorResponse> findByRequestId(long requestId);

    List<DonorResponse> findAll();

    DonorResponse update(DonorResponse response);

    /**
     * Atomically transitions the donor response to COMPLETED, records a {@link DonationHistoryRecord},
     * and updates the donor's {@code last_donation_date} inside a single database transaction.
     */
    DonationHistoryRecord confirmCompletedDonationAtomically(
            DonorResponse completedResponse,
            DonationHistoryRecord historyRecord
    );
}
