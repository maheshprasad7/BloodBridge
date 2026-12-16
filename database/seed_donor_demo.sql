-- =============================================================================
-- BloodBridge — Repeatable Academic Demo Seed Data (Mysuru & Bengaluru, Karnataka)
--
-- Ethical & Data Integrity Policy:
--   1. Hospital entries use real hospital branch names and addresses in Mysuru and
--      Bengaluru purely for academic demonstration; NO official participation or
--      affiliation is implied.
--   2. Hospital contact emails (.invalid) and zeroed phone numbers are non-real
--      academic placeholders; official phone numbers/emails are NOT fabricated.
--   3. All donors, requests, and volunteer responses are fictional [ACADEMIC DEMO]
--      records. Targeted updates modify ONLY -DEMO- rows and preserve all
--      non-demo records and workflow histories.
--   4. Does NOT create or enable unverified clinical compatibility rules.
-- =============================================================================

USE bloodbridge;

-- 1. Academic Demo Hospitals (6 Mysuru + 6 Bengaluru)
-- Updates existing -DEMO- hospital codes in place to preserve FKs on blood_units/blood_requests.
INSERT INTO hospitals (
    hospital_code, name, hospital_type, address,
    city, state_region, postal_code, latitude, longitude,
    contact_email, contact_phone, is_active
) VALUES
    -- Mysuru (6)
    ('HOSP-DEMO-001', 'Apollo BGS Hospitals — Kuvempunagar', 'HOSPITAL',
     'Adichunchanagiri Road, Kuvempunagar',
     'Mysuru', 'Karnataka', '570023', 12.295800, 76.639400,
     'demo-mys-01@placeholder.bloodbridge.invalid', '+91-000-0000001', TRUE),
    ('BBANK-DEMO-001', 'JSS Hospital — M.G. Road', 'HOSPITAL',
     'Mahatma Gandhi Road (M.G. Road), Agrahara',
     'Mysuru', 'Karnataka', '570004', 12.297400, 76.654000,
     'demo-mys-02@placeholder.bloodbridge.invalid', '+91-000-0000002', TRUE),
    ('HOSP-MYS-DEMO-03', 'Narayana Multispeciality Hospital — Devanur', 'HOSPITAL',
     'CA Site No. 1, R.S. Naidu Nagar, Devanur',
     'Mysuru', 'Karnataka', '570019', 12.337200, 76.678800,
     'demo-mys-03@placeholder.bloodbridge.invalid', '+91-000-0000003', TRUE),
    ('HOSP-MYS-DEMO-04', 'Manipal Hospital Mysore — Bannimantap', 'HOSPITAL',
     'Bangalore-Mysore Ring Road Junction, Bannimantap',
     'Mysuru', 'Karnataka', '570015', 12.334000, 76.662500,
     'demo-mys-04@placeholder.bloodbridge.invalid', '+91-000-0000004', TRUE),
    ('HOSP-MYS-DEMO-05', 'K.R. Hospital — Irwin Road', 'HOSPITAL',
     'Irwin Road, Lashkar Mohalla',
     'Mysuru', 'Karnataka', '570001', 12.313300, 76.652500,
     'demo-mys-05@placeholder.bloodbridge.invalid', '+91-000-0000005', TRUE),
    ('HOSP-MYS-DEMO-06', 'Sigma Hospital — Saraswathipuram', 'HOSPITAL',
     '9th Main Road, Saraswathipuram',
     'Mysuru', 'Karnataka', '570009', 12.301600, 76.632600,
     'demo-mys-06@placeholder.bloodbridge.invalid', '+91-000-0000006', TRUE),

    -- Bengaluru (6)
    ('TRAUMA-DEMO-001', 'Manipal Hospitals — Old Airport Road', 'HOSPITAL',
     '98, HAL Old Airport Road',
     'Bengaluru', 'Karnataka', '560017', 12.958500, 77.648800,
     'demo-blr-01@placeholder.bloodbridge.invalid', '+91-000-0000007', TRUE),
    ('HOSP-BLR-DEMO-02', 'Aster CMI Hospital — Hebbal', 'HOSPITAL',
     '43/2, New Airport Road, NH-7, Hebbal',
     'Bengaluru', 'Karnataka', '560092', 13.054300, 77.591600,
     'demo-blr-02@placeholder.bloodbridge.invalid', '+91-000-0000008', TRUE),
    ('HOSP-BLR-DEMO-03', 'Fortis Hospital — Bannerghatta Road', 'HOSPITAL',
     '154/9, Bannerghatta Road',
     'Bengaluru', 'Karnataka', '560076', 12.894900, 77.598600,
     'demo-blr-03@placeholder.bloodbridge.invalid', '+91-000-0000009', TRUE),
    ('HOSP-BLR-DEMO-04', 'Bangalore Baptist Hospital — Hebbal', 'HOSPITAL',
     'Bellary Road, Hebbal',
     'Bengaluru', 'Karnataka', '560024', 13.035900, 77.589700,
     'demo-blr-04@placeholder.bloodbridge.invalid', '+91-000-0000010', TRUE),
    ('HOSP-BLR-DEMO-05', 'Victoria Hospital — City Market area', 'HOSPITAL',
     'Fort Road, City Market Area',
     'Bengaluru', 'Karnataka', '560002', 12.963300, 77.573800,
     'demo-blr-05@placeholder.bloodbridge.invalid', '+91-000-0000011', TRUE),
    ('HOSP-BLR-DEMO-06', 'St. John''s Medical College Hospital — Sarjapur Road', 'HOSPITAL',
     'Sarjapur Road, John Nagar, Koramangala',
     'Bengaluru', 'Karnataka', '560034', 12.929300, 77.620300,
     'demo-blr-06@placeholder.bloodbridge.invalid', '+91-000-0000012', TRUE)
