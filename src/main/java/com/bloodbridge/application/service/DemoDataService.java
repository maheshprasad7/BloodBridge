package com.bloodbridge.application.service;

import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.Donor;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.infrastructure.repository.BloodRequestRepository;
import com.bloodbridge.infrastructure.repository.DonorRepository;
import com.bloodbridge.infrastructure.repository.DonorResponseRepository;
import com.bloodbridge.infrastructure.repository.HospitalRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Repeatable academic demonstration data loader using standard services and repositories.
 * Uses real hospital branch names in Mysuru and Bengaluru with non-real placeholder contacts
 * (no official phone numbers, emails, or affiliations) and fictional Indian donor profiles.
 * Never overwrites non-demo records and never creates clinical compatibility rules.
 */
public class DemoDataService {

    private final HospitalRepository hospitalRepository;
    private final HospitalService hospitalService;
    private final DonorRepository donorRepository;
    private final DonorService donorService;
    private final BloodRequestRepository bloodRequestRepository;
    private final BloodRequestService bloodRequestService;
    private final DonorResponseRepository donorResponseRepository;
    private final DonorConnectionService donorConnectionService;
    private final Clock clock;

    public DemoDataService(
            HospitalRepository hospitalRepository,
            HospitalService hospitalService,
            DonorRepository donorRepository,
            DonorService donorService,
            BloodRequestRepository bloodRequestRepository,
            BloodRequestService bloodRequestService,
            DonorResponseRepository donorResponseRepository,
            DonorConnectionService donorConnectionService,
            Clock clock
    ) {
        this.hospitalRepository = Objects.requireNonNull(hospitalRepository);
        this.hospitalService = Objects.requireNonNull(hospitalService);
        this.donorRepository = Objects.requireNonNull(donorRepository);
        this.donorService = Objects.requireNonNull(donorService);
        this.bloodRequestRepository = Objects.requireNonNull(bloodRequestRepository);
        this.bloodRequestService = Objects.requireNonNull(bloodRequestService);
        this.donorResponseRepository = Objects.requireNonNull(donorResponseRepository);
        this.donorConnectionService = Objects.requireNonNull(donorConnectionService);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Ensures the 12 Mysuru & Bengaluru academic demo hospitals, 8 fictional Indian donors,
     * 5 demo blood requests (including family verification examples), and 1 sample volunteer
     * response exist without duplicating or modifying non-demo user data.
     */
    public DemoLoadResult loadDemoData() {
        int hospitalsCreated = 0;
        int donorsCreated = 0;
        int requestsCreated = 0;
        int responsesCreated = 0;

        // 6 Mysuru hospitals
        CreatedHospital apolloMysuru = ensureHospital(
                "HOSP-DEMO-001", "Apollo BGS Hospitals — Kuvempunagar", HospitalType.HOSPITAL,
                "Adichunchanagiri Road, Kuvempunagar", "Mysuru", "Karnataka", "570023",
                "+91-000-0000001", "demo-mys-01@placeholder.bloodbridge.invalid"
        );
        if (apolloMysuru.wasCreated()) hospitalsCreated++;

        CreatedHospital jssMysuru = ensureHospital(
                "BBANK-DEMO-001", "JSS Hospital — M.G. Road", HospitalType.HOSPITAL,
                "Mahatma Gandhi Road (M.G. Road), Agrahara", "Mysuru", "Karnataka", "570004",
                "+91-000-0000002", "demo-mys-02@placeholder.bloodbridge.invalid"
        );
        if (jssMysuru.wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-MYS-DEMO-03", "Narayana Multispeciality Hospital — Devanur", HospitalType.HOSPITAL,
                "CA Site No. 1, R.S. Naidu Nagar, Devanur", "Mysuru", "Karnataka", "570019",
                "+91-000-0000003", "demo-mys-03@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-MYS-DEMO-04", "Manipal Hospital Mysore — Bannimantap", HospitalType.HOSPITAL,
                "Bangalore-Mysore Ring Road Junction, Bannimantap", "Mysuru", "Karnataka", "570015",
                "+91-000-0000004", "demo-mys-04@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-MYS-DEMO-05", "K.R. Hospital — Irwin Road", HospitalType.HOSPITAL,
                "Irwin Road, Lashkar Mohalla", "Mysuru", "Karnataka", "570001",
                "+91-000-0000005", "demo-mys-05@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-MYS-DEMO-06", "Sigma Hospital — Saraswathipuram", HospitalType.HOSPITAL,
                "9th Main Road, Saraswathipuram", "Mysuru", "Karnataka", "570009",
                "+91-000-0000006", "demo-mys-06@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        // 6 Bengaluru hospitals
        CreatedHospital manipalBlr = ensureHospital(
                "TRAUMA-DEMO-001", "Manipal Hospitals — Old Airport Road", HospitalType.HOSPITAL,
                "98, HAL Old Airport Road", "Bengaluru", "Karnataka", "560017",
                "+91-000-0000007", "demo-blr-01@placeholder.bloodbridge.invalid"
        );
        if (manipalBlr.wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-BLR-DEMO-02", "Aster CMI Hospital — Hebbal", HospitalType.HOSPITAL,
                "43/2, New Airport Road, NH-7, Hebbal", "Bengaluru", "Karnataka", "560092",
                "+91-000-0000008", "demo-blr-02@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-BLR-DEMO-03", "Fortis Hospital — Bannerghatta Road", HospitalType.HOSPITAL,
                "154/9, Bannerghatta Road", "Bengaluru", "Karnataka", "560076",
                "+91-000-0000009", "demo-blr-03@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-BLR-DEMO-04", "Bangalore Baptist Hospital — Hebbal", HospitalType.HOSPITAL,
                "Bellary Road, Hebbal", "Bengaluru", "Karnataka", "560024",
                "+91-000-0000010", "demo-blr-04@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-BLR-DEMO-05", "Victoria Hospital — City Market area", HospitalType.HOSPITAL,
                "Fort Road, City Market Area", "Bengaluru", "Karnataka", "560002",
                "+91-000-0000011", "demo-blr-05@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        if (ensureHospital(
                "HOSP-BLR-DEMO-06", "St. John's Medical College Hospital — Sarjapur Road", HospitalType.HOSPITAL,
                "Sarjapur Road, John Nagar, Koramangala", "Bengaluru", "Karnataka", "560034",
                "+91-000-0000012", "demo-blr-06@placeholder.bloodbridge.invalid"
        ).wasCreated()) hospitalsCreated++;

        // 8 Fictional Indian Demo Donors
        if (ensureDonor(new Donor(
                "DON-DEMO-0001", "Aarav Sharma", BloodGroup.O_POSITIVE,
                "Mysuru", "Karnataka", "570023", "+91-90000-00101",
                "aarav.sharma@demo.bloodbridge.invalid",
                DonorAvailabilityStatus.AVAILABLE, true,
                "[ACADEMIC DEMO] Fictional donor profile — Mysuru O+"
        )).created()) donorsCreated++;

        EnsureResult<Donor> d2 = ensureDonor(new Donor(
                "DON-DEMO-0002", "Ananya Rao", BloodGroup.A_POSITIVE,
                "Bengaluru", "Karnataka", "560017", "+91-90000-00102",
                "ananya.rao@demo.bloodbridge.invalid",
                DonorAvailabilityStatus.AVAILABLE, true,
                "[ACADEMIC DEMO] Fictional donor profile — Bengaluru A+"
        ));
        if (d2.created()) donorsCreated++;

        if (ensureDonor(new Donor(
                "DON-DEMO-0003", "Rohan Kumar", BloodGroup.O_NEGATIVE,
                "Mysuru", "Karnataka", "570004", "+91-90000-00103",
                "rohan.kumar@demo.bloodbridge.invalid",
                DonorAvailabilityStatus.AVAILABLE, false,
                "[ACADEMIC DEMO] Fictional donor — contact sharing disabled for privacy demo"
        )).created()) donorsCreated++;

        if (ensureDonor(new Donor(
                "DON-DEMO-0004", "Priya Nair", BloodGroup.B_POSITIVE,
                "Bengaluru", "Karnataka", "560092", "+91-90000-00104",
                "priya.nair@demo.bloodbridge.invalid",
                DonorAvailabilityStatus.TEMPORARILY_UNAVAILABLE, true,
                "[ACADEMIC DEMO] Fictional donor — currently unavailable"
        )).created()) donorsCreated++;

        if (ensureDonor(new Donor(
                "DON-DEMO-0005", "Aditya Shetty", BloodGroup.AB_POSITIVE,
                "Bengaluru", "Karnataka", "560076", "+91-90000-00105",
                "aditya.shetty@demo.bloodbridge.invalid",
                DonorAvailabilityStatus.AVAILABLE, true,
                "[ACADEMIC DEMO] Fictional donor profile — Bengaluru AB+"
        )).created()) donorsCreated++;

        if (ensureDonor(new Donor(
                "DON-DEMO-0006", "Sneha Gowda", BloodGroup.A_NEGATIVE,
                "Mysuru", "Karnataka", "570015", "+91-90000-00106",
                "sneha.gowda@demo.bloodbridge.invalid",
                DonorAvailabilityStatus.AVAILABLE, true,
                "[ACADEMIC DEMO] Fictional donor profile — Mysuru A-"
        )).created()) donorsCreated++;

        if (ensureDonor(new Donor(
                "DON-DEMO-0007", "Rahul Hegde", BloodGroup.B_NEGATIVE,
                "Bengaluru", "Karnataka", "560024", "+91-90000-00107",
                "rahul.hegde@demo.bloodbridge.invalid",
                DonorAvailabilityStatus.AVAILABLE, true,
                "[ACADEMIC DEMO] Fictional donor profile — Bengaluru B-"
        )).created()) donorsCreated++;

        if (ensureDonor(new Donor(
                "DON-DEMO-0008", "Kavya Prasad", BloodGroup.O_POSITIVE,
                "Mysuru", "Karnataka", "570009", "+91-90000-00108",
                "kavya.prasad@demo.bloodbridge.invalid",
                DonorAvailabilityStatus.AVAILABLE, true,
                "[ACADEMIC DEMO] Fictional donor profile — Mysuru O+"
        )).created()) donorsCreated++;

        LocalDateTime now = LocalDateTime.now(clock);
        if (ensureHospitalRequest(
                "REQ-DEMO-0001", apolloMysuru.entity(), BloodGroup.O_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                3, 1, RequestPriority.URGENT, RequestStatus.PARTIALLY_FULFILLED,
                "[ACADEMIC DEMO] Synthetic partial-fulfillment request (not an actual hospital order)",
                now.plusHours(6))) {
            requestsCreated++;
        }

        EnsureResult<BloodRequest> req2 = ensureHospitalRequestEntity(
                "REQ-DEMO-0002", manipalBlr.entity(), BloodGroup.A_POSITIVE, BloodComponent.PACKED_RED_CELLS,
                2, 0, RequestPriority.EMERGENCY, RequestStatus.PENDING,
                "[ACADEMIC DEMO] Synthetic pending critical request (not an actual hospital order)",
                now.plusHours(2)
        );
        if (req2.created()) requestsCreated++;

        if (ensureHospitalRequest(
                "REQ-DEMO-0004", apolloMysuru.entity(), BloodGroup.O_NEGATIVE, BloodComponent.PACKED_RED_CELLS,
                2, 0, RequestPriority.URGENT, RequestStatus.PENDING,
                "[ACADEMIC DEMO] Synthetic O- surgical reserve request (not an actual hospital order)",
                now.plusHours(12))) {
            requestsCreated++;
        }

        if (ensureFamilyRequest(
                "REQ-DEMO-FAM-01", manipalBlr.entity(), "Bengaluru",
                "Meera Kulkarni [ACADEMIC DEMO Family]", "+91-90000-00701",
                BloodGroup.A_POSITIVE, BloodComponent.WHOLE_BLOOD,
                2, RequestPriority.EMERGENCY,
                "[ACADEMIC DEMO] Fictional family request awaiting hospital verification",
                now.plusHours(8))) {
            requestsCreated++;
        }

        if (ensureFamilyRequest(
                "REQ-DEMO-FAM-02", jssMysuru.entity(), "Mysuru",
                "Suresh Bhat [ACADEMIC DEMO Family]", "+91-90000-00702",
                BloodGroup.O_POSITIVE, BloodComponent.WHOLE_BLOOD,
                2, RequestPriority.URGENT,
                "[ACADEMIC DEMO] Fictional Mysuru family request awaiting hospital verification",
                now.plusHours(10))) {
            requestsCreated++;
        }

        if (d2.entity().getAvailabilityStatus() == DonorAvailabilityStatus.AVAILABLE
                && req2.entity().isPubliclyVisibleToDonors()
                && donorResponseRepository.findByRequestId(req2.entity().getId()).stream()
                        .noneMatch(r -> r.getDonorId().equals(d2.entity().getId()))) {
            donorConnectionService.volunteerToDonate(
                    d2.entity().getId(),
                    req2.entity().getId(),
                    true,
                    "[ACADEMIC DEMO] Fictional volunteer offer — available in Bengaluru for screening"
            );
            responsesCreated++;
        }

        return new DemoLoadResult(hospitalsCreated, donorsCreated, requestsCreated, responsesCreated);
    }

    private CreatedHospital ensureHospital(
            String code, String name, HospitalType type, String address,
            String city, String state, String postal, String phone, String email
    ) {
        Optional<Hospital> byCode = hospitalRepository.findByCode(code);
        if (byCode.isPresent()) {
            Hospital existing = byCode.get();
            if (!existing.isActive()) {
                existing = hospitalService.activateHospital(existing.getId());
            }
            return new CreatedHospital(existing, false);
        }
        Optional<Hospital> byEmail = hospitalRepository.findByEmail(email);
        if (byEmail.isPresent()) {
            return new CreatedHospital(byEmail.get(), false);
        }
        Hospital saved = hospitalService.registerHospital(
                new Hospital(code, name, type, address, city, state, postal, phone, email));
        return new CreatedHospital(saved, true);
    }

    private EnsureResult<Donor> ensureDonor(Donor draft) {
        Optional<Donor> byCode = donorRepository.findByCode(draft.getDonorCode());
        if (byCode.isPresent()) {
            return new EnsureResult<>(byCode.get(), false);
        }
        Optional<Donor> byEmail = donorRepository.findByEmail(draft.getEmail());
        if (byEmail.isPresent()) {
            return new EnsureResult<>(byEmail.get(), false);
        }
        return new EnsureResult<>(donorService.registerDonor(draft), true);
    }

    private boolean ensureHospitalRequest(
            String code, Hospital hospital, BloodGroup group, BloodComponent comp,
            int requested, int fulfilled, RequestPriority priority, RequestStatus status,
            String reason, LocalDateTime requiredBy
    ) {
        return ensureHospitalRequestEntity(
                code, hospital, group, comp, requested, fulfilled, priority, status, reason, requiredBy
        ).created();
    }

    private EnsureResult<BloodRequest> ensureHospitalRequestEntity(
            String code, Hospital hospital, BloodGroup group, BloodComponent comp,
            int requested, int fulfilled, RequestPriority priority, RequestStatus status,
            String reason, LocalDateTime requiredBy
    ) {
        Optional<BloodRequest> existing = bloodRequestRepository.findByRequestCode(code);
        if (existing.isPresent()) {
            return new EnsureResult<>(existing.get(), false);
        }
        BloodRequest req = new BloodRequest(hospital.getId(), group, comp, requested, priority, reason, requiredBy);
        req.assignRequestCodeIfMissing(code);
        req.assignLocationCityIfMissing(hospital.getCity());
        BloodRequest saved = bloodRequestService.createRequest(req);
        if (fulfilled > 0 && status != RequestStatus.PENDING) {
            saved = bloodRequestService.updateFulfilledUnits(saved.getId(), fulfilled);
        }
        return new EnsureResult<>(saved, true);
    }

    private boolean ensureFamilyRequest(
            String code, Hospital hospital, String city, String submitterName, String submitterContact,
            BloodGroup group, BloodComponent comp, int requested, RequestPriority priority,
            String reason, LocalDateTime requiredBy
    ) {
        if (bloodRequestRepository.findByRequestCode(code).isPresent()) {
            return false;
        }
        BloodRequest familyReq = BloodRequest.familyRequest(
                hospital.getId(), city, submitterName, submitterContact,
                group, comp, requested, priority, reason, requiredBy
        );
        familyReq.assignRequestCodeIfMissing(code);
        bloodRequestService.createFamilyRequest(familyReq);
        return true;
    }

    private record CreatedHospital(Hospital entity, boolean wasCreated) {
    }

    private record EnsureResult<T>(T entity, boolean created) {
    }

    public record DemoLoadResult(
            int hospitalsCreated,
            int donorsCreated,
            int requestsCreated,
            int responsesCreated
    ) {
        public int totalCreated() {
            return hospitalsCreated + donorsCreated + requestsCreated + responsesCreated;
        }
    }
}
