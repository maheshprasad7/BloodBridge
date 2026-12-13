package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.RequestSearchCriteria;
import com.bloodbridge.testdouble.InMemoryBloodRequestRepository;
import com.bloodbridge.testdouble.InMemoryHospitalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BloodRequestServiceTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-13T12:00:00Z"), ZoneOffset.UTC);

    private InMemoryHospitalRepository hospitalRepository;
    private InMemoryBloodRequestRepository requestRepository;
    private HospitalService hospitalService;
    private BloodRequestService requestService;
    private Hospital activeHospitalA;
    private Hospital activeHospitalB;

    @BeforeEach
    void setUp() {
        hospitalRepository = new InMemoryHospitalRepository();
        requestRepository = new InMemoryBloodRequestRepository();
        hospitalService = new HospitalService(hospitalRepository);
        requestService = new BloodRequestService(requestRepository, hospitalRepository, FIXED_CLOCK);

        activeHospitalA = hospitalService.registerHospital(new Hospital(
                "HOSP-A", "Northside General", HospitalType.HOSPITAL,
                "10 North Rd", "Springfield", "DemoState", "10001",
                "+1-555-0101", "north@bloodbridge.test"
        ));
        activeHospitalB = hospitalService.registerHospital(new Hospital(
                "HOSP-B", "Eastgate Trauma", HospitalType.TRAUMA_CENTER,
                "20 East Blvd", "Riverdale", "DemoState", "10002",
                "+1-555-0102", "east@bloodbridge.test"
        ));
    }

    @Test
    void createsValidBloodRequestWithGeneratedCodeAndPendingStatus() {
        BloodRequest input = new BloodRequest(
                activeHospitalA.getId(),
                BloodGroup.O_NEGATIVE,
                BloodComponent.PACKED_RED_CELLS,
                4,
                RequestPriority.EMERGENCY,
                "Trauma reserve stock",
                LocalDateTime.of(2026, 12, 13, 18, 0)
        );

        BloodRequest saved = requestService.createRequest(input);

        assertNotNull(saved.getId());
        assertEquals("BR-2026-0001", saved.getRequestCode());
        assertEquals(RequestStatus.PENDING, saved.getStatus());
        assertEquals(0, saved.getFulfilledUnits());
        assertEquals(saved.getId(), requestService.getRequestByCode("BR-2026-0001").getId());
        assertEquals(RequestStatus.PENDING, requestService.getRequestStatus(saved.getId()));
    }

    @Test
    void rejectsRequestForNonexistentOrInactiveHospital() {
        BloodRequest unknownHospital = new BloodRequest(
                9999L, BloodGroup.A_POSITIVE, BloodComponent.WHOLE_BLOOD,
                2, RequestPriority.NORMAL, "Routine surgery", null
        );
        assertThrows(EntityNotFoundException.class, () -> requestService.createRequest(unknownHospital));

        hospitalService.deactivateHospital(activeHospitalA.getId());
        BloodRequest inactiveHospital = new BloodRequest(
                activeHospitalA.getId(), BloodGroup.A_POSITIVE, BloodComponent.WHOLE_BLOOD,
                2, RequestPriority.NORMAL, "Routine surgery", null
        );
        assertThrows(BusinessRuleException.class, () -> requestService.createRequest(inactiveHospital));
    }

    @Test
    void rejectsZeroNegativeUnitsAndMissingMandatoryFields() {
        BloodRequest zeroUnits = new BloodRequest(
                activeHospitalA.getId(), BloodGroup.B_POSITIVE, BloodComponent.PLATELETS,
                0, RequestPriority.URGENT, "Zero units", null
        );
        assertThrows(ValidationException.class, () -> requestService.createRequest(zeroUnits));

        BloodRequest negativeUnits = new BloodRequest(
                activeHospitalA.getId(), BloodGroup.B_POSITIVE, BloodComponent.PLATELETS,
                -3, RequestPriority.URGENT, "Negative units", null
        );
        assertThrows(ValidationException.class, () -> requestService.createRequest(negativeUnits));

        BloodRequest missingBloodGroup = new BloodRequest(
                activeHospitalA.getId(), null, BloodComponent.PLATELETS,
                2, RequestPriority.NORMAL, "Missing group", null
        );
        assertThrows(ValidationException.class, () -> requestService.createRequest(missingBloodGroup));

        BloodRequest missingComponent = new BloodRequest(
                activeHospitalA.getId(), BloodGroup.O_POSITIVE, null,
                2, RequestPriority.NORMAL, "Missing component", null
        );
        assertThrows(ValidationException.class, () -> requestService.createRequest(missingComponent));

        BloodRequest missingPriority = new BloodRequest(
                activeHospitalA.getId(), BloodGroup.O_POSITIVE, BloodComponent.WHOLE_BLOOD,
                2, null, "Missing priority", null
        );
        assertThrows(ValidationException.class, () -> requestService.createRequest(missingPriority));
    }

    @Test
    void updatesPendingRequestAndRejectsUpdatesAfterCancelOrFulfill() {
        BloodRequest created = requestService.createRequest(new BloodRequest(
                activeHospitalA.getId(), BloodGroup.A_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                3, RequestPriority.NORMAL, "Scheduled procedure", null
        ));

        created.updateDetails(
                BloodGroup.A_NEGATIVE,
                BloodComponent.WHOLE_BLOOD,
                5,
                RequestPriority.URGENT,
                "Updated requirement",
                LocalDateTime.of(2026, 12, 14, 9, 0)
        );
        BloodRequest updated = requestService.updateRequest(created);
        assertEquals(BloodGroup.A_NEGATIVE, updated.getBloodGroup());
        assertEquals(BloodComponent.WHOLE_BLOOD, updated.getComponent());
        assertEquals(5, updated.getRequestedUnits());
        assertEquals(RequestPriority.URGENT, updated.getPriority());

        requestService.cancelRequest(updated.getId());
        BloodRequest cancelledUpdateAttempt = new BloodRequest(
                updated.getId(), updated.getRequestCode(), activeHospitalA.getId(),
                BloodGroup.O_NEGATIVE, BloodComponent.WHOLE_BLOOD, 2, 0,
                RequestPriority.NORMAL, RequestStatus.PENDING, "Retry", null, null, null
        );
        assertThrows(BusinessRuleException.class, () -> requestService.updateRequest(cancelledUpdateAttempt));

        BloodRequest second = requestService.createRequest(new BloodRequest(
                activeHospitalA.getId(), BloodGroup.B_NEGATIVE, BloodComponent.FRESH_FROZEN_PLASMA,
                2, RequestPriority.NORMAL, "Plasma reserve", null
        ));
        requestService.updateFulfilledUnits(second.getId(), 2);
        BloodRequest fulfilledUpdateAttempt = new BloodRequest(
                second.getId(), second.getRequestCode(), activeHospitalA.getId(),
                BloodGroup.B_NEGATIVE, BloodComponent.FRESH_FROZEN_PLASMA, 4, 2,
                RequestPriority.URGENT, RequestStatus.FULFILLED, "More units", null, null, null
        );
        assertThrows(BusinessRuleException.class, () -> requestService.updateRequest(fulfilledUpdateAttempt));
    }

    @Test
    void cancelsPendingRequestAndRejectsFulfilledOrRepeatedCancellation() {
        BloodRequest pending = requestService.createRequest(new BloodRequest(
                activeHospitalA.getId(), BloodGroup.AB_POSITIVE, BloodComponent.CRYOPRECIPITATE,
                2, RequestPriority.NORMAL, "Initial request", null
        ));

        BloodRequest cancelled = requestService.cancelRequest(pending.getId());
        assertEquals(RequestStatus.CANCELLED, cancelled.getStatus());

        assertThrows(InvalidStateTransitionException.class, () -> requestService.cancelRequest(pending.getId()));

        BloodRequest fulfilled = requestService.createRequest(new BloodRequest(
                activeHospitalA.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                2, RequestPriority.URGENT, "Urgent request", null
        ));
        requestService.updateFulfilledUnits(fulfilled.getId(), 2);
        assertThrows(InvalidStateTransitionException.class, () -> requestService.cancelRequest(fulfilled.getId()));
    }

    @Test
    void derivesFulfillmentStatusAndEnforcesBounds() {
        BloodRequest req = requestService.createRequest(new BloodRequest(
                activeHospitalA.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                5, RequestPriority.URGENT, "Multi-unit request", null
        ));

        BloodRequest partial = requestService.updateFulfilledUnits(req.getId(), 2);
        assertEquals(2, partial.getFulfilledUnits());
        assertEquals(RequestStatus.PARTIALLY_FULFILLED, partial.getStatus());

        BloodRequest resetZero = requestService.updateFulfilledUnits(req.getId(), 0);
        assertEquals(0, resetZero.getFulfilledUnits());
        assertEquals(RequestStatus.PENDING, resetZero.getStatus());

        BloodRequest fulfilled = requestService.updateFulfilledUnits(req.getId(), 5);
        assertEquals(5, fulfilled.getFulfilledUnits());
        assertEquals(RequestStatus.FULFILLED, fulfilled.getStatus());

        assertThrows(ValidationException.class, () -> requestService.updateFulfilledUnits(req.getId(), 6));
        assertThrows(ValidationException.class, () -> requestService.updateFulfilledUnits(req.getId(), -1));

        BloodRequest toCancel = requestService.createRequest(new BloodRequest(
                activeHospitalB.getId(), BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                3, RequestPriority.EMERGENCY, "Cancelled before fulfillment", null
        ));
        requestService.cancelRequest(toCancel.getId());
        assertThrows(InvalidStateTransitionException.class,
                () -> requestService.updateFulfilledUnits(toCancel.getId(), 1));
    }

    @Test
    void filtersRequestsByHospitalAndSearchCriteria() {
        BloodRequest r1 = requestService.createRequest(new BloodRequest(
                activeHospitalA.getId(), BloodGroup.O_NEGATIVE, BloodComponent.PACKED_RED_CELLS,
                2, RequestPriority.EMERGENCY, "Hospital A emergency", null
        ));
        requestService.createRequest(new BloodRequest(
                activeHospitalB.getId(), BloodGroup.A_POSITIVE, BloodComponent.PLATELETS,
                3, RequestPriority.NORMAL, "Hospital B normal", null
        ));

        assertEquals(1, requestService.getRequestsByHospital(activeHospitalA.getId()).size());
        assertEquals(2, requestService.getAllRequests().size());

        List<BloodRequest> emergencyRbc = requestService.searchRequests(new RequestSearchCriteria(
                null, BloodGroup.O_NEGATIVE, BloodComponent.PACKED_RED_CELLS,
                RequestPriority.EMERGENCY, RequestStatus.PENDING
        ));
        assertEquals(1, emergencyRbc.size());
        assertEquals(r1.getRequestCode(), emergencyRbc.get(0).getRequestCode());
    }
}
