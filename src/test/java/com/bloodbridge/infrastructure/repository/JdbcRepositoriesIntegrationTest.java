package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.enums.DonorResponseStatus;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodAllocation;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.domain.model.Donor;
import com.bloodbridge.domain.model.DonorResponse;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.InventorySummary;
import com.bloodbridge.domain.model.RequestSearchCriteria;
import com.bloodbridge.infrastructure.database.ConnectionFactory;
import com.bloodbridge.infrastructure.database.DatabaseConfig;
import com.bloodbridge.infrastructure.database.JdbcConnectionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JDBC integration tests executed ONLY when {@code BLOODBRIDGE_TEST_DB_URL}
 * is explicitly configured for an isolated test database.
 */
@Tag("integration")
@EnabledIfEnvironmentVariable(named = "BLOODBRIDGE_TEST_DB_URL", matches = ".+")
class JdbcRepositoriesIntegrationTest {

    private ConnectionFactory connectionFactory;
    private JdbcHospitalRepository hospitalRepository;
    private JdbcBloodUnitRepository bloodUnitRepository;
    private JdbcBloodRequestRepository bloodRequestRepository;
    private JdbcBloodAllocationRepository bloodAllocationRepository;
    private JdbcDonorRepository donorRepository;
    private JdbcDonorResponseRepository donorResponseRepository;
    private JdbcDonationHistoryRepository donationHistoryRepository;
    private String testSuffix;

