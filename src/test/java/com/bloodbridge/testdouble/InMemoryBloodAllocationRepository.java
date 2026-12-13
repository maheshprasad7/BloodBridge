package com.bloodbridge.testdouble;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.model.BloodAllocation;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.infrastructure.repository.BloodAllocationRepository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Simple in-memory test double for {@link BloodAllocationRepository} simulating
 * all-or-nothing transactional allocation across units, allocation history, and requests.
 */
public class InMemoryBloodAllocationRepository implements BloodAllocationRepository {

    private final InMemoryBloodUnitRepository unitRepository;
    private final InMemoryBloodRequestRepository requestRepository;
    private final Map<Long, BloodAllocation> byId = new LinkedHashMap<>();
    private final AtomicLong sequence = new AtomicLong(1);

    public InMemoryBloodAllocationRepository(
            InMemoryBloodUnitRepository unitRepository,
            InMemoryBloodRequestRepository requestRepository
    ) {
        this.unitRepository = unitRepository;
        this.requestRepository = requestRepository;
    }

    @Override
    public List<BloodAllocation> allocateAtomically(
            BloodRequest updatedRequest,
            List<BloodUnit> unitsToAllocate,
            List<BloodAllocation> allocationsToInsert,
            LocalDate asOfDate
    ) {
        // Pre-validate all conditions before mutating state (all-or-nothing semantics).
        for (BloodUnit unit : unitsToAllocate) {
            BloodUnit current = unitRepository.findById(unit.getId())
                    .orElseThrow(() -> new BusinessRuleException("Blood unit missing: " + unit.getUnitId()));
            if (!current.isAvailableAsOf(asOfDate)) {
                throw new BusinessRuleException("Blood unit is no longer AVAILABLE or is expired: " + unit.getUnitId());
            }
            if (findActiveByBloodUnitId(unit.getId()).isPresent()) {
                throw new DuplicateEntityException("Blood unit already allocated: " + unit.getUnitId());
            }
        }
        for (BloodAllocation allocation : allocationsToInsert) {
            if (findByAllocationCode(allocation.getAllocationCode()).isPresent()) {
                throw new DuplicateEntityException("Duplicate allocation code: " + allocation.getAllocationCode());
            }
        }

        // Apply all mutations atomically.
        for (BloodUnit unit : unitsToAllocate) {
            unitRepository.updateStatus(unit.getUnitId(), InventoryStatus.ALLOCATED, null);
        }
        List<BloodAllocation> saved = new ArrayList<>(allocationsToInsert.size());
        for (BloodAllocation alloc : allocationsToInsert) {
            long id = sequence.getAndIncrement();
            BloodAllocation persisted = new BloodAllocation(
                    id,
                    alloc.getAllocationCode(),
                    alloc.getRequestId(),
                    alloc.getBloodUnitId(),
                    alloc.getBloodUnitCode(),
                    alloc.getAllocatedAt(),
                    alloc.getAllocatedBy(),
                    alloc.getNotes()
            );
            byId.put(id, persisted);
            saved.add(persisted);
        }
        requestRepository.updateFulfilledUnits(
                updatedRequest.getId(),
                updatedRequest.getFulfilledUnits(),
                updatedRequest.getStatus()
        );
        return saved;
    }

    @Override
    public List<BloodAllocation> findByRequestId(long requestId) {
        return byId.values().stream()
                .filter(a -> a.getRequestId().equals(requestId))
                .toList();
    }

    @Override
    public Optional<BloodAllocation> findActiveByBloodUnitId(long bloodUnitId) {
        return byId.values().stream()
                .filter(a -> a.getBloodUnitId().equals(bloodUnitId))
                .findFirst();
    }

    @Override
    public Optional<BloodAllocation> findByAllocationCode(String allocationCode) {
        return byId.values().stream()
                .filter(a -> a.getAllocationCode().equals(allocationCode))
                .findFirst();
    }
}
