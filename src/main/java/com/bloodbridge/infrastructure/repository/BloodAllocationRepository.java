package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.domain.model.BloodAllocation;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.BloodUnit;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link BloodAllocation} history and atomic allocation transactions.
 */
public interface BloodAllocationRepository {

    /**
     * Atomically marks selected blood units as {@code ALLOCATED}, inserts allocation history
     * records, and updates request fulfillment/status inside a single transaction.
     */
    List<BloodAllocation> allocateAtomically(
            BloodRequest updatedRequest,
            List<BloodUnit> unitsToAllocate,
            List<BloodAllocation> allocationsToInsert,
            LocalDate asOfDate
    );

    List<BloodAllocation> findByRequestId(long requestId);

    Optional<BloodAllocation> findActiveByBloodUnitId(long bloodUnitId);

    Optional<BloodAllocation> findByAllocationCode(String allocationCode);
}
