package com.bloodbridge.testdouble;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.InventorySearchCriteria;
import com.bloodbridge.domain.model.InventorySummary;
import com.bloodbridge.infrastructure.repository.BloodUnitRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simple in-memory test double for {@link BloodUnitRepository} used in unit tests.
 */
public class InMemoryBloodUnitRepository implements BloodUnitRepository {

    private final Map<String, BloodUnit> byUnitId = new LinkedHashMap<>();
    private final AtomicLong sequence = new AtomicLong(1);

    @Override
    public BloodUnit save(BloodUnit bloodUnit) {
        if (byUnitId.containsKey(bloodUnit.getUnitId())) {
            throw new DuplicateEntityException("Duplicate blood-unit ID: " + bloodUnit.getUnitId());
        }
        long id = sequence.getAndIncrement();
        LocalDateTime now = LocalDateTime.now();
        BloodUnit saved = copyOf(bloodUnit, id, bloodUnit.getVersion(), now, now);
        byUnitId.put(saved.getUnitId(), saved);
        return copyOf(saved, saved.getId(), saved.getVersion(), saved.getCreatedAt(), saved.getUpdatedAt());
    }

    @Override
    public Optional<BloodUnit> findById(long id) {
        return byUnitId.values().stream()
                .filter(u -> u.getId() != null && u.getId() == id)
                .findFirst()
                .map(u -> copyOf(u, u.getId(), u.getVersion(), u.getCreatedAt(), u.getUpdatedAt()));
    }

    @Override
    public Optional<BloodUnit> findByUnitId(String unitId) {
        BloodUnit found = byUnitId.get(unitId);
        return Optional.ofNullable(found)
                .map(u -> copyOf(u, u.getId(), u.getVersion(), u.getCreatedAt(), u.getUpdatedAt()));
    }

    @Override
    public List<BloodUnit> findByHospital(long hospitalId) {
        return search(new InventorySearchCriteria(null, null, hospitalId, null));
    }

    @Override
    public List<BloodUnit> findByBloodGroup(BloodGroup bloodGroup) {
        return search(new InventorySearchCriteria(bloodGroup, null, null, null));
    }

    @Override
    public List<BloodUnit> findByComponent(BloodComponent component) {
        return search(new InventorySearchCriteria(null, component, null, null));
    }

    @Override
    public List<BloodUnit> findByStatus(InventoryStatus status) {
        return search(new InventorySearchCriteria(null, null, null, status));
    }

    @Override
    public List<BloodUnit> search(InventorySearchCriteria criteria) {
        return byUnitId.values().stream()
                .filter(u -> criteria.bloodGroup() == null || u.getBloodGroup() == criteria.bloodGroup())
                .filter(u -> criteria.component() == null || u.getComponent() == criteria.component())
                .filter(u -> criteria.hospitalId() == null || u.getHospitalId().equals(criteria.hospitalId()))
                .filter(u -> criteria.status() == null || u.getStatus() == criteria.status())
                .sorted(Comparator.comparing(BloodUnit::getExpiryDate).thenComparing(BloodUnit::getId))
                .map(u -> copyOf(u, u.getId(), u.getVersion(), u.getCreatedAt(), u.getUpdatedAt()))
                .toList();
    }

    @Override
    public List<BloodUnit> findAvailableInventory(LocalDate asOfDate) {
        return byUnitId.values().stream()
                .filter(u -> u.isAvailableAsOf(asOfDate))
                .sorted(Comparator.comparing(BloodUnit::getExpiryDate).thenComparing(BloodUnit::getId))
                .map(u -> copyOf(u, u.getId(), u.getVersion(), u.getCreatedAt(), u.getUpdatedAt()))
                .toList();
    }

    @Override
    public BloodUnit update(BloodUnit bloodUnit) {
        BloodUnit existing = byUnitId.get(bloodUnit.getUnitId());
        if (existing == null) {
            throw new EntityNotFoundException("Blood unit not found: " + bloodUnit.getUnitId());
        }
        BloodUnit updated = copyOf(
                bloodUnit,
                existing.getId(),
                existing.getVersion() + 1,
                existing.getCreatedAt(),
                LocalDateTime.now()
        );
        byUnitId.put(updated.getUnitId(), updated);
        return copyOf(updated, updated.getId(), updated.getVersion(), updated.getCreatedAt(), updated.getUpdatedAt());
    }

    @Override
    public void updateStatus(String unitId, InventoryStatus status, String quarantineReason) {
        BloodUnit existing = byUnitId.get(unitId);
        if (existing == null) {
            throw new EntityNotFoundException("Blood unit not found: " + unitId);
        }
        BloodUnit updated = new BloodUnit(
                existing.getId(),
                existing.getUnitId(),
                existing.getBloodGroup(),
                existing.getComponent(),
                existing.getCollectionDate(),
                existing.getExpiryDate(),
                existing.getHospitalId(),
                status,
                quarantineReason,
                existing.getVersion() + 1,
                existing.getCreatedAt(),
                LocalDateTime.now()
        );
        byUnitId.put(unitId, updated);
    }

    @Override
    public InventorySummary getInventorySummary(LocalDate asOfDate) {
        return InventorySummary.fromUnits(List.copyOf(byUnitId.values()), asOfDate);
    }

    private static BloodUnit copyOf(
            BloodUnit source,
            Long id,
            int version,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        return new BloodUnit(
                id,
                source.getUnitId(),
                source.getBloodGroup(),
                source.getComponent(),
                source.getCollectionDate(),
                source.getExpiryDate(),
                source.getHospitalId(),
                source.getStatus(),
                source.getQuarantineReason(),
                version,
                createdAt,
                updatedAt
        );
    }
}
