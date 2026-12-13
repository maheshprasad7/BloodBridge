package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodAllocation;
import com.bloodbridge.domain.model.BloodMatchResult;
import com.bloodbridge.domain.model.BloodMatchResult.MatchedUnit;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration.EligibilityDecision;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.InventorySearchCriteria;
import com.bloodbridge.infrastructure.repository.BloodAllocationRepository;
import com.bloodbridge.infrastructure.repository.BloodRequestRepository;
import com.bloodbridge.infrastructure.repository.BloodUnitRepository;
import com.bloodbridge.infrastructure.repository.HospitalRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Application service coordinating conservative blood matching (FEFO ordering with explicit
 * eligibility configuration) and transactional blood-unit allocation.
 */
public class BloodMatchingService {

    private static final Comparator<MatchedUnit> FEFO_COMPARATOR =
            Comparator.comparing(MatchedUnit::expiryDate).thenComparing(MatchedUnit::unitId);

    private final BloodRequestRepository bloodRequestRepository;
    private final BloodUnitRepository bloodUnitRepository;
    private final HospitalRepository hospitalRepository;
    private final BloodAllocationRepository bloodAllocationRepository;
    private final EligibilityRuleConfiguration eligibilityConfig;
    private final Clock clock;

    /**
     * Safe default constructor using an unconfigured eligibility policy (blocks matching/allocation
     * until validated rules are configured) and the system clock.
     */
    public BloodMatchingService(
            BloodRequestRepository bloodRequestRepository,
            BloodUnitRepository bloodUnitRepository,
            HospitalRepository hospitalRepository,
            BloodAllocationRepository bloodAllocationRepository
    ) {
        this(
                bloodRequestRepository,
                bloodUnitRepository,
                hospitalRepository,
                bloodAllocationRepository,
                EligibilityRuleConfiguration.unconfigured(),
                Clock.systemDefaultZone()
        );
    }

    public BloodMatchingService(
            BloodRequestRepository bloodRequestRepository,
            BloodUnitRepository bloodUnitRepository,
            HospitalRepository hospitalRepository,
            BloodAllocationRepository bloodAllocationRepository,
            EligibilityRuleConfiguration eligibilityConfig,
            Clock clock
    ) {
        this.bloodRequestRepository = Objects.requireNonNull(
                bloodRequestRepository, "BloodRequestRepository must not be null");
        this.bloodUnitRepository = Objects.requireNonNull(
                bloodUnitRepository, "BloodUnitRepository must not be null");
        this.hospitalRepository = Objects.requireNonNull(
                hospitalRepository, "HospitalRepository must not be null");
        this.bloodAllocationRepository = Objects.requireNonNull(
                bloodAllocationRepository, "BloodAllocationRepository must not be null");
        this.eligibilityConfig = Objects.requireNonNull(
                eligibilityConfig, "EligibilityRuleConfiguration must not be null");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null");
    }

    /**
     * Finds eligible blood units for the given request, sorted earliest-expiry-first (FEFO).
     * Never broadens search to alternative blood groups or components, and returns zero units
     * if clinical eligibility is not configured.
     */
    public BloodMatchResult findMatchingUnits(long requestId) {
        if (requestId <= 0) {
            throw new ValidationException("Request ID must be a positive identifier.");
        }
        BloodRequest request = bloodRequestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Blood request not found with id=" + requestId));

        int remainingQuantity = Math.max(0, request.getRequestedUnits() - request.getFulfilledUnits());
        EligibilityDecision decision =
                eligibilityConfig.evaluate(request.getBloodGroup(), request.getComponent());

        if (!decision.allowed()) {
            return new BloodMatchResult(
                    request.getRequestCode(),
                    request.getBloodGroup(),
                    request.getComponent(),
                    remainingQuantity,
                    List.of(),
                    false,
                    decision.message()
            );
        }

        if (request.getStatus() == RequestStatus.CANCELLED || request.getStatus() == RequestStatus.FULFILLED) {
            return new BloodMatchResult(
                    request.getRequestCode(),
                    request.getBloodGroup(),
                    request.getComponent(),
                    remainingQuantity,
                    List.of(),
                    true,
                    "Request is " + request.getStatus() + " and cannot receive further units. "
                            + EligibilityRuleConfiguration.CLINICAL_VERIFICATION_NOTICE
            );
        }

        LocalDate today = LocalDate.now(clock);
        Map<Long, Hospital> hospitalsById = loadHospitalMap();

        List<BloodUnit> candidates = bloodUnitRepository.search(new InventorySearchCriteria(
                request.getBloodGroup(),
                request.getComponent(),
                null,
                InventoryStatus.AVAILABLE
        ));

        List<MatchedUnit> matched = new ArrayList<>();
        for (BloodUnit unit : candidates) {
            if (!unit.isAvailableAsOf(today)) {
                continue;
            }
            Hospital storingHospital = hospitalsById.get(unit.getHospitalId());
            if (storingHospital == null || !storingHospital.isActive()) {
                continue;
            }
            if (unit.getId() != null
                    && bloodAllocationRepository.findActiveByBloodUnitId(unit.getId()).isPresent()) {
                continue;
            }
            matched.add(new MatchedUnit(
                    unit.getUnitId(),
                    storingHospital.getId(),
                    storingHospital.getName(),
                    unit.getCollectionDate(),
                    unit.getExpiryDate()
            ));
        }

        matched.sort(FEFO_COMPARATOR);

        return new BloodMatchResult(
                request.getRequestCode(),
                request.getBloodGroup(),
                request.getComponent(),
                remainingQuantity,
                matched,
                true,
                decision.message()
        );
    }

