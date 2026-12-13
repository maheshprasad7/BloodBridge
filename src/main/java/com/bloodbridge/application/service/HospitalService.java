package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.infrastructure.repository.HospitalRepository;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Application service managing hospital registration, lookup, search, profile updates,
 * and activation lifecycle without deleting historical inventory or records.
 */
public class HospitalService {

    private final HospitalRepository hospitalRepository;

    public HospitalService(HospitalRepository hospitalRepository) {
        this.hospitalRepository = Objects.requireNonNull(hospitalRepository, "HospitalRepository must not be null");
    }

    /**
     * Validates and registers a new hospital, enforcing uniqueness on code, email, and name/city/postal code.
     */
    public Hospital registerHospital(Hospital hospital) {
        if (hospital == null) {
            throw new ValidationException("Hospital must not be null.");
        }
        hospital.validate();
        hospital.assignHospitalCodeIfMissing(generateHospitalCode());

        if (hospitalRepository.findByCode(hospital.getHospitalCode()).isPresent()) {
            throw new DuplicateEntityException("Hospital code already exists: " + hospital.getHospitalCode());
        }
        if (hospitalRepository.findByEmail(hospital.getEmail()).isPresent()) {
            throw new DuplicateEntityException("A hospital with email '" + hospital.getEmail() + "' is already registered.");
        }
        if (hospitalRepository.existsByNameCityPostal(
                hospital.getName(), hospital.getCity(), hospital.getPostalCode(), null)) {
            throw new DuplicateEntityException(
                    "Hospital '" + hospital.getName() + "' in " + hospital.getCity()
                            + " (" + hospital.getPostalCode() + ") is already registered."
            );
        }

        return hospitalRepository.save(hospital);
    }

    public Hospital getHospitalById(long hospitalId) {
        if (hospitalId <= 0) {
            throw new ValidationException("Hospital ID must be a positive identifier.");
        }
        return hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new EntityNotFoundException("Hospital not found with id=" + hospitalId));
    }

    public List<Hospital> getAllHospitals() {
        return hospitalRepository.findAll();
    }

    /**
     * Searches hospitals by name or city. Returns all hospitals when query is blank.
     */
    public List<Hospital> searchHospitals(String query) {
        if (query == null || query.isBlank()) {
            return hospitalRepository.findAll();
        }
        return hospitalRepository.search(query);
    }

    /**
     * Updates mutable hospital profile details while enforcing uniqueness constraints.
     */
    public Hospital updateHospital(Hospital updatedHospital) {
        if (updatedHospital == null || updatedHospital.getId() == null) {
            throw new ValidationException("Hospital and hospital ID are required for update.");
        }
        Hospital existing = getHospitalById(updatedHospital.getId());

        existing.updateDetails(
                updatedHospital.getName(),
                updatedHospital.getHospitalType(),
                updatedHospital.getAddress(),
                updatedHospital.getCity(),
                updatedHospital.getState(),
                updatedHospital.getPostalCode(),
                updatedHospital.getContactNumber(),
                updatedHospital.getEmail()
        );

        hospitalRepository.findByEmail(existing.getEmail())
                .filter(found -> !found.getId().equals(existing.getId()))
                .ifPresent(found -> {
                    throw new DuplicateEntityException(
                            "Another hospital is already registered with email '" + existing.getEmail() + "'."
                    );
                });

        if (hospitalRepository.existsByNameCityPostal(
                existing.getName(), existing.getCity(), existing.getPostalCode(), existing.getId())) {
            throw new DuplicateEntityException(
                    "Another hospital already exists with name '" + existing.getName()
                            + "' in " + existing.getCity() + " (" + existing.getPostalCode() + ")."
            );
        }

        return hospitalRepository.update(existing);
    }

    public Hospital activateHospital(long hospitalId) {
        Hospital hospital = getHospitalById(hospitalId);
        if (!hospital.isActive()) {
            hospitalRepository.updateStatus(hospitalId, true);
            hospital.activate();
        }
        return hospitalRepository.findById(hospitalId).orElse(hospital);
    }

    /**
     * Deactivates a hospital without deleting its existing blood inventory or audit history.
     */
    public Hospital deactivateHospital(long hospitalId) {
        Hospital hospital = getHospitalById(hospitalId);
        if (hospital.isActive()) {
            hospitalRepository.updateStatus(hospitalId, false);
            hospital.deactivate();
        }
        return hospitalRepository.findById(hospitalId).orElse(hospital);
    }

    private static String generateHospitalCode() {
        return "HOSP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
