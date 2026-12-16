package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.enums.DonorResponseStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.domain.model.Donor;
import com.bloodbridge.domain.model.DonorMatchResult;
import com.bloodbridge.domain.model.DonorMatchResult.MatchedDonorCandidate;
import com.bloodbridge.domain.model.DonorResponse;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration.EligibilityDecision;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.HospitalDonorResponseView;
import com.bloodbridge.infrastructure.repository.BloodRequestRepository;
import com.bloodbridge.infrastructure.repository.DonationHistoryRepository;
import com.bloodbridge.infrastructure.repository.DonorRepository;
import com.bloodbridge.infrastructure.repository.DonorResponseRepository;
import com.bloodbridge.infrastructure.repository.HospitalRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Application service coordinating smart donor matching, donor volunteer responses,
 * consent-gated hospital coordination, and confirmed donation history recording.
 */
public class DonorConnectionService {

    private static final Set<String> AUTHORIZED_HOSPITAL_ROLES = Set.of(
            "COORDINATOR",
            "HOSPITAL STAFF",
            "HOSPITAL_STAFF",
            "BLOOD BANK OPERATOR",
            "BLOOD_BANK_OPERATOR",
            "SYSTEM_ADMIN"
    );

    private final DonorRepository donorRepository;
    private final DonorResponseRepository donorResponseRepository;
    private final DonationHistoryRepository donationHistoryRepository;
    private final BloodRequestRepository bloodRequestRepository;
    private final HospitalRepository hospitalRepository;
    private final EligibilityRuleConfiguration eligibilityConfig;
    private final Clock clock;

    public DonorConnectionService(
            DonorRepository donorRepository,
            DonorResponseRepository donorResponseRepository,
            DonationHistoryRepository donationHistoryRepository,
            BloodRequestRepository bloodRequestRepository,
            HospitalRepository hospitalRepository
    ) {
        this(
                donorRepository,
                donorResponseRepository,
                donationHistoryRepository,
                bloodRequestRepository,
                hospitalRepository,
                EligibilityRuleConfiguration.unconfigured(),
                Clock.systemDefaultZone()
        );
    }

    public DonorConnectionService(
            DonorRepository donorRepository,
            DonorResponseRepository donorResponseRepository,
            DonationHistoryRepository donationHistoryRepository,
            BloodRequestRepository bloodRequestRepository,
            HospitalRepository hospitalRepository,
            EligibilityRuleConfiguration eligibilityConfig,
            Clock clock
    ) {
        this.donorRepository = Objects.requireNonNull(donorRepository, "DonorRepository must not be null");
        this.donorResponseRepository = Objects.requireNonNull(
                donorResponseRepository, "DonorResponseRepository must not be null");
        this.donationHistoryRepository = Objects.requireNonNull(
                donationHistoryRepository, "DonationHistoryRepository must not be null");
        this.bloodRequestRepository = Objects.requireNonNull(
                bloodRequestRepository, "BloodRequestRepository must not be null");
        this.hospitalRepository = Objects.requireNonNull(
                hospitalRepository, "HospitalRepository must not be null");
        this.eligibilityConfig = Objects.requireNonNull(
                eligibilityConfig, "EligibilityRuleConfiguration must not be null");
        this.clock = Objects.requireNonNull(clock, "Clock must not be null");
    }

    /**
     * Finds potential matching donors for a verified active blood request using exact blood group,
     * availability, and location ranking. Requires a clinically validated eligibility configuration;
     * treats all matches as potential donors requiring professional clinical screening.
     */
    public DonorMatchResult findPotentialDonorsForRequest(long requestId) {
        if (requestId <= 0) {
            throw new ValidationException("Request ID must be positive.");
        }
        BloodRequest request = bloodRequestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Blood request not found with id=" + requestId));

        String requestCity = resolveRequestCity(request);
        if (!request.isPubliclyVisibleToDonors()) {
            return new DonorMatchResult(
                    request.getRequestCode(),
                    request.getBloodGroup(),
                    request.getComponent(),
                    requestCity,
                    List.of(),
                    false,
                    "Request " + request.getRequestCode() + " is not verified and active (status="
                            + request.getStatus() + ", verification=" + request.getVerificationStatus() + "). "
                            + DonorMatchResult.SCREENING_DISCLAIMER
            );
        }

        EligibilityDecision decision = eligibilityConfig.evaluate(request.getBloodGroup(), request.getComponent());
        if (!decision.allowed()) {
            return new DonorMatchResult(
                    request.getRequestCode(),
                    request.getBloodGroup(),
                    request.getComponent(),
                    requestCity,
                    List.of(),
                    false,
                    decision.message() + " " + DonorMatchResult.SCREENING_DISCLAIMER
            );
        }

        List<Donor> candidates = donorRepository.findAvailableByBloodGroup(request.getBloodGroup());
        List<MatchedDonorCandidate> matched = new ArrayList<>();
        for (Donor donor : candidates) {
            if (donor.getAvailabilityStatus() != DonorAvailabilityStatus.AVAILABLE) {
                continue;
            }
            boolean sameCity = requestCity != null
                    && donor.getCity() != null
                    && requestCity.equalsIgnoreCase(donor.getCity());
            matched.add(new MatchedDonorCandidate(
                    donor.getId(),
                    donor.getDonorCode(),
                    donor.getFullName(),
                    donor.getBloodGroup(),
                    donor.getCity(),
                    sameCity,
                    donor.getAvailabilityStatus(),
                    donor.getLastDonationDate()
            ));
        }

        matched.sort(Comparator
                .comparing(MatchedDonorCandidate::sameCityMatch).reversed()
                .thenComparing(
                        MatchedDonorCandidate::lastDonationDate,
                        Comparator.nullsFirst(Comparator.naturalOrder())
                )
                .thenComparing(MatchedDonorCandidate::donorName));

        return new DonorMatchResult(
                request.getRequestCode(),
                request.getBloodGroup(),
                request.getComponent(),
                requestCity,
                matched,
                true,
                decision.message() + " " + DonorMatchResult.SCREENING_DISCLAIMER
        );
    }

