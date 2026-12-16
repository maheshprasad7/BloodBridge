package com.bloodbridge.application.service;

import com.bloodbridge.application.service.DemoDataService.DemoLoadResult;
import com.bloodbridge.domain.enums.DonorResponseStatus;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.domain.model.Donor;
import com.bloodbridge.domain.model.DonorResponse;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.testdouble.InMemoryBloodRequestRepository;
import com.bloodbridge.testdouble.InMemoryDonationHistoryRepository;
import com.bloodbridge.testdouble.InMemoryDonorRepository;
import com.bloodbridge.testdouble.InMemoryDonorResponseRepository;
import com.bloodbridge.testdouble.InMemoryHospitalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemoDataServiceTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);

    private InMemoryHospitalRepository hospitalRepository;
    private InMemoryBloodRequestRepository requestRepository;
    private InMemoryDonorRepository donorRepository;
    private InMemoryDonationHistoryRepository historyRepository;
    private InMemoryDonorResponseRepository responseRepository;

    private HospitalService hospitalService;
    private BloodRequestService requestService;
    private DonorService donorService;
    private DonorConnectionService connectionService;
    private DemoDataService demoDataService;

    @BeforeEach
    void setUp() {
        hospitalRepository = new InMemoryHospitalRepository();
        requestRepository = new InMemoryBloodRequestRepository();
        donorRepository = new InMemoryDonorRepository();
        historyRepository = new InMemoryDonationHistoryRepository();
        responseRepository = new InMemoryDonorResponseRepository(donorRepository, historyRepository);

        hospitalService = new HospitalService(hospitalRepository);
        requestService = new BloodRequestService(requestRepository, hospitalRepository, FIXED_CLOCK);
        donorService = new DonorService(donorRepository, FIXED_CLOCK);
        connectionService = new DonorConnectionService(
                donorRepository,
                responseRepository,
                historyRepository,
                requestRepository,
                hospitalRepository,
                EligibilityRuleConfiguration.unconfigured(),
                FIXED_CLOCK
        );

        demoDataService = new DemoDataService(
                hospitalRepository,
                hospitalService,
                donorRepository,
                donorService,
                requestRepository,
                requestService,
                responseRepository,
                connectionService,
                FIXED_CLOCK
        );
    }

    @Test
    void loadDemoDataSeedsMysuruAndBengaluruHospitalsIndianDonorsAndIsRepeatable() {
        Hospital existingHospital = hospitalService.registerHospital(new Hospital(
                "HOSP-CUSTOM-99",
                "User Custom Clinic",
                HospitalType.HOSPITAL,
                "10 Custom St",
                "Hubballi",
                "Karnataka",
                "580001",
                "+91-000-0000099",
                "custom@placeholder.bloodbridge.invalid"
        ));

        DemoLoadResult first = demoDataService.loadDemoData();
        assertEquals(12, first.hospitalsCreated());
        assertEquals(8, first.donorsCreated());
        assertEquals(5, first.requestsCreated());
        assertEquals(1, first.responsesCreated());

        // Existing custom record preserved
        assertTrue(hospitalRepository.findById(existingHospital.getId()).isPresent());
        assertEquals(13, hospitalRepository.findAll().size());

        // Verify Mysuru & Bengaluru hospital coverage
        List<Hospital> mysuru = hospitalRepository.search("Mysuru");
        List<Hospital> bengaluru = hospitalRepository.search("Bengaluru");
        assertEquals(6, mysuru.size());
        assertEquals(6, bengaluru.size());

        // Second run must create zero duplicates
        DemoLoadResult second = demoDataService.loadDemoData();
        assertEquals(0, second.totalCreated());

        // Aarav Sharma (DON-DEMO-0001) can volunteer for REQ-DEMO-0001 cleanly
        Donor demoDonor1 = donorRepository.findByCode("DON-DEMO-0001").orElseThrow();
        assertEquals("Aarav Sharma", demoDonor1.getFullName());
        assertEquals("Mysuru", demoDonor1.getCity());
        BloodRequest demoReq1 = requestRepository.findByRequestCode("REQ-DEMO-0001").orElseThrow();

        DonorResponse response = connectionService.volunteerToDonate(
                demoDonor1.getId(), demoReq1.getId(), true, "[ACADEMIC DEMO] Volunteer offer");
        assertEquals(DonorResponseStatus.PENDING, response.getStatus());

        DonorResponse contacted = connectionService.updateResponseByHospital(
                response.getId(), DonorResponseStatus.CONTACTED, "Coordinator Demo", "Coordinator called");
        assertEquals(DonorResponseStatus.CONTACTED, contacted.getStatus());

        DonorResponse accepted = connectionService.updateResponseByHospital(
                response.getId(), DonorResponseStatus.ACCEPTED, "Coordinator Demo", "Screening scheduled");
        assertEquals(DonorResponseStatus.ACCEPTED, accepted.getStatus());

        DonationHistoryRecord donation = connectionService.confirmCompletedDonation(
                response.getId(), "Coordinator Demo", LocalDate.of(2026, 12, 15), 1,
                "[ACADEMIC DEMO] Completed smoothly");
        assertEquals(demoDonor1.getId(), donation.getDonorId());
        assertEquals(1, historyRepository.findByDonorId(demoDonor1.getId()).size());
    }
}
