package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodAllocation;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.BloodUnit;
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
        testSuffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connectionFactory == null) {
            return;
        }
        try (Connection conn = connectionFactory.getConnection()) {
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
    }
}
