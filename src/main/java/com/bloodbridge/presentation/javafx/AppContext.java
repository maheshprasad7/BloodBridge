package com.bloodbridge.presentation.javafx;

import com.bloodbridge.application.service.BloodInventoryService;
import com.bloodbridge.application.service.BloodMatchingService;
import com.bloodbridge.application.service.BloodRequestService;
import com.bloodbridge.application.service.DemoDataService;
import com.bloodbridge.application.service.DonorConnectionService;
import com.bloodbridge.application.service.DonorService;
import com.bloodbridge.application.service.HospitalService;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration.EligibilityRule;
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
import java.util.ArrayList;
import java.util.List;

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
    private volatile DemoDataService demoDataService;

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
            // Academic non-clinical demo mode: permits exact blood-group/component label matching
            // ONLY (no cross-group assumptions) and displays mandatory unverified-demo warnings.
            EligibilityRuleConfiguration demoExactLabelConfig = buildNonClinicalDemoConfig();
            this.matchingService = new BloodMatchingService(
                    bloodRequestRepository,
                    bloodUnitRepository,
                    hospitalRepository,
                    allocationRepository,
                    demoExactLabelConfig,
                    Clock.systemDefaultZone()
            );
            this.donorService = new DonorService(donorRepository);
            this.donorConnectionService = new DonorConnectionService(
                    donorRepository,
                    donorResponseRepository,
                    donationHistoryRepository,
                    bloodRequestRepository,
                    hospitalRepository,
                    demoExactLabelConfig,
                    Clock.systemDefaultZone()
            );
            this.demoDataService = new DemoDataService(
                    hospitalRepository,
                    this.hospitalService,
                    donorRepository,
                    this.donorService,
                    bloodRequestRepository,
                    this.requestService,
                    donorResponseRepository,
                    this.donorConnectionService,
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
            this.demoDataService = null;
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

    public DemoDataService getDemoDataService() {
        requireAvailable();
        return demoDataService;
    }

    /**
     * Builds an explicitly non-clinical exact-label match configuration for UI demonstration.
     * Never infers cross-group compatibility; every match displays an unverified-demo warning.
     */
    private static EligibilityRuleConfiguration buildNonClinicalDemoConfig() {
        List<EligibilityRule> rules = new ArrayList<>();
        for (BloodGroup group : BloodGroup.values()) {
            for (BloodComponent component : BloodComponent.values()) {
                rules.add(new EligibilityRule(
                        group,
                        component,
                        false,
                        "UNVERIFIED-DEMO-EXACT-MATCH-ONLY"
                ));
            }
        }
        return EligibilityRuleConfiguration.unverifiedDemoConfiguration(rules, true);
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