ON DUPLICATE KEY UPDATE
    name          = VALUES(name),
    hospital_type = VALUES(hospital_type),
    address       = VALUES(address),
    city          = VALUES(city),
    state_region  = VALUES(state_region),
    postal_code   = VALUES(postal_code),
    latitude      = VALUES(latitude),
    longitude     = VALUES(longitude),
    contact_email = VALUES(contact_email),
    contact_phone = VALUES(contact_phone),
    is_active     = TRUE;

-- 2. Fictional Indian Demo Donor Profiles (Mysuru & Bengaluru, Karnataka)
INSERT INTO donors (
    donor_code, full_name, blood_group, city, state_region, postal_code,
    contact_phone, contact_email, availability_status, consent_to_share_contact,
    last_donation_date, notes
) VALUES
    ('DON-DEMO-0001', 'Aarav Sharma', 'O_POS', 'Mysuru', 'Karnataka', '570023',
     '+91-90000-00101', 'aarav.sharma@demo.bloodbridge.invalid', 'AVAILABLE', TRUE,
     DATE_SUB(CURRENT_DATE, INTERVAL 120 DAY),
     '[ACADEMIC DEMO] Fictional donor profile — Mysuru O+'),
    ('DON-DEMO-0002', 'Ananya Rao', 'A_POS', 'Bengaluru', 'Karnataka', '560017',
     '+91-90000-00102', 'ananya.rao@demo.bloodbridge.invalid', 'AVAILABLE', TRUE,
     DATE_SUB(CURRENT_DATE, INTERVAL 150 DAY),
     '[ACADEMIC DEMO] Fictional donor profile — Bengaluru A+'),
    ('DON-DEMO-0003', 'Rohan Kumar', 'O_NEG', 'Mysuru', 'Karnataka', '570004',
     '+91-90000-00103', 'rohan.kumar@demo.bloodbridge.invalid', 'AVAILABLE', FALSE,
     NULL,
     '[ACADEMIC DEMO] Fictional donor — contact sharing disabled for privacy demo'),
    ('DON-DEMO-0004', 'Priya Nair', 'B_POS', 'Bengaluru', 'Karnataka', '560092',
     '+91-90000-00104', 'priya.nair@demo.bloodbridge.invalid', 'TEMPORARILY_UNAVAILABLE', TRUE,
     DATE_SUB(CURRENT_DATE, INTERVAL 45 DAY),
     '[ACADEMIC DEMO] Fictional donor — currently unavailable'),
    ('DON-DEMO-0005', 'Aditya Shetty', 'AB_POS', 'Bengaluru', 'Karnataka', '560076',
     '+91-90000-00105', 'aditya.shetty@demo.bloodbridge.invalid', 'AVAILABLE', TRUE,
     DATE_SUB(CURRENT_DATE, INTERVAL 110 DAY),
     '[ACADEMIC DEMO] Fictional donor profile — Bengaluru AB+'),
    ('DON-DEMO-0006', 'Sneha Gowda', 'A_NEG', 'Mysuru', 'Karnataka', '570015',
     '+91-90000-00106', 'sneha.gowda@demo.bloodbridge.invalid', 'AVAILABLE', TRUE,
     DATE_SUB(CURRENT_DATE, INTERVAL 140 DAY),
     '[ACADEMIC DEMO] Fictional donor profile — Mysuru A-'),
    ('DON-DEMO-0007', 'Rahul Hegde', 'B_NEG', 'Bengaluru', 'Karnataka', '560024',
     '+91-90000-00107', 'rahul.hegde@demo.bloodbridge.invalid', 'AVAILABLE', TRUE,
     DATE_SUB(CURRENT_DATE, INTERVAL 180 DAY),
     '[ACADEMIC DEMO] Fictional donor profile — Bengaluru B-'),
    ('DON-DEMO-0008', 'Kavya Prasad', 'O_POS', 'Mysuru', 'Karnataka', '570009',
     '+91-90000-00108', 'kavya.prasad@demo.bloodbridge.invalid', 'AVAILABLE', TRUE,
     DATE_SUB(CURRENT_DATE, INTERVAL 95 DAY),
     '[ACADEMIC DEMO] Fictional donor profile — Mysuru O+')
