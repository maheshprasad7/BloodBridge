package com.bloodbridge.application.service;

import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.InvalidStateTransitionException;
import com.bloodbridge.common.exception.ValidationException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.enums.DonorResponseStatus;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestSource;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.enums.RequestVerificationStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.domain.model.Donor;
import com.bloodbridge.domain.model.DonorMatchResult;
import com.bloodbridge.domain.model.DonorPublicRequestView;
import com.bloodbridge.domain.model.DonorResponse;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration;
import com.bloodbridge.domain.model.EligibilityRuleConfiguration.EligibilityRule;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.domain.model.HospitalDonorResponseView;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DonorConnectionServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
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

    private Hospital springfieldHospital;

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

        EligibilityRuleConfiguration validatedConfig = EligibilityRuleConfiguration.withValidatedRules(List.of(
                new EligibilityRule(
                        BloodGroup.O_POSITIVE,
                        BloodComponent.PACKED_RED_CELLS,
                        true,
                        "TEST-VALIDATED-EXACT-MATCH-v1"
                )
        ));

        connectionService = new DonorConnectionService(
                donorRepository,
                responseRepository,
                historyRepository,
                requestRepository,
                hospitalRepository,
                validatedConfig,
                FIXED_CLOCK
        );

        springfieldHospital = hospitalService.registerHospital(new Hospital(
                "HOSP-SP-1", "Springfield General", HospitalType.HOSPITAL,
                "10 Health Ave", "Springfield", "DemoState", "10001",
                "+1-555-0101", "sp@bloodbridge.test"
        ));
    }

    @Test
    void registersUpdatesDonorAndEnforcesValidation() {
        Donor saved = donorService.registerDonor(new Donor(
                null, "Asha Rao", BloodGroup.O_POSITIVE,
                "Springfield", "DemoState", "10001",
                "+1-555-0201", "asha@donor.test",
                DonorAvailabilityStatus.AVAILABLE, true, "Weekend mornings"
        ));

        assertNotNull(saved.getId());
        assertTrue(saved.getDonorCode().startsWith("DON-2026-"));

        assertThrows(DuplicateEntityException.class, () -> donorService.registerDonor(new Donor(
                null, "Duplicate Email", BloodGroup.A_POSITIVE,
                "Springfield", "DemoState", "10001",
                "+1-555-0202", "ASHA@donor.test",
                DonorAvailabilityStatus.AVAILABLE, true, null
        )));

        assertThrows(ValidationException.class, () -> donorService.registerDonor(new Donor(
                null, "Bad Phone", BloodGroup.A_POSITIVE,
                "Springfield", "DemoState", "10001",
                "123", "badphone@donor.test",
                DonorAvailabilityStatus.AVAILABLE, true, null
        )));

        Donor updated = donorService.updateDonorProfile(
                saved.getId(), "Asha K. Rao", BloodGroup.O_POSITIVE,
                "Riverdale", "DemoState", "10045",
                "+1-555-0299", "asha@donor.test",
                DonorAvailabilityStatus.TEMPORARILY_UNAVAILABLE, false, "Travelling"
        );
        assertEquals("Riverdale", updated.getCity());
        assertEquals(DonorAvailabilityStatus.TEMPORARILY_UNAVAILABLE, updated.getAvailabilityStatus());
        assertFalse(updated.isConsentToShareContact());
    }

    @Test
    void familyRequestsRequireVerificationBeforePublicDonorDashboard() {
        BloodRequest familyReq = requestService.createFamilyRequest(BloodRequest.familyRequest(
                springfieldHospital.getId(),
                "Springfield",
                "Rahul Sharma",
                "+1-555-0888",
                BloodGroup.O_POSITIVE,
                BloodComponent.PACKED_RED_CELLS,
                2,
                RequestPriority.URGENT,
                "Scheduled surgery",
                null
        ));

        assertEquals(RequestSource.PATIENT_FAMILY, familyReq.getRequestSource());
        assertEquals(RequestVerificationStatus.PENDING_VERIFICATION, familyReq.getVerificationStatus());
        assertTrue(requestService.getPublicVerifiedActiveRequests(null, null, null, null).isEmpty());

        BloodRequest verified = requestService.verifyRequest(
                familyReq.getId(), "coordinator-1", "Confirmed with ward"
        );
        assertEquals(RequestVerificationStatus.VERIFIED, verified.getVerificationStatus());

        List<DonorPublicRequestView> publicList =
                requestService.getPublicVerifiedActiveRequests(
                        BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS, "springfield", null);
        assertEquals(1, publicList.size());
        assertEquals(verified.getRequestCode(), publicList.get(0).requestCode());
    }

    @Test
    void smartDonorMatchingPrioritizesLocationAndBlocksUnconfiguredEligibility() {
        Donor outOfCity = donorService.registerDonor(new Donor(
                null, "Remote Donor", BloodGroup.O_POSITIVE,
                "Riverdale", "DemoState", "10045",
                "+1-555-0301", "remote@donor.test",
                DonorAvailabilityStatus.AVAILABLE, true, null
        ));
        Donor localDonor = donorService.registerDonor(new Donor(
                null, "Local Donor", BloodGroup.O_POSITIVE,
                "Springfield", "DemoState", "10001",
                "+1-555-0302", "local@donor.test",
                DonorAvailabilityStatus.AVAILABLE, true, null
        ));
        donorService.registerDonor(new Donor(
                null, "Unavailable Donor", BloodGroup.O_POSITIVE,
                "Springfield", "DemoState", "10001",
                "+1-555-0303", "unavail@donor.test",
                DonorAvailabilityStatus.TEMPORARILY_UNAVAILABLE, true, null
        ));
        donorService.registerDonor(new Donor(
                null, "Different Group", BloodGroup.A_NEGATIVE,
                "Springfield", "DemoState", "10001",
                "+1-555-0304", "diff@donor.test",
                DonorAvailabilityStatus.AVAILABLE, true, null
        ));

        BloodRequest oPosReq = requestService.createRequest(new BloodRequest(
                springfieldHospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                2, RequestPriority.URGENT, "Ward need", null
        ));

        DonorMatchResult matchResult = connectionService.findPotentialDonorsForRequest(oPosReq.getId());
        assertTrue(matchResult.isEligibilityConfigured());
        assertEquals(2, matchResult.getPotentialDonorsFound());
        assertEquals(localDonor.getDonorCode(), matchResult.getPotentialDonors().get(0).donorCode());
        assertTrue(matchResult.getPotentialDonors().get(0).sameCityMatch());
        assertEquals(outOfCity.getDonorCode(), matchResult.getPotentialDonors().get(1).donorCode());
        assertTrue(matchResult.getEligibilityMessage().contains("qualified clinical staff"));

        // Unconfigured component/group must return 0 matches and never invent compatibility rules.
        BloodRequest unconfiguredReq = requestService.createRequest(new BloodRequest(
                springfieldHospital.getId(), BloodGroup.A_NEGATIVE, BloodComponent.PLATELETS,
                1, RequestPriority.NORMAL, "Platelets", null
        ));
        DonorMatchResult blocked = connectionService.findPotentialDonorsForRequest(unconfiguredReq.getId());
        assertFalse(blocked.isEligibilityConfigured());
        assertEquals(0, blocked.getPotentialDonorsFound());
    }

    @Test
    void enforcesVolunteerDuplicatePreventionConsentMaskingWithdrawalAndConfirmedHistory() {
        Donor consentingDonor = donorService.registerDonor(new Donor(
                null, "Consenting Donor", BloodGroup.O_POSITIVE,
                "Springfield", "DemoState", "10001",
                "+1-555-0401", "consent@donor.test",
                DonorAvailabilityStatus.AVAILABLE, true, null
        ));
        Donor privateDonor = donorService.registerDonor(new Donor(
                null, "Private Donor", BloodGroup.O_POSITIVE,
                "Springfield", "DemoState", "10001",
                "+1-555-0402", "private@donor.test",
                DonorAvailabilityStatus.AVAILABLE, false, null
        ));

        BloodRequest req = requestService.createRequest(new BloodRequest(
                springfieldHospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                2, RequestPriority.EMERGENCY, "Trauma", null
        ));

        DonorResponse r1 = connectionService.volunteerToDonate(
                consentingDonor.getId(), req.getId(), true, "Available today");
        assertEquals(DonorResponseStatus.PENDING, r1.getStatus());

        // Duplicate active response by same donor for same request rejected.
        assertThrows(DuplicateEntityException.class, () ->
                connectionService.volunteerToDonate(consentingDonor.getId(), req.getId(), true, "Again"));

        // Volunteering does NOT create donation history.
        assertTrue(connectionService.getDonationHistoryByDonor(consentingDonor.getId()).isEmpty());

        // Cannot confirm donation before hospital accepts response.
        assertThrows(InvalidStateTransitionException.class, () ->
                connectionService.confirmCompletedDonation(
                        r1.getId(), "nurse-1", TODAY, 1, "Too early"));

        // Private donor volunteers without sharing contact.
        DonorResponse r2 = connectionService.volunteerToDonate(
                privateDonor.getId(), req.getId(), false, "Prefer hospital portal");

        // Hospital viewer sees consentingDonor's phone/email, but privateDonor's contact is masked.
        List<HospitalDonorResponseView> hospitalViews =
                connectionService.getResponsesForRequest(req.getId(), "Hospital Staff");
        assertEquals(2, hospitalViews.size());
        assertTrue(hospitalViews.get(0).contactShared());
        assertEquals("+1-555-0401", hospitalViews.get(0).contactPhone());
        assertFalse(hospitalViews.get(1).contactShared());
        assertTrue(hospitalViews.get(1).contactPhone().contains("consent not granted"));

        // Non-hospital ("Donor") viewer never sees donor contact details even if consent is true.
        List<HospitalDonorResponseView> donorRoleViews =
                connectionService.getResponsesForRequest(req.getId(), "Donor");
        assertFalse(donorRoleViews.get(0).contactShared());
        assertTrue(donorRoleViews.get(0).contactPhone().contains("Authorized hospital staff only"));

        // Donor can withdraw their own response, and after withdrawal can re-volunteer if needed.
        DonorResponse withdrawn = connectionService.withdrawResponse(r2.getId(), privateDonor.getId());
        assertEquals(DonorResponseStatus.WITHDRAWN, withdrawn.getStatus());

        // Hospital reviews and accepts consentingDonor, then confirms completed donation.
        connectionService.updateResponseByHospital(
                r1.getId(), DonorResponseStatus.CONTACTED, "coord-1", "Called donor");
        connectionService.updateResponseByHospital(
                r1.getId(), DonorResponseStatus.ACCEPTED, "coord-1", "Scheduled");

        DonationHistoryRecord completed = connectionService.confirmCompletedDonation(
                r1.getId(), "dr-patel", TODAY, 1, "Successful donation");
        assertNotNull(completed.getId());
        assertEquals(1, connectionService.getDonationHistoryByDonor(consentingDonor.getId()).size());
        assertEquals(TODAY, donorService.getDonorById(consentingDonor.getId()).getLastDonationDate());
        assertEquals(DonorResponseStatus.COMPLETED,
                connectionService.getResponsesByDonor(consentingDonor.getId()).get(0).getStatus());

        // Cannot withdraw after completion.
        assertThrows(InvalidStateTransitionException.class, () ->
                connectionService.withdrawResponse(r1.getId(), consentingDonor.getId()));
    }

    @Test
    void getAllResponsesShowsVolunteerOffersAcrossMultipleRequestsWithoutLimit() {
        Donor donor = donorService.registerDonor(new Donor(
                null, "Multi Donor", BloodGroup.O_POSITIVE, "Springfield", "IL", "62701",
                "+1-555-0601", "multi@example.com", DonorAvailabilityStatus.AVAILABLE, true, null));

        BloodRequest req1 = requestService.createRequest(new BloodRequest(
                springfieldHospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                2, RequestPriority.URGENT, "Request 1", TODAY.plusDays(1).atTime(10, 0)));
        BloodRequest req2 = requestService.createRequest(new BloodRequest(
                springfieldHospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.WHOLE_BLOOD,
                2, RequestPriority.NORMAL, "Request 2", TODAY.plusDays(2).atTime(10, 0)));
        BloodRequest req3 = requestService.createRequest(new BloodRequest(
                springfieldHospital.getId(), BloodGroup.O_POSITIVE, BloodComponent.PLATELETS,
                1, RequestPriority.EMERGENCY, "Request 3", TODAY.plusDays(1).atTime(18, 0)));

        connectionService.volunteerToDonate(donor.getId(), req1.getId(), true, "Offer 1");
        connectionService.volunteerToDonate(donor.getId(), req2.getId(), true, "Offer 2");
        connectionService.volunteerToDonate(donor.getId(), req3.getId(), true, "Offer 3");

        List<HospitalDonorResponseView> all = connectionService.getAllResponses("Coordinator");
        assertEquals(3, all.size());
        assertTrue(all.stream().anyMatch(v -> v.requestCode().equals(req1.getRequestCode())));
        assertTrue(all.stream().anyMatch(v -> v.requestCode().equals(req2.getRequestCode())));
        assertTrue(all.stream().anyMatch(v -> v.requestCode().equals(req3.getRequestCode())));
    }
}
