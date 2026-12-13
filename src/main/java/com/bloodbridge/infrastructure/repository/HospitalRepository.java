package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.domain.model.Hospital;

import java.util.List;
import java.util.Optional;

/**
 * Persistence contract for {@link Hospital} entities.
 */
public interface HospitalRepository {

    Hospital save(Hospital hospital);

    Optional<Hospital> findById(long id);

    Optional<Hospital> findByCode(String hospitalCode);

    Optional<Hospital> findByEmail(String email);

    boolean existsByNameCityPostal(String name, String city, String postalCode, Long excludeHospitalId);

    List<Hospital> findAll();

    List<Hospital> search(String query);

    Hospital update(Hospital hospital);

    void updateStatus(long id, boolean active);
}