ON DUPLICATE KEY UPDATE
    full_name                = VALUES(full_name),
    blood_group              = VALUES(blood_group),
    city                     = VALUES(city),
    state_region             = VALUES(state_region),
    postal_code              = VALUES(postal_code),
    contact_phone            = VALUES(contact_phone),
    contact_email            = VALUES(contact_email),
    availability_status      = VALUES(availability_status),
    consent_to_share_contact = VALUES(consent_to_share_contact),
    notes                    = VALUES(notes);

-- 3. Synthetic DEMO Blood Requests (Mysuru & Bengaluru)
INSERT IGNORE INTO blood_requests (
    request_code, request_source, requesting_hospital_id, location_city,
    submitted_by_name, submitted_by_contact,
    requested_blood_group, requested_component, units_requested, units_allocated,
    urgency_level, request_status, verification_status, verified_by, verified_at,
    verification_notes, needed_by, reason, notes
)
SELECT
    'REQ-DEMO-0001', 'HOSPITAL', h.id, 'Mysuru',
    NULL, NULL,
    'O_POS', 'PACKED_RBC', 3, 1,
    'HIGH', 'PARTIALLY_FULFILLED', 'VERIFIED', 'demo.coordinator', CURRENT_TIMESTAMP,
    '[ACADEMIC DEMO] Verified synthetic request', DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 6 HOUR),
    '[ACADEMIC DEMO] Synthetic partial-fulfillment request (not an actual hospital order)',
    '[ACADEMIC DEMO] Synthetic partial-fulfillment request'
FROM hospitals h
WHERE h.hospital_code = 'HOSP-DEMO-001'
LIMIT 1;

INSERT IGNORE INTO blood_requests (
    request_code, request_source, requesting_hospital_id, location_city,
    submitted_by_name, submitted_by_contact,
    requested_blood_group, requested_component, units_requested, units_allocated,
    urgency_level, request_status, verification_status, verified_by, verified_at,
    verification_notes, needed_by, reason, notes
)
SELECT
    'REQ-DEMO-0002', 'HOSPITAL', h.id, 'Bengaluru',
    NULL, NULL,
    'A_POS', 'PACKED_RBC', 2, 0,
    'CRITICAL', 'PENDING', 'VERIFIED', 'demo.coordinator', CURRENT_TIMESTAMP,
    '[ACADEMIC DEMO] Verified synthetic request', DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 2 HOUR),
    '[ACADEMIC DEMO] Synthetic pending critical request (not an actual hospital order)',
    '[ACADEMIC DEMO] Synthetic pending critical request'