    @BeforeEach
    void setUp() {
        String url = System.getenv("BLOODBRIDGE_TEST_DB_URL");
        String user = System.getenv("BLOODBRIDGE_TEST_DB_USER");
        String password = System.getenv("BLOODBRIDGE_TEST_DB_PASSWORD");

        DatabaseConfig config = new DatabaseConfig(url, user, password, 5);
        connectionFactory = new JdbcConnectionFactory(config);
        connectionFactory.verifyConnectivity();

        hospitalRepository = new JdbcHospitalRepository(connectionFactory);
        bloodUnitRepository = new JdbcBloodUnitRepository(connectionFactory);
        bloodRequestRepository = new JdbcBloodRequestRepository(connectionFactory);
        bloodAllocationRepository = new JdbcBloodAllocationRepository(connectionFactory);
        donorRepository = new JdbcDonorRepository(connectionFactory);
        donorResponseRepository = new JdbcDonorResponseRepository(connectionFactory);
        donationHistoryRepository = new JdbcDonationHistoryRepository(connectionFactory);
        testSuffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connectionFactory == null) {
            return;
        }
        try (Connection conn = connectionFactory.getConnection()) {
            try (PreparedStatement psHist = conn.prepareStatement(
                    "DELETE FROM donation_history WHERE donation_code LIKE ?")) {
                psHist.setString(1, "IT-DONHIST-" + testSuffix + "%");
                psHist.executeUpdate();
            }
            try (PreparedStatement psResp = conn.prepareStatement(
                    "DELETE FROM donor_responses WHERE response_code LIKE ?")) {
                psResp.setString(1, "IT-RESP-" + testSuffix + "%");
                psResp.executeUpdate();
            }
            try (PreparedStatement psDonors = conn.prepareStatement(
                    "DELETE FROM donors WHERE donor_code LIKE ?")) {
                psDonors.setString(1, "IT-DON-" + testSuffix + "%");
                psDonors.executeUpdate();
            }
            try (PreparedStatement psAllocs = conn.prepareStatement(
                    "DELETE FROM request_allocations WHERE allocation_code LIKE ?")) {
                psAllocs.setString(1, "IT-ALLOC-" + testSuffix + "%");
                psAllocs.executeUpdate();
            }
            try (PreparedStatement psRequests = conn.prepareStatement(
                    "DELETE FROM blood_requests WHERE request_code LIKE ?")) {
                psRequests.setString(1, "IT-REQ-" + testSuffix + "%");
                psRequests.executeUpdate();
            }
            try (PreparedStatement psUnits = conn.prepareStatement(
                    "DELETE FROM blood_units WHERE unit_code LIKE ?")) {
                psUnits.setString(1, "IT-UNIT-" + testSuffix + "%");
                psUnits.executeUpdate();
            }
            try (PreparedStatement psHosp = conn.prepareStatement(
                    "DELETE FROM hospitals WHERE hospital_code LIKE ?")) {
                psHosp.setString(1, "IT-HOSP-" + testSuffix + "%");
                psHosp.executeUpdate();
            }
        }
    }

    @Test
    void persistsHospitalsAndBloodUnitsViaJdbc() {
        Hospital hospital = hospitalRepository.save(new Hospital(
                "IT-HOSP-" + testSuffix,
                "Integration Test Hospital " + testSuffix,
                HospitalType.HOSPITAL,
                "1 Test Way",
                "TestCity",
                "TestState",
                "90001",
                "+1-555-0190",
                "it-" + testSuffix.toLowerCase() + "@bloodbridge.test"
        ));

        assertTrue(hospitalRepository.findById(hospital.getId()).isPresent());
        assertFalse(hospitalRepository.search("TestCity").isEmpty());

        LocalDate today = LocalDate.now();
        BloodUnit unit = bloodUnitRepository.save(new BloodUnit(
                "IT-UNIT-" + testSuffix + "-1",
                BloodGroup.O_POSITIVE,
                BloodComponent.PACKED_RED_CELLS,
                today.minusDays(2),
                today.plusDays(20),
                hospital.getId()
        ));

        assertTrue(bloodUnitRepository.findByUnitId(unit.getUnitId()).isPresent());

        assertThrows(DuplicateEntityException.class, () -> bloodUnitRepository.save(new BloodUnit(
                unit.getUnitId(),
                BloodGroup.O_POSITIVE,
                BloodComponent.PACKED_RED_CELLS,
                today.minusDays(2),
                today.plusDays(20),
                hospital.getId()
        )));

        bloodUnitRepository.updateStatus(unit.getUnitId(), InventoryStatus.QUARANTINED, "Integration check");
        BloodUnit reloaded = bloodUnitRepository.findByUnitId(unit.getUnitId()).orElseThrow();
        assertEquals(InventoryStatus.QUARANTINED, reloaded.getStatus());

        List<BloodUnit> hospitalUnits = bloodUnitRepository.findByHospital(hospital.getId());
        assertEquals(1, hospitalUnits.size());

        InventorySummary summary = bloodUnitRepository.getInventorySummary(today);
        assertTrue(summary.totalUnits() >= 1);

        BloodRequest request = new BloodRequest(
                null,
                "IT-REQ-" + testSuffix + "-1",
                hospital.getId(),
                BloodGroup.O_POSITIVE,
                BloodComponent.PACKED_RED_CELLS,
                3,
                0,
                RequestPriority.URGENT,
                RequestStatus.PENDING,
                "Integration request check",
                null,
                null,
                null
        );
        BloodRequest savedRequest = bloodRequestRepository.save(request);
        assertTrue(bloodRequestRepository.findByRequestCode(savedRequest.getRequestCode()).isPresent());

        BloodRequest updatedRequest = bloodRequestRepository.updateFulfilledUnits(
                savedRequest.getId(), 2, RequestStatus.PARTIALLY_FULFILLED
        );
        assertEquals(RequestStatus.PARTIALLY_FULFILLED, updatedRequest.getStatus());
        assertEquals(1, bloodRequestRepository.search(new RequestSearchCriteria(
                hospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                RequestPriority.URGENT, RequestStatus.PARTIALLY_FULFILLED
        )).size());

        // Clear quarantine back to AVAILABLE and test transactional allocation via JDBC
        bloodUnitRepository.updateStatus(unit.getUnitId(), InventoryStatus.AVAILABLE, null);
        BloodUnit availableUnit = bloodUnitRepository.findByUnitId(unit.getUnitId()).orElseThrow();
        updatedRequest.applyFulfilledUnits(3);
        BloodAllocation alloc = new BloodAllocation(
                "IT-ALLOC-" + testSuffix + "-1",
                updatedRequest.getId(),
                availableUnit.getId(),
                availableUnit.getUnitId(),
                LocalDateTime.now(),
                "integration-test",
                "Transactional JDBC allocation test"
        );
        List<BloodAllocation> savedAllocs = bloodAllocationRepository.allocateAtomically(
                updatedRequest, List.of(availableUnit), List.of(alloc), today
        );
        assertEquals(1, savedAllocs.size());
        assertEquals(InventoryStatus.ALLOCATED,
                bloodUnitRepository.findByUnitId(unit.getUnitId()).orElseThrow().getStatus());
        assertEquals(RequestStatus.FULFILLED,
                bloodRequestRepository.findById(updatedRequest.getId()).orElseThrow().getStatus());
        assertTrue(bloodAllocationRepository.findActiveByBloodUnitId(availableUnit.getId()).isPresent());

        // Donor Connection JDBC round-trip (family request verification + response + donation history)
        BloodRequest familyReq = BloodRequest.familyRequest(
                hospital.getId(), "TestCity", "Family Submitter", "+1-555-0777",
                BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS, 1,
                RequestPriority.URGENT, "Family integration check", null
        );
        familyReq.assignRequestCodeIfMissing("IT-REQ-" + testSuffix + "-FAM");
        BloodRequest savedFamilyReq = bloodRequestRepository.save(familyReq);
        savedFamilyReq.verify("it-verifier", "Verified in IT", LocalDateTime.now());
        bloodRequestRepository.update(savedFamilyReq);
        assertFalse(bloodRequestRepository.findPublicVerifiedActive(
                BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS, "TestCity", RequestPriority.URGENT
        ).isEmpty());

        Donor donor = donorRepository.save(new Donor(
                "IT-DON-" + testSuffix + "-1",
                "Integration Donor",
                BloodGroup.O_POSITIVE,
                "TestCity",
                "TestState",
                "90001",
                "+1-555-0888",
                "it-donor-" + testSuffix.toLowerCase() + "@bloodbridge.test",
                DonorAvailabilityStatus.AVAILABLE,
                true,
                null
        ));

        DonorResponse resp = donorResponseRepository.save(new DonorResponse(
                "IT-RESP-" + testSuffix + "-1",
                donor.getId(),
                savedFamilyReq.getId(),
                true,
                "Willing to donate",
                LocalDateTime.now()
        ));

        // Duplicate active response must be rejected by DB uq_active_donor_request_response
        assertThrows(DuplicateEntityException.class, () -> donorResponseRepository.save(new DonorResponse(
                "IT-RESP-" + testSuffix + "-DUP",
                donor.getId(),
                savedFamilyReq.getId(),
                true,
                "Duplicate",
                LocalDateTime.now()
        )));

        resp.updateByHospital(DonorResponseStatus.ACCEPTED, "it-coord", "Accepted", LocalDateTime.now());
        DonorResponse acceptedResp = donorResponseRepository.update(resp);
        acceptedResp.markCompleted("it-dr", "Completed cleanly", LocalDateTime.now());

        DonationHistoryRecord hist = donorResponseRepository.confirmCompletedDonationAtomically(
                acceptedResp,
                new DonationHistoryRecord(
                        null,
                        "IT-DONHIST-" + testSuffix + "-1",
                        donor.getId(),
                        savedFamilyReq.getId(),
                        acceptedResp.getId(),
                        hospital.getId(),
                        BloodGroup.O_POSITIVE,
                        BloodComponent.PACKED_RED_CELLS,
                        today,
                        1,
                        "it-dr",
                        "Completed cleanly",
                        null
                )
        );
        assertEquals(1, donationHistoryRepository.findByDonorId(donor.getId()).size());
        assertEquals(today, donorRepository.findById(donor.getId()).orElseThrow().getLastDonationDate());
        assertEquals(hist.getDonationCode(),
                donationHistoryRepository.findByHospitalId(hospital.getId()).get(0).getDonationCode());
    }
}