    /**
     * Atomically allocates the selected blood units to the target blood request.
     * Supports partial and full fulfillment while enforcing eligibility and transaction safety.
     */
    public List<BloodAllocation> allocateUnits(
            long requestId,
            List<String> selectedUnitIds,
            String allocatedBy,
            String notes
    ) {
        if (requestId <= 0) {
            throw new ValidationException("Request ID must be a positive identifier.");
        }
        if (selectedUnitIds == null || selectedUnitIds.isEmpty()) {
            throw new ValidationException("At least one blood-unit ID must be provided for allocation.");
        }

        List<String> normalizedUnitIds = normalizeAndCheckUnique(selectedUnitIds);
        BloodRequest request = bloodRequestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Blood request not found with id=" + requestId));

        if (request.getStatus() == RequestStatus.CANCELLED) {
            throw new InvalidStateTransitionException(
                    "Cancelled request " + request.getRequestCode() + " cannot receive allocations."
            );
        }
        if (request.getStatus() == RequestStatus.FULFILLED) {
            throw new InvalidStateTransitionException(
                    "Already fulfilled request " + request.getRequestCode() + " cannot receive more allocations."
            );
        }

        EligibilityDecision decision =
                eligibilityConfig.evaluate(request.getBloodGroup(), request.getComponent());
        if (!decision.allowed()) {
            throw new BusinessRuleException(decision.message());
        }

        int remaining = request.getRequestedUnits() - request.getFulfilledUnits();
        if (normalizedUnitIds.size() > remaining) {
            throw new BusinessRuleException(
                    "Cannot allocate " + normalizedUnitIds.size() + " unit(s) to request "
                            + request.getRequestCode() + "; remaining required quantity is " + remaining + "."
            );
        }

        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, Hospital> hospitalsById = loadHospitalMap();

        List<BloodUnit> unitsToAllocate = new ArrayList<>(normalizedUnitIds.size());
        List<BloodAllocation> allocationsToInsert = new ArrayList<>(normalizedUnitIds.size());

        for (String unitId : normalizedUnitIds) {
            BloodUnit unit = bloodUnitRepository.findByUnitId(unitId)
                    .orElseThrow(() -> new EntityNotFoundException("Blood unit not found: " + unitId));

            if (unit.getBloodGroup() != request.getBloodGroup()
                    || unit.getComponent() != request.getComponent()) {
                throw new BusinessRuleException(
                        "Blood unit " + unitId + " (" + unit.getBloodGroup() + "/" + unit.getComponent()
                                + ") does not match request " + request.getRequestCode()
                                + " (" + request.getBloodGroup() + "/" + request.getComponent() + ")."
                );
            }

            Hospital storingHospital = hospitalsById.get(unit.getHospitalId());
            if (storingHospital == null || !storingHospital.isActive()) {
                throw new BusinessRuleException(
                        "Blood unit " + unitId + " belongs to an inactive or nonexistent hospital."
                );
            }

            if (!unit.isAvailableAsOf(today)) {
                throw new BusinessRuleException(
                        "Blood unit " + unitId + " is not eligible for allocation (status="
                                + unit.getStatus() + ", expiry=" + unit.getExpiryDate() + ")."
                );
            }

            if (bloodAllocationRepository.findActiveByBloodUnitId(unit.getId()).isPresent()) {
                throw new DuplicateEntityException("Blood unit " + unitId + " is already allocated.");
            }

            unitsToAllocate.add(unit);
            BloodAllocation allocation = new BloodAllocation(
                    generateAllocationCode(),
                    request.getId(),
                    unit.getId(),
                    unit.getUnitId(),
                    now,
                    allocatedBy,
                    notes
            );
            allocation.validate();
            allocationsToInsert.add(allocation);
        }

        // Reuse Stage 3 request fulfillment logic to transition PENDING -> PARTIALLY_FULFILLED / FULFILLED.
        request.applyFulfilledUnits(request.getFulfilledUnits() + unitsToAllocate.size());

        return bloodAllocationRepository.allocateAtomically(
                request,
                unitsToAllocate,
                allocationsToInsert,
                today
        );
    }

    public List<BloodAllocation> getAllocationsForRequest(long requestId) {
        if (requestId <= 0) {
            throw new ValidationException("Request ID must be a positive identifier.");
        }
        bloodRequestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Blood request not found with id=" + requestId));
        return bloodAllocationRepository.findByRequestId(requestId);
    }

    private Map<Long, Hospital> loadHospitalMap() {
        Map<Long, Hospital> map = new HashMap<>();
        for (Hospital hospital : hospitalRepository.findAll()) {
            map.put(hospital.getId(), hospital);
        }
        return map;
    }

    private static List<String> normalizeAndCheckUnique(List<String> unitIds) {
        List<String> normalized = new ArrayList<>(unitIds.size());
        Set<String> seen = new HashSet<>();
        for (String raw : unitIds) {
            if (raw == null || raw.isBlank()) {
                throw new ValidationException("Selected blood-unit ID must not be blank.");
            }
            String trimmed = raw.trim();
            if (!seen.add(trimmed)) {
                throw new DuplicateEntityException("Duplicate blood-unit ID in allocation request: " + trimmed);
            }
            normalized.add(trimmed);
        }
        return normalized;
    }

    private String generateAllocationCode() {
        int year = Year.now(clock).getValue();
        return "ALLOC-" + year + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
