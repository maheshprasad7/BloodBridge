package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestSource;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.enums.RequestVerificationStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.DonorPublicRequestView;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.RequestSearchCriteria;
import com.bloodbridge.infrastructure.repository.BloodRequestRepository;
import com.bloodbridge.infrastructure.repository.HospitalRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Application service managing hospital and verified patient-family blood requests,
 * lifecycle validation, search filtering, and pre-allocation fulfillment tracking.
 */
public class BloodRequestService {

    private final BloodRequestRepository bloodRequestRepository;
    private final HospitalRepository hospitalRepository;
    private final Clock clock;

    public BloodRequestService(
            BloodRequestRepository bloodRequestRepository,
            HospitalRepository hospitalRepository
    ) {
        this(bloodRequestRepository, hospitalRepository, Clock.systemDefaultZone());
    }

    public BloodRequestService(
            BloodRequestRepository bloodRequestRepository,
            HospitalRepository hospitalRepository,
            Clock clock
    ) {
        this.bloodRequestRepository = Objects.requireNonNull(
                bloodRequestRepository, "BloodRequestRepository must not be null");
        this.hospitalRepository = Objects.requireNonNull(
                hospitalRepository, "HospitalRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null");
    }

    /**
     * Validates and creates a new hospital-originated blood request.
     * Generates a readable code (e.g. {@code BR-2026-0001}) when none is provided.
     */
    public BloodRequest createRequest(BloodRequest request) {
        if (request == null) {
            throw new ValidationException("Blood request must not be null.");
        }
        request.validateForCreation();

        Hospital hospital = requireActiveHospital(request.getHospitalId());
        request.assignLocationCityIfMissing(hospital.getCity());

        return assignCodeAndSave(request);
    }

    /**
     * Submits a blood request on behalf of a patient's family, starting in
     * {@link RequestVerificationStatus#PENDING_VERIFICATION} until verified by an authorized hospital.
     */
    public BloodRequest createFamilyRequest(BloodRequest familyRequest) {
        if (familyRequest == null) {
            throw new ValidationException("Family blood request must not be null.");
        }
        if (familyRequest.getRequestSource() != RequestSource.PATIENT_FAMILY) {
            throw new ValidationException("Family request submission must have PATIENT_FAMILY source.");
        }
        familyRequest.validateForCreation();
        requireActiveHospital(familyRequest.getHospitalId());

        return assignCodeAndSave(familyRequest);
    }

    public BloodRequest verifyRequest(long requestId, String verifierName, String notes) {
        BloodRequest existing = getRequestById(requestId);
        existing.verify(verifierName, notes, LocalDateTime.now(clock));
        return bloodRequestRepository.update(existing);
    }

    public BloodRequest rejectRequestVerification(long requestId, String verifierName, String notes) {
        BloodRequest existing = getRequestById(requestId);
        existing.rejectVerification(verifierName, notes, LocalDateTime.now(clock));
        return bloodRequestRepository.update(existing);
    }

    /**
     * Returns privacy-safe public views of verified, active blood requests for the Donor Dashboard.
     */
    public List<DonorPublicRequestView> getPublicVerifiedActiveRequests(
            BloodGroup bloodGroup,
            BloodComponent component,
            String locationCity,
            RequestPriority priority
    ) {
        List<BloodRequest> publicRequests = bloodRequestRepository.findPublicVerifiedActive(
                bloodGroup, component, locationCity, priority
        );
        Map<Long, Hospital> hospitalMap = new HashMap<>();
        for (Hospital hospital : hospitalRepository.findAll()) {
            hospitalMap.put(hospital.getId(), hospital);
        }

        return publicRequests.stream()
                .map(req -> {
                    Hospital hospital = hospitalMap.get(req.getHospitalId());
                    String hospitalName = hospital != null ? hospital.getName() : "#" + req.getHospitalId();
                    String city = req.getLocationCity() != null
                            ? req.getLocationCity()
                            : (hospital != null ? hospital.getCity() : "-");
                    int remaining = Math.max(0, req.getRequestedUnits() - req.getFulfilledUnits());
                    return new DonorPublicRequestView(
                            req.getId(),
                            req.getRequestCode(),
                            req.getHospitalId(),
                            hospitalName,
                            city,
                            req.getBloodGroup(),
                            req.getComponent(),
                            req.getRequestedUnits(),
                            req.getFulfilledUnits(),
                            remaining,
                            req.getPriority(),
                            req.getStatus(),
                            req.getRequestSource(),
                            req.getRequiredBy(),
                            req.getReason()
                    );
                })
                .toList();
    }

