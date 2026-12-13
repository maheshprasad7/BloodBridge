package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.testdouble.InMemoryHospitalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HospitalServiceTest {

    private HospitalService hospitalService;

    @BeforeEach
    void setUp() {
        hospitalService = new HospitalService(new InMemoryHospitalRepository());
    }

    @Test
    void registersValidHospitalSuccessfully() {
        Hospital input = sampleHospital("HOSP-001", "Northside General", "Springfield", "contact@northside.test");

        Hospital saved = hospitalService.registerHospital(input);

        assertNotNull(saved.getId());
        assertEquals("HOSP-001", saved.getHospitalCode());
        assertEquals("Northside General", saved.getName());
        assertTrue(saved.isActive());
        assertNotNull(saved.getCreatedAt());
    }

    @Test
    void rejectsEmptyHospitalName() {
        Hospital invalid = sampleHospital("HOSP-002", "   ", "Springfield", "valid@hospital.test");
        assertThrows(ValidationException.class, () -> hospitalService.registerHospital(invalid));
    }

    @Test
    void rejectsInvalidEmailAndInvalidContactNumber() {
        Hospital badEmail = sampleHospital("HOSP-003", "Metro Hospital", "Springfield", "not-an-email");
        assertThrows(ValidationException.class, () -> hospitalService.registerHospital(badEmail));

        Hospital badPhone = new Hospital(
                "HOSP-004",
                "Metro Hospital",
                HospitalType.HOSPITAL,
                "10 Main St",
                "Springfield",
                "DemoState",
                "10001",
                "123",
                "metro@hospital.test"
        );
        assertThrows(ValidationException.class, () -> hospitalService.registerHospital(badPhone));
    }

    @Test
    void rejectsDuplicateHospitalByEmailCodeOrNameCityPostal() {
        hospitalService.registerHospital(
                sampleHospital("HOSP-010", "City Care", "Riverdale", "care@city.test")
        );

        Hospital duplicateEmail = sampleHospital("HOSP-011", "Other Care", "Metro", "CARE@city.test");
        assertThrows(DuplicateEntityException.class, () -> hospitalService.registerHospital(duplicateEmail));

        Hospital duplicateCode = sampleHospital("HOSP-010", "Different Care", "Metro", "other@city.test");
        assertThrows(DuplicateEntityException.class, () -> hospitalService.registerHospital(duplicateCode));

        Hospital duplicateLocation = sampleHospital("HOSP-012", "City Care", "Riverdale", "second@city.test");
        assertThrows(DuplicateEntityException.class, () -> hospitalService.registerHospital(duplicateLocation));
    }

    @Test
    void throwsEntityNotFoundWhenHospitalMissing() {
        assertThrows(EntityNotFoundException.class, () -> hospitalService.getHospitalById(999L));
    }

    @Test
    void searchesHospitalsByNameOrCityAndUpdatesDetails() {
        Hospital first = hospitalService.registerHospital(
                sampleHospital("HOSP-020", "Sunrise Clinic", "Lakeside", "sunrise@clinic.test")
        );
        hospitalService.registerHospital(
                sampleHospital("HOSP-021", "Valley Trauma", "Springfield", "valley@trauma.test")
        );

        List<Hospital> byCity = hospitalService.searchHospitals("springfield");
        assertEquals(1, byCity.size());
        assertEquals("Valley Trauma", byCity.get(0).getName());

        List<Hospital> byName = hospitalService.searchHospitals("Sunrise");
        assertEquals(1, byName.size());

        first.updateDetails(
                "Sunrise Medical Center",
                HospitalType.TRAUMA_CENTER,
                "200 Lake View",
                "Lakeside",
                "DemoState",
                "10001",
                "+1-555-0199",
                "sunrise.updated@clinic.test"
        );
        Hospital updated = hospitalService.updateHospital(first);
        assertEquals("Sunrise Medical Center", updated.getName());
        assertEquals(HospitalType.TRAUMA_CENTER, updated.getHospitalType());
    }

    @Test
    void deactivatesAndReactivatesHospital() {
        Hospital saved = hospitalService.registerHospital(
                sampleHospital("HOSP-030", "Eastgate Hospital", "Riverdale", "eastgate@hospital.test")
        );

        Hospital deactivated = hospitalService.deactivateHospital(saved.getId());
        assertFalse(deactivated.isActive());

        Hospital reactivated = hospitalService.activateHospital(saved.getId());
        assertTrue(reactivated.isActive());
    }

    private static Hospital sampleHospital(String code, String name, String city, String email) {
        return new Hospital(
                code,
                name,
                HospitalType.HOSPITAL,
                "100 Health Ave",
                city,
                "DemoState",
                "10001",
                "+1-555-0100",
                email
        );
    }
}
