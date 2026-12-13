package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.InventorySearchCriteria;
import com.bloodbridge.domain.model.InventorySummary;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BloodInventoryServiceTest {

    private static final LocalDate FIXED_TODAY = LocalDate.of(2026, 12, 12);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC);

    private InMemoryHospitalRepository hospitalRepository;
    private InMemoryBloodUnitRepository bloodUnitRepository;
    private HospitalService hospitalService;
    private BloodInventoryService inventoryService;
    private Hospital activeHospitalA;
    private Hospital activeHospitalB;

    @BeforeEach
    void setUp() {
        hospitalRepository = new InMemoryHospitalRepository();
        bloodUnitRepository = new InMemoryBloodUnitRepository();
        hospitalService = new HospitalService(hospitalRepository);
        inventoryService = new BloodInventoryService(bloodUnitRepository, hospitalRepository, FIXED_CLOCK);

        activeHospitalA = hospitalService.registerHospital(new Hospital(
                "HOSP-A", "Northside General", HospitalType.HOSPITAL,
                "10 North Rd", "Springfield", "DemoState", "10001",
                "+1-555-0101", "north@bloodbridge.test"
        ));
        activeHospitalB = hospitalService.registerHospital(new Hospital(
                "HOSP-B", "Central Blood Bank", HospitalType.BLOOD_BANK,
                "20 Central Ave", "Riverdale", "DemoState", "10002",
                "+1-555-0102", "central@bloodbridge.test"
        ));
    }

    @Test
    void registersValidBloodUnitSuccessfully() {
        BloodUnit unit = new BloodUnit(
                "UNIT-001",
                BloodGroup.O_POSITIVE,
                BloodComponent.PACKED_RED_CELLS,
                FIXED_TODAY.minusDays(3),
                FIXED_TODAY.plusDays(30),
                activeHospitalA.getId()
        );

        BloodUnit saved = inventoryService.addBloodUnit(unit);

        assertNotNull(saved.getId());
        assertEquals("UNIT-001", saved.getUnitId());
        assertEquals(InventoryStatus.AVAILABLE, saved.getStatus());
        assertEquals(saved.getUnitId(), inventoryService.getBloodUnitByUnitId("UNIT-001").getUnitId());
    }

    @Test
    void rejectsDuplicateUnitId() {
        BloodUnit first = new BloodUnit(
                "UNIT-DUP", BloodGroup.A_POSITIVE, BloodComponent.WHOLE_BLOOD,
                FIXED_TODAY.minusDays(1), FIXED_TODAY.plusDays(20), activeHospitalA.getId()
        );
        inventoryService.addBloodUnit(first);

        BloodUnit duplicate = new BloodUnit(
                "UNIT-DUP", BloodGroup.A_POSITIVE, BloodComponent.WHOLE_BLOOD,
                FIXED_TODAY.minusDays(1), FIXED_TODAY.plusDays(20), activeHospitalA.getId()
        );
        assertThrows(DuplicateEntityException.class, () -> inventoryService.addBloodUnit(duplicate));
    }

    @Test
    void rejectsFutureCollectionDate() {
        BloodUnit futureCollection = new BloodUnit(
                "UNIT-FUT", BloodGroup.B_NEGATIVE, BloodComponent.PLATELETS,
                FIXED_TODAY.plusDays(1), FIXED_TODAY.plusDays(6), activeHospitalA.getId()
        );

        assertThrows(ValidationException.class, () -> inventoryService.addBloodUnit(futureCollection));
    }

    @Test
    void rejectsExpiryOnOrBeforeCollectionDateAndAlreadyExpiredRegistration() {
        BloodUnit sameDayExpiry = new BloodUnit(
                "UNIT-EXP-1", BloodGroup.AB_POSITIVE, BloodComponent.FRESH_FROZEN_PLASMA,
                FIXED_TODAY, FIXED_TODAY, activeHospitalA.getId()
        );
        assertThrows(ValidationException.class, () -> inventoryService.addBloodUnit(sameDayExpiry));

        BloodUnit alreadyExpired = new BloodUnit(
                "UNIT-EXP-2", BloodGroup.AB_POSITIVE, BloodComponent.FRESH_FROZEN_PLASMA,
                FIXED_TODAY.minusDays(20), FIXED_TODAY.minusDays(1), activeHospitalA.getId()
        );
        assertThrows(BusinessRuleException.class, () -> inventoryService.addBloodUnit(alreadyExpired));
    }

    @Test
    void rejectsNonexistentOrInactiveHospital() {
        BloodUnit unknownHospitalUnit = new BloodUnit(
                "UNIT-NO-HOSP", BloodGroup.O_NEGATIVE, BloodComponent.PACKED_RED_CELLS,
                FIXED_TODAY.minusDays(2), FIXED_TODAY.plusDays(25), 9999L
        );
        assertThrows(EntityNotFoundException.class, () -> inventoryService.addBloodUnit(unknownHospitalUnit));

        hospitalService.deactivateHospital(activeHospitalA.getId());
        BloodUnit inactiveHospitalUnit = new BloodUnit(
                "UNIT-INACTIVE-HOSP", BloodGroup.O_NEGATIVE, BloodComponent.PACKED_RED_CELLS,
                FIXED_TODAY.minusDays(2), FIXED_TODAY.plusDays(25), activeHospitalA.getId()
        );
        assertThrows(BusinessRuleException.class, () -> inventoryService.addBloodUnit(inactiveHospitalUnit));
    }

    @Test
    void neverTreatsExpiredInventoryAsAvailableWithControlledClock() {
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-SHORT-LIFE", BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                FIXED_TODAY.minusDays(2), FIXED_TODAY.plusDays(3), activeHospitalA.getId()
        ));
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-LONG-LIFE", BloodGroup.A_NEGATIVE, BloodComponent.PACKED_RED_CELLS,
                FIXED_TODAY.minusDays(2), FIXED_TODAY.plusDays(30), activeHospitalA.getId()
        ));

        // Advance clock by 10 days: UNIT-SHORT-LIFE has passed expiryDate even if stored status is AVAILABLE.
        Clock tenDaysLater = Clock.fixed(Instant.parse("2026-12-22T10:00:00Z"), ZoneOffset.UTC);
        BloodInventoryService futureViewService =
                new BloodInventoryService(bloodUnitRepository, hospitalRepository, tenDaysLater);

        List<BloodUnit> available = futureViewService.getAvailableInventory();
        assertEquals(1, available.size());
        assertEquals("UNIT-LONG-LIFE", available.get(0).getUnitId());

        List<BloodUnit> filteredAvailable = futureViewService.searchInventory(
                new InventorySearchCriteria(BloodGroup.A_NEGATIVE, null, null, InventoryStatus.AVAILABLE)
        );
        assertEquals(1, filteredAvailable.size());
        assertEquals("UNIT-LONG-LIFE", filteredAvailable.get(0).getUnitId());

        List<BloodUnit> filteredExpired = futureViewService.searchInventory(
                new InventorySearchCriteria(null, null, null, InventoryStatus.EXPIRED)
        );
        assertEquals(1, filteredExpired.size());
        assertEquals("UNIT-SHORT-LIFE", filteredExpired.get(0).getUnitId());
    }

    @Test
    void quarantinedInventoryIsNotAvailableAndRequiresReason() {
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-Q-1", BloodGroup.B_POSITIVE, BloodComponent.WHOLE_BLOOD,
                FIXED_TODAY.minusDays(1), FIXED_TODAY.plusDays(25), activeHospitalA.getId()
        ));

        assertThrows(ValidationException.class, () -> inventoryService.quarantineUnit("UNIT-Q-1", "  "));

        BloodUnit quarantined = inventoryService.quarantineUnit("UNIT-Q-1", "Pending screening verification");
        assertEquals(InventoryStatus.QUARANTINED, quarantined.getStatus());
        assertTrue(inventoryService.getAvailableInventory().isEmpty());

        BloodUnit cleared = inventoryService.changeInventoryStatus("UNIT-Q-1", InventoryStatus.AVAILABLE, null);
        assertEquals(InventoryStatus.AVAILABLE, cleared.getStatus());
        assertEquals(1, inventoryService.getAvailableInventory().size());
    }

    @Test
    void rejectsInvalidStatusTransitionsAndPreservesInventoryOnHospitalDeactivation() {
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-ALLOC-1", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                FIXED_TODAY.minusDays(3), FIXED_TODAY.plusDays(20), activeHospitalA.getId()
        ));

        inventoryService.changeInventoryStatus("UNIT-ALLOC-1", InventoryStatus.ALLOCATED, null);

        // Allocated units cannot be casually returned to AVAILABLE or RESERVED.
        assertThrows(InvalidStateTransitionException.class,
                () -> inventoryService.changeInventoryStatus("UNIT-ALLOC-1", InventoryStatus.AVAILABLE, null));
        assertThrows(InvalidStateTransitionException.class,
                () -> inventoryService.changeInventoryStatus("UNIT-ALLOC-1", InventoryStatus.RESERVED, null));

        // Deactivating hospital must not delete its inventory.
        hospitalService.deactivateHospital(activeHospitalA.getId());
        List<BloodUnit> units = inventoryService.getBloodUnitsByHospital(activeHospitalA.getId());
        assertEquals(1, units.size());
        assertEquals("UNIT-ALLOC-1", units.get(0).getUnitId());
        assertFalse(hospitalService.getHospitalById(activeHospitalA.getId()).isActive());
    }

    @Test
    void filtersInventoryAndCalculatesDerivedSummaryAccurately() {
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-S-1", BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                FIXED_TODAY.minusDays(5), FIXED_TODAY.plusDays(20), activeHospitalA.getId()
        ));
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-S-2", BloodGroup.O_POSITIVE, BloodComponent.PLATELETS,
                FIXED_TODAY.minusDays(2), FIXED_TODAY.plusDays(2), activeHospitalA.getId()
        ));
        inventoryService.addBloodUnit(new BloodUnit(
                "UNIT-S-3", BloodGroup.A_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                FIXED_TODAY.minusDays(4), FIXED_TODAY.plusDays(25), activeHospitalB.getId()
        ));
        inventoryService.quarantineUnit("UNIT-S-3", "Routine QC hold");

        List<BloodUnit> filtered = inventoryService.searchInventory(
                new InventorySearchCriteria(BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS, activeHospitalA.getId(), null)
        );
        assertEquals(1, filtered.size());
        assertEquals("UNIT-S-1", filtered.get(0).getUnitId());

        // Evaluate summary 5 days later so UNIT-S-2 is expired.
        InventorySummary summary = inventoryService.getInventorySummary(FIXED_TODAY.plusDays(5));

        assertEquals(3, summary.totalUnits());
        assertEquals(1, summary.availableUnits());
        assertEquals(1, summary.expiredUnits());
        assertEquals(2L, summary.unitsByBloodGroup().get(BloodGroup.O_POSITIVE));
        assertEquals(1L, summary.unitsByBloodGroup().get(BloodGroup.A_POSITIVE));
        assertEquals(2L, summary.unitsByComponent().get(BloodComponent.PACKED_RED_CELLS));
        assertEquals(1L, summary.unitsByComponent().get(BloodComponent.PLATELETS));
        assertEquals(2L, summary.unitsByHospitalId().get(activeHospitalA.getId()));
        assertEquals(1L, summary.unitsByHospitalId().get(activeHospitalB.getId()));
    }
}
