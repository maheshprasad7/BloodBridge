package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.model.Donor;
import com.bloodbridge.infrastructure.repository.DonorRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Application service managing donor registration, profile updates, and availability status.
 */
public class DonorService {

    private final DonorRepository donorRepository;
    private final Clock clock;

    public DonorService(DonorRepository donorRepository) {
        this(donorRepository, Clock.systemDefaultZone());
    }

    public DonorService(DonorRepository donorRepository, Clock clock) {
        this.donorRepository = Objects.requireNonNull(donorRepository, "DonorRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null");
    }

    public Donor registerDonor(Donor donor) {
        if (donor == null) {
            throw new ValidationException("Donor profile must not be null.");
        }
        donor.validate(LocalDate.now(clock));
        donor.assignDonorCodeIfMissing(generateDonorCode());

        if (donorRepository.findByCode(donor.getDonorCode()).isPresent()) {
            throw new DuplicateEntityException("Donor code already exists: " + donor.getDonorCode());
        }
        if (donorRepository.findByEmail(donor.getEmail()).isPresent()) {
            throw new DuplicateEntityException("A donor with email '" + donor.getEmail() + "' is already registered.");
        }
        return donorRepository.save(donor);
    }

    public Donor getDonorById(long donorId) {
        if (donorId <= 0) {
            throw new ValidationException("Donor ID must be positive.");
        }
        return donorRepository.findById(donorId)
                .orElseThrow(() -> new EntityNotFoundException("Donor not found with id=" + donorId));
    }

    public Donor getDonorByCode(String donorCode) {
        if (donorCode == null || donorCode.isBlank()) {
            throw new ValidationException("Donor code must not be blank.");
        }
        return donorRepository.findByCode(donorCode.trim().toUpperCase())
                .orElseThrow(() -> new EntityNotFoundException("Donor not found: " + donorCode));
    }

    public List<Donor> getAllDonors() {
        return donorRepository.findAll();
    }

    public Donor updateDonorProfile(
            long donorId,
            String fullName,
            BloodGroup bloodGroup,
            String city,
            String state,
            String postalCode,
            String contactNumber,
            String email,
            DonorAvailabilityStatus availabilityStatus,
            boolean consentToShareContact,
            String notes
    ) {
        Donor existing = getDonorById(donorId);
        existing.updateProfile(
                fullName, bloodGroup, city, state, postalCode,
                contactNumber, email, availabilityStatus, consentToShareContact, notes,
                LocalDate.now(clock)
        );
        donorRepository.findByEmail(existing.getEmail())
                .filter(other -> !other.getId().equals(existing.getId()))
                .ifPresent(other -> {
                    throw new DuplicateEntityException(
                            "Another donor is already registered with email '" + existing.getEmail() + "'."
                    );
                });
        return donorRepository.update(existing);
    }

    public Donor updateAvailability(long donorId, DonorAvailabilityStatus status) {
        if (status == null) {
            throw new ValidationException("Availability status must not be null.");
        }
        getDonorById(donorId);
        donorRepository.updateAvailability(donorId, status);
        return getDonorById(donorId);
    }

    private String generateDonorCode() {
        int year = Year.now(clock).getValue();
        return "DON-" + year + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
