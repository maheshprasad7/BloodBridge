-- =============================================================================
-- BloodBridge — Academic Demonstration Seed Data (Repeatable / Idempotent)
--
-- IMPORTANT SAFETY & DATA POLICY:
--   1. Uses real hospital names and branches in Mysuru & Bengaluru purely for
--      academic demonstration; does NOT imply official hospital affiliation.
--   2. Contact emails (.invalid) and zeroed phone numbers are non-real
--      academic placeholders; no real hospital contact info is fabricated.
--   3. All requests, units, allocations, and audit logs are clearly tagged as
--      [ACADEMIC DEMO] synthetic records.
--   4. NO clinical compatibility rules are seeded here.
-- =============================================================================

USE bloodbridge;

-- -----------------------------------------------------------------------------
-- 1. Academic Demo Hospitals (Mysuru & Bengaluru, Karnataka)
-- -----------------------------------------------------------------------------
INSERT IGNORE INTO hospitals (
    id, hospital_code, name, hospital_type, address,
    city, state_region, postal_code, latitude, longitude,
    contact_email, contact_phone, is_active
) VALUES
    (1, 'HOSP-DEMO-001', 'Apollo BGS Hospitals — Kuvempunagar', 'HOSPITAL',
     'Adichunchanagiri Road, Kuvempunagar',
     'Mysuru', 'Karnataka', '570023', 12.295800, 76.639400,
     'demo-mys-01@placeholder.bloodbridge.invalid', '+91-000-0000001', TRUE),
    (2, 'BBANK-DEMO-001', 'JSS Hospital — M.G. Road', 'HOSPITAL',
     'Mahatma Gandhi Road (M.G. Road), Agrahara',
     'Mysuru', 'Karnataka', '570004', 12.297400, 76.654000,
     'demo-mys-02@placeholder.bloodbridge.invalid', '+91-000-0000002', TRUE),
    (3, 'TRAUMA-DEMO-001', 'Manipal Hospitals — Old Airport Road', 'HOSPITAL',
     '98, HAL Old Airport Road',
     'Bengaluru', 'Karnataka', '560017', 12.958500, 77.648800,
     'demo-blr-01@placeholder.bloodbridge.invalid', '+91-000-0000007', TRUE);

-- -----------------------------------------------------------------------------
-- 2. Synthetic Users (Placeholder hashes — not real credentials)
-- -----------------------------------------------------------------------------
INSERT IGNORE INTO app_users (
    id, username, email, password_hash, full_name, role, hospital_id, is_active
) VALUES
    (1, 'demo.coordinator', 'coordinator@placeholder.bloodbridge.invalid',
     '$2a$12$SYNTHETIC.DEMO.PLACEHOLDER.HASH.000000000000000000001',
     'Demo Karnataka Coordinator', 'COORDINATOR', NULL, TRUE),
    (2, 'demo.mysuru.staff', 'staff.mysuru@placeholder.bloodbridge.invalid',
     '$2a$12$SYNTHETIC.DEMO.PLACEHOLDER.HASH.000000000000000000002',
     'Demo Mysuru Staff', 'HOSPITAL_STAFF', 1, TRUE),
    (3, 'demo.jss.operator', 'operator.jss@placeholder.bloodbridge.invalid',
     '$2a$12$SYNTHETIC.DEMO.PLACEHOLDER.HASH.000000000000000000003',
     'Demo JSS Inventory Operator', 'BLOOD_BANK_OPERATOR', 2, TRUE);

-- -----------------------------------------------------------------------------
-- 3. Compatibility Rules
-- Intentionally left unseeded in demo data to avoid unverified clinical rules.
-- -----------------------------------------------------------------------------

-- -----------------------------------------------------------------------------
-- 4. Synthetic Individual Blood Units [ACADEMIC DEMO]
-- -----------------------------------------------------------------------------
INSERT IGNORE INTO blood_units (
    id, unit_code, blood_group, component, storage_hospital_id,
    collection_date, expiry_date, unit_status, quarantine_reason, version
) VALUES
    (1, 'BB-DEMO-UNIT-0001', 'O_POS', 'PACKED_RBC', 2,
     DATE_SUB(CURRENT_DATE, INTERVAL 10 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 25 DAY),
     'AVAILABLE', NULL, 1),
    (2, 'BB-DEMO-UNIT-0002', 'O_POS', 'PACKED_RBC', 2,
     DATE_SUB(CURRENT_DATE, INTERVAL 20 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 15 DAY),
     'RESERVED', NULL, 2),
    (3, 'BB-DEMO-UNIT-0003', 'A_POS', 'PACKED_RBC', 2,
     DATE_SUB(CURRENT_DATE, INTERVAL 5 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 30 DAY),
     'AVAILABLE', NULL, 1),
    (4, 'BB-DEMO-UNIT-0004', 'B_NEG', 'FRESH_FROZEN_PLASMA', 3,
     DATE_SUB(CURRENT_DATE, INTERVAL 30 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 180 DAY),
     'AVAILABLE', NULL, 1),
    (5, 'BB-DEMO-UNIT-0005', 'AB_POS', 'PLATELETS', 2,
     DATE_SUB(CURRENT_DATE, INTERVAL 8 DAY), DATE_SUB(CURRENT_DATE, INTERVAL 3 DAY),
     'EXPIRED', NULL, 1),
    (6, 'BB-DEMO-UNIT-0006', 'O_NEG', 'PACKED_RBC', 1,
     DATE_SUB(CURRENT_DATE, INTERVAL 4 DAY), DATE_ADD(CURRENT_DATE, INTERVAL 31 DAY),
     'QUARANTINED', '[ACADEMIC DEMO] Pending routine quality verification', 1);

