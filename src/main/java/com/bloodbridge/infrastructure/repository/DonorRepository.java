package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.model.Donor;

import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Donor} profiles.
 */
public interface DonorRepository {

    Donor save(Donor donor);

    Optional<Donor> findById(long id);

    Optional<Donor> findByCode(String donorCode);

    Optional<Donor> findByEmail(String email);

    List<Donor> findAll();

    List<Donor> findAvailableByBloodGroup(BloodGroup bloodGroup);

    Donor update(Donor donor);

    void updateAvailability(long donorId, DonorAvailabilityStatus status);
}