FROM hospitals h
WHERE h.hospital_code = 'TRAUMA-DEMO-001'
LIMIT 1;

INSERT IGNORE INTO blood_requests (
    request_code, request_source, requesting_hospital_id, location_city,
    submitted_by_name, submitted_by_contact,
    requested_blood_group, requested_component, units_requested, units_allocated,
    urgency_level, request_status, verification_status, verified_by, verified_at,
    verification_notes, needed_by, reason, notes
)
SELECT
    'REQ-DEMO-0004', 'HOSPITAL', h.id, 'Mysuru',
    NULL, NULL,
    'O_NEG', 'PACKED_RBC', 2, 0,
    'URGENT', 'PENDING', 'VERIFIED', 'demo.coordinator', CURRENT_TIMESTAMP,
    '[ACADEMIC DEMO] Verified synthetic request', DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 12 HOUR),
    '[ACADEMIC DEMO] Synthetic O- surgical reserve request (not an actual hospital order)',
    '[ACADEMIC DEMO] Synthetic O- surgical reserve request'
FROM hospitals h
WHERE h.hospital_code = 'HOSP-DEMO-001'
LIMIT 1;

INSERT IGNORE INTO blood_requests (
    request_code, request_source, requesting_hospital_id, location_city,
    submitted_by_name, submitted_by_contact,
    requested_blood_group, requested_component, units_requested, units_allocated,
    urgency_level, request_status, verification_status, verified_by, verified_at,
    verification_notes, needed_by, reason, notes
)
SELECT
    'REQ-DEMO-FAM-01', 'PATIENT_FAMILY', h.id, 'Bengaluru',
    'Meera Kulkarni [ACADEMIC DEMO Family]', '+91-90000-00701',
    'A_POS', 'WHOLE_BLOOD', 2, 0,
    'EMERGENCY', 'PENDING', 'PENDING_VERIFICATION', NULL, NULL,
    NULL, DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 8 HOUR),
    '[ACADEMIC DEMO] Fictional family request awaiting hospital verification',
    '[ACADEMIC DEMO] Fictional family request awaiting verification'
FROM hospitals h
WHERE h.hospital_code = 'TRAUMA-DEMO-001'
LIMIT 1;

INSERT IGNORE INTO blood_requests (
    request_code, request_source, requesting_hospital_id, location_city,
    submitted_by_name, submitted_by_contact,
    requested_blood_group, requested_component, units_requested, units_allocated,
    urgency_level, request_status, verification_status, verified_by, verified_at,
    verification_notes, needed_by, reason, notes
)
SELECT
    'REQ-DEMO-FAM-02', 'PATIENT_FAMILY', h.id, 'Mysuru',
    'Suresh Bhat [ACADEMIC DEMO Family]', '+91-90000-00702',
    'O_POS', 'WHOLE_BLOOD', 2, 0,
    'URGENT', 'PENDING', 'PENDING_VERIFICATION', NULL, NULL,
    NULL, DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 10 HOUR),
    '[ACADEMIC DEMO] Fictional Mysuru family request awaiting hospital verification',
    '[ACADEMIC DEMO] Fictional Mysuru family request awaiting verification'
FROM hospitals h
WHERE h.hospital_code = 'BBANK-DEMO-001'
LIMIT 1;

-- Targeted update of existing -DEMO- blood requests' location & academic demo wording
-- (never resets request_status or verification_status of active demo runs, and never touches non-demo rows)
UPDATE blood_requests br
INNER JOIN hospitals h ON br.requesting_hospital_id = h.id
SET br.location_city = h.city,
    br.reason = CASE br.request_code
        WHEN 'REQ-DEMO-0001' THEN '[ACADEMIC DEMO] Synthetic partial-fulfillment request (not an actual hospital order)'
        WHEN 'REQ-DEMO-0002' THEN '[ACADEMIC DEMO] Synthetic pending critical request (not an actual hospital order)'
        WHEN 'REQ-DEMO-0003' THEN '[ACADEMIC DEMO] Demonstrates cancellation and released unit history'
        WHEN 'REQ-DEMO-0004' THEN '[ACADEMIC DEMO] Synthetic O- surgical reserve request (not an actual hospital order)'
        WHEN 'REQ-DEMO-FAM-01' THEN '[ACADEMIC DEMO] Fictional family request (Bengaluru)'
        ELSE br.reason
    END,
    br.submitted_by_name = CASE br.request_code
        WHEN 'REQ-DEMO-FAM-01' THEN 'Meera Kulkarni [ACADEMIC DEMO Family]'
        ELSE br.submitted_by_name
    END,
    br.submitted_by_contact = CASE br.request_code
        WHEN 'REQ-DEMO-FAM-01' THEN '+91-90000-00701'
        ELSE br.submitted_by_contact
    END
