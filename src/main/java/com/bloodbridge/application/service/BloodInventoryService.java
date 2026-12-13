package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.InventorySearchCriteria;
import com.bloodbridge.domain.model.InventorySummary;
import com.bloodbridge.infrastructure.repository.BloodUnitRepository;
import com.bloodbridge.infrastructure.repository.HospitalRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Application service coordinating blood inventory operations, lifecycle state transitions,
 * expiry-aware availability filtering, and unit-derived stock summaries.
 */
public class BloodInventoryService {

    private final BloodUnitRepository bloodUnitRepository;
    private final HospitalRepository hospitalRepository;
    private final Clock clock;

    public BloodInventoryService(
            BloodUnitRepository bloodUnitRepository,
            HospitalRepository hospitalRepository
    ) {
        this(bloodUnitRepository, hospitalRepository, Clock.systemDefaultZone());
    }

    /**
     * Constructor accepting an explicit {@link Clock} for deterministic date/expiry testing.
     */
    public BloodInventoryService(
            BloodUnitRepository bloodUnitRepository,
            HospitalRepository hospitalRepository,
            Clock clock
    ) {
        this.bloodUnitRepository = Objects.requireNonNull(bloodUnitRepository, "BloodUnitRepository must not be null");
        this.hospitalRepository = Objects.requireNonNull(hospitalRepository, "HospitalRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null");
    }

    /**
     * Registers a new individual blood unit after validating fields, hospital status,
     * date constraints, and unit-ID uniqueness.
     */
    public BloodUnit addBloodUnit(BloodUnit bloodUnit) {
        if (bloodUnit == null) {
            throw new ValidationException("Blood unit must not be null.");
        }
        LocalDate today = currentDate();
        bloodUnit.validateForPersistence(today);

        Hospital hospital = hospitalRepository.findById(bloodUnit.getHospitalId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Cannot register blood unit: hospital not found with id=" + bloodUnit.getHospitalId()
                ));
        if (!hospital.isActive()) {
            throw new BusinessRuleException(
                    "Inactive hospital (id=" + hospital.getId() + ") is not allowed to register new blood inventory."
            );
        }
        if (bloodUnit.getStatus() == InventoryStatus.AVAILABLE && bloodUnit.isExpiredAsOf(today)) {
            throw new BusinessRuleException(
                    "Expired blood unit (" + bloodUnit.getUnitId() + ") cannot be registered as AVAILABLE."
            );
        }
        if (bloodUnitRepository.findByUnitId(bloodUnit.getUnitId()).isPresent()) {
            throw new DuplicateEntityException("Blood unit ID already exists: " + bloodUnit.getUnitId());
        }

        return bloodUnitRepository.save(bloodUnit);
    }

    public BloodUnit getBloodUnitByUnitId(String unitId) {
        if (unitId == null || unitId.isBlank()) {
            throw new ValidationException("Blood-unit ID must not be empty.");
        }
        return bloodUnitRepository.findByUnitId(unitId.trim())
                .orElseThrow(() -> new EntityNotFoundException("Blood unit not found: " + unitId));
    }

    public BloodUnit getBloodUnitById(long id) {
        if (id <= 0) {
            throw new ValidationException("Blood unit database ID must be positive.");
        }
        return bloodUnitRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Blood unit not found with id=" + id));
    }

    public List<BloodUnit> getBloodUnitsByHospital(long hospitalId) {
        if (hospitalId <= 0) {
            throw new ValidationException("Hospital ID must be positive.");
        }
        hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new EntityNotFoundException("Hospital not found with id=" + hospitalId));
        return bloodUnitRepository.findByHospital(hospitalId);
    }

    /**
     * Searches blood inventory using optional filters while enforcing expiry safety:
     * expired units are never returned when filtering for {@link InventoryStatus#AVAILABLE}.
     */
    public List<BloodUnit> searchInventory(InventorySearchCriteria criteria) {
        InventorySearchCriteria effective = criteria != null ? criteria : InventorySearchCriteria.all();
        LocalDate today = currentDate();

        if (effective.status() == InventoryStatus.EXPIRED) {
            InventorySearchCriteria withoutStatus = new InventorySearchCriteria(
                    effective.bloodGroup(),
                    effective.component(),
                    effective.hospitalId(),
                    null
            );
            return bloodUnitRepository.search(withoutStatus).stream()
                    .filter(unit -> unit.getStatus() == InventoryStatus.EXPIRED || unit.isExpiredAsOf(today))
                    .toList();
        }

        List<BloodUnit> results = bloodUnitRepository.search(effective);
        if (effective.status() == InventoryStatus.AVAILABLE) {
            return results.stream()
                    .filter(unit -> unit.isAvailableAsOf(today))
                    .toList();
        }
        return results;
    }

    public List<BloodUnit> getAvailableInventory() {
        LocalDate today = currentDate();
        return bloodUnitRepository.findAvailableInventory(today).stream()
                .filter(unit -> unit.isAvailableAsOf(today))
                .toList();
    }

    public BloodUnit updateBloodUnitDetails(
            String unitId,
            BloodGroup bloodGroup,
            BloodComponent component,
            LocalDate collectionDate,
            LocalDate expiryDate
    ) {
        BloodUnit existing = getBloodUnitByUnitId(unitId);
        existing.updatePermittedDetails(bloodGroup, component, collectionDate, expiryDate, currentDate());
        return bloodUnitRepository.update(existing);
    }

    public BloodUnit changeInventoryStatus(String unitId, InventoryStatus targetStatus, String reason) {
        BloodUnit existing = getBloodUnitByUnitId(unitId);
        existing.transitionStatus(targetStatus, reason, currentDate());
        bloodUnitRepository.updateStatus(existing.getUnitId(), existing.getStatus(), existing.getQuarantineReason());
        return bloodUnitRepository.findByUnitId(existing.getUnitId()).orElse(existing);
    }

    public BloodUnit quarantineUnit(String unitId, String reason) {
        return changeInventoryStatus(unitId, InventoryStatus.QUARANTINED, reason);
    }

    /**
     * Computes stock summaries directly from individual blood-unit records as of the service clock date.
     */
    public InventorySummary getInventorySummary() {
        return bloodUnitRepository.getInventorySummary(currentDate());
    }

    public InventorySummary getInventorySummary(LocalDate asOfDate) {
        if (asOfDate == null) {
            throw new ValidationException("Reference date must not be null.");
        }
        return bloodUnitRepository.getInventorySummary(asOfDate);
    }

    private LocalDate currentDate() {
        return LocalDate.now(clock);
    }
}