    public BloodRequest getRequestById(long requestId) {
        if (requestId <= 0) {
            throw new ValidationException("Request ID must be a positive identifier.");
        }
        return bloodRequestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Blood request not found with id=" + requestId));
    }

    public BloodRequest getRequestByCode(String requestCode) {
        if (requestCode == null || requestCode.isBlank()) {
            throw new ValidationException("Request code must not be empty.");
        }
        return bloodRequestRepository.findByRequestCode(requestCode.trim())
                .orElseThrow(() -> new EntityNotFoundException("Blood request not found: " + requestCode));
    }

    public List<BloodRequest> getAllRequests() {
        return bloodRequestRepository.findAll();
    }

    public List<BloodRequest> getRequestsByHospital(long hospitalId) {
        if (hospitalId <= 0) {
            throw new ValidationException("Hospital ID must be positive.");
        }
        hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new EntityNotFoundException("Hospital not found with id=" + hospitalId));
        return bloodRequestRepository.findByHospital(hospitalId);
    }

    public List<BloodRequest> searchRequests(RequestSearchCriteria criteria) {
        RequestSearchCriteria effective = criteria != null ? criteria : RequestSearchCriteria.all();
        return bloodRequestRepository.search(effective);
    }

    public RequestStatus getRequestStatus(long requestId) {
        return getRequestById(requestId).getStatus();
    }

    /**
     * Updates mutable fields of a {@link RequestStatus#PENDING} request.
     */
    public BloodRequest updateRequest(BloodRequest updatedRequest) {
        if (updatedRequest == null || updatedRequest.getId() == null) {
            throw new ValidationException("Blood request and request ID are required for update.");
        }
        BloodRequest existing = getRequestById(updatedRequest.getId());
        existing.updateDetails(
                updatedRequest.getBloodGroup(),
                updatedRequest.getComponent(),
                updatedRequest.getRequestedUnits(),
                updatedRequest.getPriority(),
                updatedRequest.getReason(),
                updatedRequest.getRequiredBy()
        );
        return bloodRequestRepository.update(existing);
    }

    /**
     * Cancels a {@link RequestStatus#PENDING} request.
     */
    public BloodRequest cancelRequest(long requestId) {
        BloodRequest existing = getRequestById(requestId);
        existing.cancel();
        return bloodRequestRepository.update(existing);
    }

    /**
     * Simulated/manual fulfillment update used in Stage 3 testing and preparation for Stage 4.
     * Does NOT reserve or allocate physical blood units from inventory.
     */
    public BloodRequest updateFulfilledUnits(long requestId, int fulfilledUnits) {
        BloodRequest existing = getRequestById(requestId);
        existing.applyFulfilledUnits(fulfilledUnits);
        return bloodRequestRepository.updateFulfilledUnits(
                existing.getId(),
                existing.getFulfilledUnits(),
                existing.getStatus()
        );
    }

    private Hospital requireActiveHospital(long hospitalId) {
        Hospital hospital = hospitalRepository.findById(hospitalId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Cannot create blood request: hospital not found with id=" + hospitalId
                ));
        if (!hospital.isActive()) {
            throw new BusinessRuleException(
                    "Inactive hospital (id=" + hospital.getId() + ") cannot receive or create new blood requests."
            );
        }
        return hospital;
    }

    private BloodRequest assignCodeAndSave(BloodRequest request) {
        if (request.getRequestCode() != null) {
            if (bloodRequestRepository.findByRequestCode(request.getRequestCode()).isPresent()) {
                throw new DuplicateEntityException("Blood request code already exists: " + request.getRequestCode());
            }
        } else {
            request.assignRequestCodeIfMissing(generateNextRequestCode());
        }
        return bloodRequestRepository.save(request);
    }

    private String generateNextRequestCode() {
        int year = Year.now(clock).getValue();
        long sequence = bloodRequestRepository.countRequestsInYear(year) + 1;
        for (int attempt = 0; attempt < 1000; attempt++) {
            String candidate = String.format("BR-%d-%04d", year, sequence + attempt);
            if (bloodRequestRepository.findByRequestCode(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique blood request code for year " + year);
    }
}