WHERE br.request_code LIKE 'REQ-DEMO-%';

-- 4. One Synthetic Pre-Existing Volunteer Response (Ananya Rao -> REQ-DEMO-0002)
INSERT IGNORE INTO donor_responses (
    response_code, donor_id, request_id, response_status,
    share_contact_consent, donor_message, responded_at
)
SELECT
    'RESP-DEMO-0001', d.id, br.id, 'PENDING',
    TRUE, '[ACADEMIC DEMO] Fictional volunteer offer — available in Bengaluru for screening', CURRENT_TIMESTAMP
FROM donors d
INNER JOIN blood_requests br ON br.request_code = 'REQ-DEMO-0002'
WHERE d.donor_code = 'DON-DEMO-0002'
  AND NOT EXISTS (
      SELECT 1 FROM donor_responses existing
      WHERE existing.donor_id = d.id
        AND existing.request_id = br.id
        AND existing.response_status IN ('PENDING', 'CONTACTED', 'ACCEPTED')
  )
LIMIT 1;

UPDATE donor_responses
SET donor_message = '[ACADEMIC DEMO] Fictional volunteer offer — available in Bengaluru for screening'
WHERE response_code = 'RESP-DEMO-0001';

-- 5. Additional Available Demo Blood Units (staggered expiry dates to demonstrate FEFO sorting)
INSERT IGNORE INTO blood_units (
    unit_code, blood_group, component, storage_hospital_id,
    collection_date, expiry_date, unit_status, quarantine_reason, version
)
SELECT
    'BB-DEMO-UNIT-0007', 'O_POS', 'PACKED_RBC', h.id,
    DATE_SUB(CURRENT_DATE, INTERVAL 25 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 10 DAY),
    'AVAILABLE', NULL, 1
FROM hospitals h
WHERE h.hospital_code = 'HOSP-DEMO-001'
LIMIT 1;

INSERT IGNORE INTO blood_units (
    unit_code, blood_group, component, storage_hospital_id,
    collection_date, expiry_date, unit_status, quarantine_reason, version
)
SELECT
    'BB-DEMO-UNIT-0008', 'O_POS', 'PACKED_RBC', h.id,
    DATE_SUB(CURRENT_DATE, INTERVAL 12 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 22 DAY),
    'AVAILABLE', NULL, 1
FROM hospitals h
WHERE h.hospital_code = 'BBANK-DEMO-001'
LIMIT 1;

INSERT IGNORE INTO blood_units (
    unit_code, blood_group, component, storage_hospital_id,
    collection_date, expiry_date, unit_status, quarantine_reason, version
)
SELECT
    'BB-DEMO-UNIT-0009', 'A_POS', 'PACKED_RBC', h.id,
    DATE_SUB(CURRENT_DATE, INTERVAL 18 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 14 DAY),
    'AVAILABLE', NULL, 1
FROM hospitals h
WHERE h.hospital_code = 'TRAUMA-DEMO-001'
LIMIT 1;

INSERT IGNORE INTO blood_units (
    unit_code, blood_group, component, storage_hospital_id,
    collection_date, expiry_date, unit_status, quarantine_reason, version
)
SELECT
    'BB-DEMO-UNIT-0010', 'O_NEG', 'PACKED_RBC', h.id,
    DATE_SUB(CURRENT_DATE, INTERVAL 15 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 18 DAY),
    'AVAILABLE', NULL, 1
FROM hospitals h
WHERE h.hospital_code = 'HOSP-DEMO-001'
LIMIT 1;