-- -----------------------------------------------------------------------------
-- 5. Synthetic Blood Requests [ACADEMIC DEMO]
-- -----------------------------------------------------------------------------
INSERT IGNORE INTO blood_requests (
    id, request_code, requesting_hospital_id, requested_by_user_id,
    requested_blood_group, requested_component, units_requested, units_allocated,
    urgency_level, request_status, needed_by, reason, cancellation_reason, notes
) VALUES
    (1, 'REQ-DEMO-0001', 1, 2,
     'O_POS', 'PACKED_RBC', 3, 1,
     'HIGH', 'PARTIALLY_FULFILLED', DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 6 HOUR),
     '[ACADEMIC DEMO] Synthetic partial-fulfillment request (not an actual hospital order)',
     NULL, '[ACADEMIC DEMO] Synthetic partial-fulfillment request'),
    (2, 'REQ-DEMO-0002', 3, 1,
     'A_POS', 'PACKED_RBC', 2, 0,
     'CRITICAL', 'PENDING', DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 2 HOUR),
     '[ACADEMIC DEMO] Synthetic pending critical request (not an actual hospital order)',
     NULL, '[ACADEMIC DEMO] Synthetic pending critical request'),
    (3, 'REQ-DEMO-0003', 1, 2,
     'B_NEG', 'FRESH_FROZEN_PLASMA', 2, 0,
     'STANDARD', 'CANCELLED', DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 24 HOUR),
     '[ACADEMIC DEMO] Demonstrates cancellation and released unit history',
     '[ACADEMIC DEMO] Synthetic request withdrawn prior to dispatch',
     '[ACADEMIC DEMO] Demonstrates cancellation and released unit history');

-- -----------------------------------------------------------------------------
-- 6. Synthetic Request Allocations [ACADEMIC DEMO]
-- -----------------------------------------------------------------------------
INSERT IGNORE INTO request_allocations (
    id, allocation_code, request_id, blood_unit_id, compatibility_rule_id,
    allocation_status, allocated_by_user_id, allocated_by, distance_km,
    allocated_at, dispatched_at, released_at, release_reason, notes
) VALUES
    (1, 'ALLOC-DEMO-0001', 1, 2, NULL,
     'RESERVED', 1, 'demo.coordinator', 2.25,
     CURRENT_TIMESTAMP, NULL, NULL, NULL, '[ACADEMIC DEMO] Synthetic reservation'),
    (2, 'ALLOC-DEMO-0002', 3, 4, NULL,
     'RELEASED', 1, 'demo.coordinator', 7.12,
     DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 2 HOUR), NULL,
     DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 1 HOUR),
     '[ACADEMIC DEMO] Request cancelled, unit returned to AVAILABLE',
     '[ACADEMIC DEMO] Synthetic released allocation');

-- -----------------------------------------------------------------------------
-- 7. Synthetic Audit Logs [ACADEMIC DEMO]
-- -----------------------------------------------------------------------------
INSERT IGNORE INTO audit_logs (
    id, entity_type, entity_id, action, actor_user_id, correlation_id,
    previous_state, new_state, details
) VALUES
    (1, 'BLOOD_REQUEST', 1, 'PARTIALLY_FULFILLED', 1, 'demo-corr-0001',
     JSON_OBJECT('request_status', 'PENDING', 'units_allocated', 0),
     JSON_OBJECT('request_status', 'PARTIALLY_FULFILLED', 'units_allocated', 1),
     '[ACADEMIC DEMO] Reserved unit BB-DEMO-UNIT-0002 for REQ-DEMO-0001'),
    (2, 'REQUEST_ALLOCATION', 2, 'RELEASED', 1, 'demo-corr-0002',
     JSON_OBJECT('allocation_status', 'RESERVED'),
     JSON_OBJECT('allocation_status', 'RELEASED'),
     '[ACADEMIC DEMO] Released reservation after REQ-DEMO-0003 cancellation');