    /**
     * Submits a donor's volunteer response ("I'm willing to donate") for a verified active request.
     * Prevents duplicate active responses from the same donor for the same request.
     */
    public DonorResponse volunteerToDonate(
            long donorId,
            long requestId,
            boolean shareContactConsent,
            String message
    ) {
        Donor donor = donorRepository.findById(donorId)
                .orElseThrow(() -> new EntityNotFoundException("Donor not found with id=" + donorId));
        if (donor.getAvailabilityStatus() != DonorAvailabilityStatus.AVAILABLE) {
            throw new BusinessRuleException(
                    "Only donors marked AVAILABLE can volunteer for blood requests."
            );
        }

        BloodRequest request = bloodRequestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Blood request not found with id=" + requestId));
        if (!request.isPubliclyVisibleToDonors()) {
            throw new BusinessRuleException(
                    "Cannot volunteer for request " + request.getRequestCode()
                            + ": request must be VERIFIED and active."
            );
        }

        if (donorResponseRepository.findActiveByDonorAndRequest(donorId, requestId).isPresent()) {
            throw new DuplicateEntityException(
                    "Donor " + donor.getDonorCode() + " already has an active volunteer response for request "
                            + request.getRequestCode() + "."
            );
        }

        DonorResponse response = new DonorResponse(
                generateCode("RESP"),
                donorId,
                requestId,
                shareContactConsent,
                message,
                LocalDateTime.now(clock)
        );
        response.validate();
        return donorResponseRepository.save(response);
    }

    public DonorResponse withdrawResponse(long responseId, long donorId) {
        DonorResponse response = getResponseById(responseId);
        if (!response.getDonorId().equals(donorId)) {
            throw new BusinessRuleException("A donor may only withdraw their own volunteer response.");
        }
        response.withdraw();
        return donorResponseRepository.update(response);
    }

    public List<DonorResponse> getResponsesByDonor(long donorId) {
        donorRepository.findById(donorId)
                .orElseThrow(() -> new EntityNotFoundException("Donor not found with id=" + donorId));
        return donorResponseRepository.findByDonorId(donorId);
    }

    public List<DonationHistoryRecord> getDonationHistoryByDonor(long donorId) {
        donorRepository.findById(donorId)
                .orElseThrow(() -> new EntityNotFoundException("Donor not found with id=" + donorId));
        return donationHistoryRepository.findByDonorId(donorId);
    }

    /**
     * Returns donor responses for a request with contact details revealed ONLY to authorized
     * hospital/coordinator viewers AND when the donor granted contact-sharing consent.
     */
    public List<HospitalDonorResponseView> getResponsesForRequest(long requestId, String viewerRole) {
        BloodRequest request = bloodRequestRepository.findById(requestId)
                .orElseThrow(() -> new EntityNotFoundException("Blood request not found with id=" + requestId));
        return toHospitalDonorResponseViews(
                donorResponseRepository.findByRequestId(requestId),
                Map.of(request.getId(), request),
                viewerRole
        );
    }

    /**
     * Returns all donor volunteer responses across all requests, applying the same role-based
     * and consent-based contact visibility rules.
     */
    public List<HospitalDonorResponseView> getAllResponses(String viewerRole) {
        Map<Long, BloodRequest> requestsById = new HashMap<>();
        for (BloodRequest r : bloodRequestRepository.findAll()) {
            requestsById.put(r.getId(), r);
        }
        return toHospitalDonorResponseViews(
                donorResponseRepository.findAll(),
                requestsById,
                viewerRole
        );
    }

