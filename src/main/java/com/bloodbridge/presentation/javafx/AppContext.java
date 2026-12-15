package com.bloodbridge.presentation.javafx;

import com.bloodbridge.application.service.BloodInventoryService;
import com.bloodbridge.application.service.BloodMatchingService;
import com.bloodbridge.application.service.BloodRequestService;
import com.bloodbridge.application.service.DonorConnectionService;
import com.bloodbridge.application.service.DonorService;
import com.bloodbridge.application.service.HospitalService;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration;
import com.bloodbridge.infrastructure.database.ConnectionFactory;
import com.bloodbridge.infrastructure.database.DatabaseConfig;
import com.bloodbridge.infrastructure.database.JdbcConnectionFactory;
import com.bloodbridge.infrastructure.repository.BloodAllocationRepository;
import com.bloodbridge.infrastructure.repository.BloodRequestRepository;
import com.bloodbridge.infrastructure.repository.BloodUnitRepository;
import com.bloodbridge.infrastructure.repository.DonationHistoryRepository;
import com.bloodbridge.infrastructure.repository.DonorRepository;
import com.bloodbridge.infrastructure.repository.DonorResponseRepository;
import com.bloodbridge.infrastructure.repository.HospitalRepository;
import com.bloodbridge.infrastructure.repository.JdbcBloodAllocationRepository;
import com.bloodbridge.infrastructure.repository.JdbcBloodRequestRepository;
import com.bloodbridge.infrastructure.repository.JdbcBloodUnitRepository;
import com.bloodbridge.infrastructure.repository.JdbcDonationHistoryRepository;
import com.bloodbridge.infrastructure.repository.JdbcDonorRepository;
import com.bloodbridge.infrastructure.repository.JdbcDonorResponseRepository;
import com.bloodbridge.infrastructure.repository.JdbcHospitalRepository;

import java.time.Clock;

/**
 * Lightweight composition root wiring existing repositories and services for the JavaFX desktop UI.
 * Never falls back to fake/sample data if database configuration or MySQL connectivity fails.
 */
public final class AppContext {

    private final AsyncTaskRunner taskRunner = new AsyncTaskRunner();
    private volatile boolean databaseAvailable;
    private volatile String connectionErrorMessage;

    private volatile HospitalService hospitalService;
    private volatile BloodInventoryService inventoryService;
    private volatile BloodRequestService requestService;
    private volatile BloodMatchingService matchingService;
    private volatile DonorService donorService;
    private volatile DonorConnectionService donorConnectionService;

    public synchronized void refreshConnection() {
        try {
            DatabaseConfig config = DatabaseConfig.load();
            ConnectionFactory connectionFactory = new JdbcConnectionFactory(config);
            connectionFactory.verifyConnectivity();

            HospitalRepository hospitalRepository = new JdbcHospitalRepository(connectionFactory);
            BloodUnitRepository bloodUnitRepository = new JdbcBloodUnitRepository(connectionFactory);
            BloodRequestRepository bloodRequestRepository = new JdbcBloodRequestRepository(connectionFactory);
            BloodAllocationRepository allocationRepository = new JdbcBloodAllocationRepository(connectionFactory);
            DonorRepository donorRepository = new JdbcDonorRepository(connectionFactory);
            DonorResponseRepository donorResponseRepository = new JdbcDonorResponseRepository(connectionFactory);
            DonationHistoryRepository donationHistoryRepository = new JdbcDonationHistoryRepository(connectionFactory);

            this.hospitalService = new HospitalService(hospitalRepository);
            this.inventoryService = new BloodInventoryService(bloodUnitRepository, hospitalRepository);
            this.requestService = new BloodRequestService(bloodRequestRepository, hospitalRepository);
            // Safe-by-default: clinical eligibility rules must be explicitly configured/validated.
            this.matchingService = new BloodMatchingService(
                    bloodRequestRepository,
                    bloodUnitRepository,
                    hospitalRepository,
                    allocationRepository,
                    EligibilityRuleConfiguration.unconfigured(),
                    Clock.systemDefaultZone()
            );
            this.donorService = new DonorService(donorRepository);
            this.donorConnectionService = new DonorConnectionService(
                    donorRepository,
                    donorResponseRepository,
                    donationHistoryRepository,
                    bloodRequestRepository,
                    hospitalRepository,
                    EligibilityRuleConfiguration.unconfigured(),
                    Clock.systemDefaultZone()
            );

            this.databaseAvailable = true;
            this.connectionErrorMessage = null;
        } catch (RuntimeException ex) {
            this.databaseAvailable = false;
            this.connectionErrorMessage = UiFormatters.toUserFriendlyError(ex);
            this.hospitalService = null;
            this.inventoryService = null;
            this.requestService = null;
            this.matchingService = null;
            this.donorService = null;
            this.donorConnectionService = null;
        }
    }

    public boolean isDatabaseAvailable() {
        return databaseAvailable;
    }

    public String getConnectionErrorMessage() {
        return connectionErrorMessage;
    }

    public HospitalService getHospitalService() {
        requireAvailable();
        return hospitalService;
    }

    public BloodInventoryService getInventoryService() {
        requireAvailable();
        return inventoryService;
    }

    public BloodRequestService getRequestService() {
        requireAvailable();
        return requestService;
    }

    public BloodMatchingService getMatchingService() {
        requireAvailable();
        return matchingService;
    }

    public DonorService getDonorService() {
        requireAvailable();
        return donorService;
    }

    public DonorConnectionService getDonorConnectionService() {
        requireAvailable();
        return donorConnectionService;
    }

    public AsyncTaskRunner getTaskRunner() {
        return taskRunner;
    }

    public void shutdown() {
        taskRunner.shutdown();
    }

    private void requireAvailable() {
        if (!databaseAvailable) {
            throw new IllegalStateException(
                    connectionErrorMessage != null
                            ? connectionErrorMessage
                            : "Database connection is not available."
            );
        }
    }
}
