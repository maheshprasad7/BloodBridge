package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.domain.model.DonationHistoryRecord;

import java.util.List;

/**
 * Persistence contract for querying confirmed {@link DonationHistoryRecord} entries.
 */
public interface DonationHistoryRepository {

    List<DonationHistoryRecord> findByDonorId(long donorId);

    List<DonationHistoryRecord> findByHospitalId(long hospitalId);
}