    private List<HospitalDonorResponseView> toHospitalDonorResponseViews(
            List<DonorResponse> responses,
            Map<Long, BloodRequest> requestsById,
            String viewerRole
    ) {
        boolean authorizedViewer = viewerRole != null
                && AUTHORIZED_HOSPITAL_ROLES.contains(viewerRole.trim().toUpperCase());

        Map<Long, Donor> donorsById = new HashMap<>();
        for (Donor d : donorRepository.findAll()) {
            donorsById.put(d.getId(), d);
        }

        return responses.stream()
                .map(resp -> {
                    Donor donor = donorsById.get(resp.getDonorId());
                    BloodRequest req = requestsById.get(resp.getRequestId());
                    boolean contactShared = authorizedViewer
                            && donor != null
                            && donor.isConsentToShareContact()
                            && resp.isShareContactConsent();
                    String phone = contactShared ? donor.getContactNumber() : maskContact(authorizedViewer);
                    String email = contactShared ? donor.getEmail() : maskContact(authorizedViewer);

                    return new HospitalDonorResponseView(
                            resp.getId(),
                            resp.getResponseCode(),
                            resp.getRequestId(),
                            req != null ? req.getRequestCode() : "#" + resp.getRequestId(),
                            resp.getDonorId(),
                            donor != null ? donor.getDonorCode() : "-",
                            donor != null ? donor.getFullName() : "Donor #" + resp.getDonorId(),
                            donor != null ? donor.getBloodGroup()
                                    : (req != null ? req.getBloodGroup() : null),
                            donor != null ? donor.getCity() : "-",
                            donor != null ? donor.getAvailabilityStatus() : null,
                            resp.getStatus(),
                            contactShared,
                            phone,
                            email,
                            resp.getDonorMessage(),
                            resp.getHospitalNotes(),
                            resp.getReviewedBy(),
                            resp.getRespondedAt()
                    );
                })
                .toList();
    }

    public DonorResponse updateResponseByHospital(
            long responseId,
            DonorResponseStatus targetStatus,
            String reviewerName,
            String notes
    ) {
        DonorResponse response = getResponseById(responseId);
        response.updateByHospital(targetStatus, reviewerName, notes, LocalDateTime.now(clock));
        return donorResponseRepository.update(response);
    }

    /**
     * Records a completed donation ONLY after explicit hospital confirmation of an ACCEPTED response.
     * Updates response status, donation history, and donor last-donation date atomically.
     */
    public DonationHistoryRecord confirmCompletedDonation(
            long responseId,
            String confirmedBy,
            LocalDate donationDate,
            int unitsDonated,
            String outcomeNotes
    ) {
        DonorResponse response = getResponseById(responseId);
        BloodRequest request = bloodRequestRepository.findById(response.getRequestId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Blood request not found with id=" + response.getRequestId()));
        Donor donor = donorRepository.findById(response.getDonorId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Donor not found with id=" + response.getDonorId()));

        LocalDate effectiveDate = donationDate != null ? donationDate : LocalDate.now(clock);
        response.markCompleted(confirmedBy, outcomeNotes, LocalDateTime.now(clock));

        DonationHistoryRecord historyRecord = new DonationHistoryRecord(
                null,
                generateCode("DONHIST"),
                donor.getId(),
                request.getId(),
                response.getId(),
                request.getHospitalId(),
                donor.getBloodGroup(),
                request.getComponent(),
                effectiveDate,
                unitsDonated,
                confirmedBy,
                outcomeNotes,
                null
        );
        historyRecord.validate(LocalDate.now(clock));

        return donorResponseRepository.confirmCompletedDonationAtomically(response, historyRecord);
    }

    private DonorResponse getResponseById(long responseId) {
        if (responseId <= 0) {
            throw new ValidationException("Response ID must be positive.");
        }
        return donorResponseRepository.findById(responseId)
                .orElseThrow(() -> new EntityNotFoundException("Donor response not found with id=" + responseId));
    }

    private String resolveRequestCity(BloodRequest request) {
        if (request.getLocationCity() != null && !request.getLocationCity().isBlank()) {
            return request.getLocationCity();
        }
        return hospitalRepository.findById(request.getHospitalId())
                .map(Hospital::getCity)
                .orElse(null);
    }

    private static String maskContact(boolean authorizedViewer) {
        return authorizedViewer ? "[Restricted — Donor consent not granted]" : "[Authorized hospital staff only]";
    }

    private String generateCode(String prefix) {
        int year = Year.now(clock).getValue();
        return prefix + "-" + year + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
