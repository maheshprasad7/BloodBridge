package com.bloodbridge.testdouble;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.model.Donor;
import com.bloodbridge.infrastructure.repository.DonorRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simple in-memory test double for {@link DonorRepository}.
 */
public class InMemoryDonorRepository implements DonorRepository {

    private final Map<Long, Donor> storage = new LinkedHashMap<>();
    private final AtomicLong sequence = new AtomicLong(1);

    @Override
    public Donor save(Donor donor) {
        if (findByCode(donor.getDonorCode()).isPresent()
                || findByEmail(donor.getEmail()).isPresent()) {
            throw new DuplicateEntityException("Duplicate donor in test storage.");
        }
        long id = sequence.getAndIncrement();
        LocalDateTime now = LocalDateTime.now();
        Donor saved = copyOf(donor, id, donor.getLastDonationDate(), now, now);
        storage.put(id, saved);
        return copyOf(saved, saved.getId(), saved.getLastDonationDate(), saved.getCreatedAt(), saved.getUpdatedAt());
    }

    @Override
    public Optional<Donor> findById(long id) {
        Donor found = storage.get(id);
        return Optional.ofNullable(found)
                .map(d -> copyOf(d, d.getId(), d.getLastDonationDate(), d.getCreatedAt(), d.getUpdatedAt()));
    }

    @Override
    public Optional<Donor> findByCode(String donorCode) {
        if (donorCode == null) {
            return Optional.empty();
        }
        return storage.values().stream()
                .filter(d -> donorCode.equalsIgnoreCase(d.getDonorCode()))
                .findFirst()
                .map(d -> copyOf(d, d.getId(), d.getLastDonationDate(), d.getCreatedAt(), d.getUpdatedAt()));
    }

    @Override
    public Optional<Donor> findByEmail(String email) {
        if (email == null) {
            return Optional.empty();
        }
        return storage.values().stream()
                .filter(d -> email.equalsIgnoreCase(d.getEmail()))
                .findFirst()
                .map(d -> copyOf(d, d.getId(), d.getLastDonationDate(), d.getCreatedAt(), d.getUpdatedAt()));
    }

    @Override
    public List<Donor> findAll() {
        return storage.values().stream()
                .sorted(Comparator.comparing(Donor::getFullName).thenComparing(Donor::getId))
                .map(d -> copyOf(d, d.getId(), d.getLastDonationDate(), d.getCreatedAt(), d.getUpdatedAt()))
                .toList();
    }

    @Override
    public List<Donor> findAvailableByBloodGroup(BloodGroup bloodGroup) {
        return storage.values().stream()
                .filter(d -> d.getAvailabilityStatus() == DonorAvailabilityStatus.AVAILABLE)
                .filter(d -> d.getBloodGroup() == bloodGroup)
                .map(d -> copyOf(d, d.getId(), d.getLastDonationDate(), d.getCreatedAt(), d.getUpdatedAt()))
                .toList();
    }

    @Override
    public Donor update(Donor donor) {
        Donor existing = storage.get(donor.getId());
        if (existing == null) {
            throw new EntityNotFoundException("Donor not found with id=" + donor.getId());
        }
        Donor updated = copyOf(
                donor, existing.getId(), donor.getLastDonationDate(),
                existing.getCreatedAt(), LocalDateTime.now());
        storage.put(existing.getId(), updated);
        return copyOf(updated, updated.getId(), updated.getLastDonationDate(),
                updated.getCreatedAt(), updated.getUpdatedAt());
    }

    @Override
    public void updateAvailability(long donorId, DonorAvailabilityStatus status) {
        Donor existing = storage.get(donorId);
        if (existing == null) {
            throw new EntityNotFoundException("Donor not found with id=" + donorId);
        }
        Donor updated = new Donor(
                existing.getId(), existing.getDonorCode(), existing.getFullName(),
                existing.getBloodGroup(), existing.getCity(), existing.getState(),
                existing.getPostalCode(), existing.getContactNumber(), existing.getEmail(),
                status, existing.isConsentToShareContact(), existing.getLastDonationDate(),
                existing.getNotes(), existing.getCreatedAt(), LocalDateTime.now()
        );
        storage.put(donorId, updated);
    }

    void updateLastDonationDate(long donorId, LocalDate donationDate) {
        Donor existing = storage.get(donorId);
        if (existing != null && (existing.getLastDonationDate() == null
                || existing.getLastDonationDate().isBefore(donationDate))) {
            existing.updateLastDonationDate(donationDate);
        }
    }

    private static Donor copyOf(
            Donor source,
            Long id,
            LocalDate lastDonation,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        return new Donor(
                id,
                source.getDonorCode(),
                source.getFullName(),
                source.getBloodGroup(),
                source.getCity(),
                source.getState(),
                source.getPostalCode(),
                source.getContactNumber(),
                source.getEmail(),
                source.getAvailabilityStatus(),
                source.isConsentToShareContact(),
                lastDonation,
                source.getNotes(),
                createdAt,
                updatedAt
        );
    }
}
