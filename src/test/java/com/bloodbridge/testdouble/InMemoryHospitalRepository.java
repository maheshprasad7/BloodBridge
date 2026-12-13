package com.bloodbridge.testdouble;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.infrastructure.repository.HospitalRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simple in-memory test double for {@link HospitalRepository} used in unit tests.
 */
public class InMemoryHospitalRepository implements HospitalRepository {

    private final Map<Long, Hospital> storage = new LinkedHashMap<>();
    private final AtomicLong sequence = new AtomicLong(1);

    @Override
    public Hospital save(Hospital hospital) {
        if (findByCode(hospital.getHospitalCode()).isPresent()
                || findByEmail(hospital.getEmail()).isPresent()) {
            throw new DuplicateEntityException("Duplicate hospital in test storage.");
        }
        long id = sequence.getAndIncrement();
        LocalDateTime now = LocalDateTime.now();
        Hospital copy = copyOf(hospital, id, now, now);
        storage.put(id, copy);
        return copyOf(copy, copy.getId(), copy.getCreatedAt(), copy.getUpdatedAt());
    }

    @Override
    public Optional<Hospital> findById(long id) {
        Hospital found = storage.get(id);
        return Optional.ofNullable(found).map(h -> copyOf(h, h.getId(), h.getCreatedAt(), h.getUpdatedAt()));
    }

    @Override
    public Optional<Hospital> findByCode(String hospitalCode) {
        if (hospitalCode == null) {
            return Optional.empty();
        }
        return storage.values().stream()
                .filter(h -> hospitalCode.equalsIgnoreCase(h.getHospitalCode()))
                .findFirst()
                .map(h -> copyOf(h, h.getId(), h.getCreatedAt(), h.getUpdatedAt()));
    }

    @Override
    public Optional<Hospital> findByEmail(String email) {
        if (email == null) {
            return Optional.empty();
        }
        return storage.values().stream()
                .filter(h -> email.equalsIgnoreCase(h.getEmail()))
                .findFirst()
                .map(h -> copyOf(h, h.getId(), h.getCreatedAt(), h.getUpdatedAt()));
    }

    @Override
    public boolean existsByNameCityPostal(String name, String city, String postalCode, Long excludeHospitalId) {
        return storage.values().stream()
                .filter(h -> excludeHospitalId == null || !h.getId().equals(excludeHospitalId))
                .anyMatch(h -> h.getName().equalsIgnoreCase(name)
                        && h.getCity().equalsIgnoreCase(city)
                        && h.getPostalCode().equalsIgnoreCase(postalCode));
    }

    @Override
    public List<Hospital> findAll() {
        return storage.values().stream()
                .sorted(Comparator.comparing(Hospital::getName).thenComparing(Hospital::getId))
                .map(h -> copyOf(h, h.getId(), h.getCreatedAt(), h.getUpdatedAt()))
                .toList();
    }

    @Override
    public List<Hospital> search(String query) {
        String needle = query.trim().toLowerCase();
        return storage.values().stream()
                .filter(h -> h.getName().toLowerCase().contains(needle)
                        || h.getCity().toLowerCase().contains(needle))
                .sorted(Comparator.comparing(Hospital::getName).thenComparing(Hospital::getId))
                .map(h -> copyOf(h, h.getId(), h.getCreatedAt(), h.getUpdatedAt()))
                .toList();
    }

    @Override
    public Hospital update(Hospital hospital) {
        Hospital existing = storage.get(hospital.getId());
        if (existing == null) {
            throw new EntityNotFoundException("Hospital not found with id=" + hospital.getId());
        }
        Hospital updated = copyOf(hospital, existing.getId(), existing.getCreatedAt(), LocalDateTime.now());
        storage.put(existing.getId(), updated);
        return copyOf(updated, updated.getId(), updated.getCreatedAt(), updated.getUpdatedAt());
    }

    @Override
    public void updateStatus(long id, boolean active) {
        Hospital existing = storage.get(id);
        if (existing == null) {
            throw new EntityNotFoundException("Hospital not found with id=" + id);
        }
        if (active) {
            existing.activate();
        } else {
            existing.deactivate();
        }
        existing.setUpdatedAt(LocalDateTime.now());
    }

    private static Hospital copyOf(Hospital source, Long id, LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new Hospital(
                id,
                source.getHospitalCode(),
                source.getName(),
                source.getHospitalType(),
                source.getAddress(),
                source.getCity(),
                source.getState(),
                source.getPostalCode(),
                source.getLatitude(),
                source.getLongitude(),
                source.getContactNumber(),
                source.getEmail(),
                source.isActive(),
                createdAt,
                updatedAt
        );
    }
}
