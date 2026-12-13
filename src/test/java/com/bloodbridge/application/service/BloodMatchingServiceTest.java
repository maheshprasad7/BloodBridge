package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodAllocation;
import com.bloodbridge.domain.model.BloodMatchResult;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration.EligibilityRule;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.testdouble.InMemoryBloodAllocationRepository;
import com.bloodbridge.testdouble.InMemoryBloodRequestRepository;
import com.bloodbridge.testdouble.InMemoryBloodUnitRepository;
import com.bloodbridge.testdouble.InMemoryHospitalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloodMatchingServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-13T12:00:00Z"), ZoneOffset.UTC);

    private InMemoryHospitalRepository hospitalRepository;
    private InMemoryBloodUnitRepository unitRepository;
    private InMemoryBloodRequestRepository requestRepository;
    private InMemoryBloodAllocationRepository allocationRepository;

    private HospitalService hospitalService;
    private BloodInventoryService inventoryService;
    private BloodRequestService requestService;
    private BloodMatchingService matchingService;

    private Hospital activeHospital;
    private Hospital inactiveHospital;

    @BeforeEach
    void setUp() {
        hospitalRepository = new InMemoryHospitalRepository();
        unitRepository = new InMemoryBloodUnitRepository();
        requestRepository = new InMemoryBloodRequestRepository();
        allocationRepository = new InMemoryBloodAllocationRepository(unitRepository, requestRepository);

        hospitalService = new HospitalService(hospitalRepository);
        inventoryService = new BloodInventoryService(unitRepository, hospitalRepository, FIXED_CLOCK);
        requestService = new BloodRequestService(requestRepository, hospitalRepository, FIXED_CLOCK);

        EligibilityRuleConfiguration config = EligibilityRuleConfiguration.withValidatedRules(List.of(
                new EligibilityRule(
                        BloodGroup.O_POSITIVE,
                        BloodComponent.PACKED_RED_CELLS,
                        true,
                        "TEST-VALIDATED-EXACT-MATCH-v1"
                ),
                new EligibilityRule(
                        BloodGroup.A_NEGATIVE,
                        BloodComponent.PLATELETS,
                        true,
                        "TEST-VALIDATED-EXACT-MATCH-v1"
                )
        ));

        matchingService = new BloodMatchingService(
                requestRepository,
                unitRepository,
                hospitalRepository,
                allocationRepository,
                config,
                FIXED_CLOCK
        );

        activeHospital = hospitalService.registerHospital(new Hospital(
                "HOSP-ACT", "Northside General", HospitalType.HOSPITAL,
                "10 North Rd", "Springfield", "DemoState", "10001",
                "+1-555-0101", "active@bloodbridge.test"
        ));
        inactiveHospital = hospitalService.registerHospital(new Hospital(
                "HOSP-INACT", "Westside Annex", HospitalType.BLOOD_BANK,
                "99 West Rd", "Springfield", "DemoState", "10003",
                "+1-555-0109", "inactive@bloodbridge.test"
        ));
    }

    @Test
    void matchesExactGroupAndComponentExcludesIneligibleStatusesAndSortsFefo() {
        // Eligible units with varying expiry dates (should sort earliest expiry first: FEFO)
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-LATE", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(2), TODAY.plusDays(25), activeHospital.getId()
        ));
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-EARLY", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(10), TODAY.plusDays(5), activeHospital.getId()
        ));
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-MID", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(5), TODAY.plusDays(12), activeHospital.getId()
        ));

        // Different blood group / component (must never be broadened automatically)
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-WRONG-GROUP", BloodGroup.O_NEGATIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(5), TODAY.plusDays(10), activeHospital.getId()
        ));
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-WRONG-COMP", BloodGroup.O_POSITIVE, BloodComponent.WHOLE_BLOOD,
                TODAY.minusDays(5), TODAY.plusDays(10), activeHospital.getId()
        ));

        // Excluded lifecycle statuses
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-QUARANTINED", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(3), TODAY.plusDays(15), activeHospital.getId()
        ));
        inventoryService.quarantineUnit("UNIT-QUARANTINED", "Screening hold");

        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-RESERVED", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(3), TODAY.plusDays(15), activeHospital.getId()
        ));
        inventoryService.changeInventoryStatus("UNIT-RESERVED", InventoryStatus.RESERVED, null);

        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-ALLOCATED", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(3), TODAY.plusDays(15), activeHospital.getId()
        ));
        inventoryService.changeInventoryStatus("UNIT-ALLOCATED", InventoryStatus.ALLOCATED, null);

        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-UNAVAILABLE", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(3), TODAY.plusDays(15), activeHospital.getId()
        ));
        inventoryService.changeInventoryStatus("UNIT-UNAVAILABLE", InventoryStatus.UNAVAILABLE, null);

        // Unit that will expire when clock advances 3 days
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-SOON-EXPIRED", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(10), TODAY.plusDays(2), activeHospital.getId()
        ));

        // Unit stored at a hospital that gets deactivated
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-INACTIVE-HOSP", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                TODAY.minusDays(3), TODAY.plusDays(10), inactiveHospital.getId()
        ));
        hospitalService.deactivateHospital(inactiveHospital.getId());

        BloodRequest request = requestService.createRequest(new BloodRequest(
                activeHospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                3, RequestPriority.URGENT, "Surgery support", null
        ));

        // Advance clock by 3 days so UNIT-SOON-EXPIRED is expired.
        Clock threeDaysLater = Clock.fixed(Instant.parse("2026-12-16T12:00:00Z"), ZoneOffset.UTC);
        BloodMatchingService matchOnDec16 = new BloodMatchingService(
                requestRepository, unitRepository, hospitalRepository, allocationRepository,
                EligibilityRuleConfiguration.withValidatedRules(List.of(
                        new EligibilityRule(
                                BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                                true, "TEST-VALIDATED-EXACT-MATCH-v1")
                )),
                threeDaysLater
        );

        BloodMatchResult result = matchOnDec16.findMatchingUnits(request.getId());

        assertTrue(result.isEligibilityConfigured());
        assertEquals(request.getRequestCode(), result.getRequestCode());
        assertEquals(3, result.getRequiredQuantity());
        assertEquals(3, result.getEligibleUnitsFound());
        assertEquals(List.of("UNIT-EARLY", "UNIT-MID", "UNIT-LATE"), result.getEligibleUnitIds());
        assertTrue(result.getEligibilityMessage().contains("qualified clinical verification"));
    }

    @Test
    void blocksMatchingAndAllocationWhenClinicalEligibilityNotConfigured() {
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-B-POS", BloodGroup.B_POSITIVE, BloodComponent.WHOLE_BLOOD,
                TODAY.minusDays(1), TODAY.plusDays(20), activeHospital.getId()
        ));
        BloodRequest unconfiguredRequest = requestService.createRequest(new BloodRequest(
                activeHospital.getId(), BloodGroup.B_POSITIVE, BloodComponent.WHOLE_BLOOD,
                1, RequestPriority.NORMAL, "Unconfigured rule check", null
        ));

        BloodMatchResult result = matchingService.findMatchingUnits(unconfiguredRequest.getId());
        assertFalse(result.isEligibilityConfigured());
        assertEquals(0, result.getEligibleUnitsFound());
        assertTrue(result.getEligibilityMessage().contains("not configured"));

        assertThrows(BusinessRuleException.class, () ->
                matchingService.allocateUnits(
                        unconfiguredRequest.getId(), List.of("UNIT-B-POS"), "demo-user", null));

        // Also verify unverified demo configuration is rejected when demo bypass is false.
        BloodMatchingService strictDemoCheck = new BloodMatchingService(
                requestRepository, unitRepository, hospitalRepository, allocationRepository,
                EligibilityRuleConfiguration.unverifiedDemoConfiguration(
                        List.of(new EligibilityRule(
                                BloodGroup.B_POSITIVE, BloodComponent.WHOLE_BLOOD,
                                false, "UNVERIFIED_DEMO_DATA")),
                        false
                ),
                FIXED_CLOCK
        );
        BloodMatchResult unvalidatedResult = strictDemoCheck.findMatchingUnits(unconfiguredRequest.getId());
        assertFalse(unvalidatedResult.isEligibilityConfigured());
        assertEquals(0, unvalidatedResult.getEligibleUnitsFound());
        assertTrue(unvalidatedResult.getEligibilityMessage().contains("not clinically validated"));
    }

    @Test
    void allocatesFullAndPartialRequestsAndUpdatesInventoryAndRequestStatus() {
        for (int i = 1; i <= 5; i++) {
            inventoryService.addBloodUnit(new BloodUnit(
                    "UNIT-ALLOC-" + i, BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                    TODAY.minusDays(2), TODAY.plusDays(20 + i), activeHospital.getId()
            ));
        }

        // Full allocation of 2 units
        BloodRequest fullReq = requestService.createRequest(new BloodRequest(
                activeHospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                2, RequestPriority.EMERGENCY, "Emergency trauma", null
        ));
        List<BloodAllocation> fullAllocs = matchingService.allocateUnits(
                fullReq.getId(), List.of("UNIT-ALLOC-1", "UNIT-ALLOC-2"), "coordinator-1", "Full batch"
        );
        assertEquals(2, fullAllocs.size());
        assertEquals(RequestStatus.FULFILLED, requestService.getRequestById(fullReq.getId()).getStatus());
        assertEquals(2, requestService.getRequestById(fullReq.getId()).getFulfilledUnits());
        assertEquals(InventoryStatus.ALLOCATED, inventoryService.getBloodUnitByUnitId("UNIT-ALLOC-1").getStatus());
        assertEquals(InventoryStatus.ALLOCATED, inventoryService.getBloodUnitByUnitId("UNIT-ALLOC-2").getStatus());

        // Partial allocation (2 of 3) followed by final 1 unit later
        BloodRequest partialReq = requestService.createRequest(new BloodRequest(
                activeHospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                3, RequestPriority.URGENT, "Multi-step allocation", null
        ));
        matchingService.allocateUnits(
                partialReq.getId(), List.of("UNIT-ALLOC-3", "UNIT-ALLOC-4"), "coordinator-1", "First 2 units"
        );
        BloodRequest afterPartial = requestService.getRequestById(partialReq.getId());
        assertEquals(RequestStatus.PARTIALLY_FULFILLED, afterPartial.getStatus());
        assertEquals(2, afterPartial.getFulfilledUnits());

        matchingService.allocateUnits(
                partialReq.getId(), List.of("UNIT-ALLOC-5"), "coordinator-1", "Remaining 1 unit"
        );
        BloodRequest afterComplete = requestService.getRequestById(partialReq.getId());
        assertEquals(RequestStatus.FULFILLED, afterComplete.getStatus());
        assertEquals(3, afterComplete.getFulfilledUnits());
        assertEquals(3, matchingService.getAllocationsForRequest(partialReq.getId()).size());
    }

    @Test
    void rejectsOverAllocationDuplicatesCancelledFulfilledAndExpiredUnits() {
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-ERR-1", BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                TODAY.minusDays(1), TODAY.plusDays(4), activeHospital.getId()
        ));
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-ERR-2", BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                TODAY.minusDays(1), TODAY.plusDays(5), activeHospital.getId()
        ));

        BloodRequest smallReq = requestService.createRequest(new BloodRequest(
                activeHospital.getId(), BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                1, RequestPriority.NORMAL, "Single unit needed", null
        ));

        // Exceeds remaining quantity
        assertThrows(BusinessRuleException.class, () ->
                matchingService.allocateUnits(
                        smallReq.getId(), List.of("UNIT-ERR-1", "UNIT-ERR-2"), "coord", null));

        // Duplicate unit inside same allocation call
        assertThrows(DuplicateEntityException.class, () ->
                matchingService.allocateUnits(
                        smallReq.getId(), List.of("UNIT-ERR-1", "UNIT-ERR-1"), "coord", null));

        // Allocate UNIT-ERR-1 validly to fulfill smallReq
        matchingService.allocateUnits(smallReq.getId(), List.of("UNIT-ERR-1"), "coord", null);

        // Already fulfilled request rejected
        assertThrows(InvalidStateTransitionException.class, () ->
                matchingService.allocateUnits(smallReq.getId(), List.of("UNIT-ERR-2"), "coord", null));

        // Duplicate allocation of UNIT-ERR-1 to a second request rejected
        BloodRequest secondReq = requestService.createRequest(new BloodRequest(
                activeHospital.getId(), BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                2, RequestPriority.URGENT, "Second request", null
        ));
        assertThrows(BusinessRuleException.class, () ->
                matchingService.allocateUnits(secondReq.getId(), List.of("UNIT-ERR-1"), "coord", null));

        // Cancelled request rejected
        BloodRequest cancelledReq = requestService.createRequest(new BloodRequest(
                activeHospital.getId(), BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                1, RequestPriority.NORMAL, "To cancel", null
        ));
        requestService.cancelRequest(cancelledReq.getId());
        assertThrows(InvalidStateTransitionException.class, () ->
                matchingService.allocateUnits(cancelledReq.getId(), List.of("UNIT-ERR-2"), "coord", null));

        // Expired unit rejected (advance clock 10 days past expiry of UNIT-ERR-2)
        Clock expiredClock = Clock.fixed(Instant.parse("2026-12-23T12:00:00Z"), ZoneOffset.UTC);
        BloodMatchingService expiredMatching = new BloodMatchingService(
                requestRepository, unitRepository, hospitalRepository, allocationRepository,
                EligibilityRuleConfiguration.withValidatedRules(List.of(
                        new EligibilityRule(
                                BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                                true, "TEST-VALIDATED-EXACT-MATCH-v1")
                )),
                expiredClock
        );
        assertThrows(BusinessRuleException.class, () ->
                expiredMatching.allocateUnits(secondReq.getId(), List.of("UNIT-ERR-2"), "coord", null));
        // Ensure failed allocation left secondReq unchanged
        assertEquals(RequestStatus.PENDING, requestService.getRequestById(secondReq.getId()).getStatus());
        assertEquals(0, requestService.getRequestById(secondReq.getId()).getFulfilledUnits());
    }
}
