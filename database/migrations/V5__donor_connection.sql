-- =============================================================================
-- BloodBridge — Migration V5: Donor Connection, Family Requests & Donation History
-- Target: MySQL 8.0+ / 8.4+
--
-- Notes:
--   - Preserves all existing tables and data (non-destructive, idempotent).
--   - Adds donors, donor_responses (with active duplicate-prevention index),
--     and donation_history tables.
--   - Extends blood_requests with request_source, verification_status,
--     location_city, and family-submission metadata.
--   - Does NOT insert any clinical compatibility rules.
-- =============================================================================

-- 1. Donors
CREATE TABLE IF NOT EXISTS donors (
    id                       BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    donor_code               VARCHAR(40)     NOT NULL,
    full_name                VARCHAR(120)    NOT NULL,
    blood_group              ENUM(
                                 'O_NEG', 'O_POS',
                                 'A_NEG', 'A_POS',
                                 'B_NEG', 'B_POS',
                                 'AB_NEG', 'AB_POS'
                             ) NOT NULL,
    city                     VARCHAR(100)    NOT NULL,
    state_region             VARCHAR(100)    NOT NULL,
    postal_code              VARCHAR(20)     NOT NULL,
    contact_phone            VARCHAR(30)     NOT NULL,
    contact_email            VARCHAR(150)    NOT NULL,
    availability_status      ENUM(
                                 'AVAILABLE',
                                 'TEMPORARILY_UNAVAILABLE',
                                 'INACTIVE'
                             ) NOT NULL DEFAULT 'AVAILABLE',
    consent_to_share_contact BOOLEAN         NOT NULL DEFAULT TRUE,
    last_donation_date       DATE            NULL,
    notes                    VARCHAR(500)    NULL,
                                 -- No clinical eligibility flags are assumed here
    created_at               TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at               TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_donors_code (donor_code),
    UNIQUE KEY uq_donors_email (contact_email),
    KEY idx_donors_match (availability_status, blood_group, city),
    KEY idx_donors_city (city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Extend blood_requests for family submissions & verification (idempotent)
DROP PROCEDURE IF EXISTS bb_apply_v5_donor_connection;

DELIMITER //
CREATE PROCEDURE bb_apply_v5_donor_connection()
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'request_source'
    ) THEN
        ALTER TABLE blood_requests
            ADD COLUMN request_source ENUM('HOSPITAL', 'PATIENT_FAMILY') NOT NULL DEFAULT 'HOSPITAL'
            AFTER request_code;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'verification_status'
    ) THEN
        ALTER TABLE blood_requests
            ADD COLUMN verification_status ENUM('VERIFIED', 'PENDING_VERIFICATION', 'REJECTED')
            NOT NULL DEFAULT 'VERIFIED' AFTER request_status;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'location_city'
    ) THEN
        ALTER TABLE blood_requests
            ADD COLUMN location_city VARCHAR(100) NULL AFTER requesting_hospital_id;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'submitted_by_name'
    ) THEN
        ALTER TABLE blood_requests
            ADD COLUMN submitted_by_name VARCHAR(120) NULL AFTER location_city;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'submitted_by_contact'
    ) THEN
        ALTER TABLE blood_requests
            ADD COLUMN submitted_by_contact VARCHAR(150) NULL AFTER submitted_by_name;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'verified_by'
    ) THEN
        ALTER TABLE blood_requests
            ADD COLUMN verified_by VARCHAR(120) NULL AFTER verification_status;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'verified_at'
    ) THEN
        ALTER TABLE blood_requests
            ADD COLUMN verified_at TIMESTAMP NULL AFTER verified_by;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'verification_notes'
    ) THEN
        ALTER TABLE blood_requests
            ADD COLUMN verification_notes VARCHAR(255) NULL AFTER verified_at;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND INDEX_NAME = 'idx_requests_donor_public'
    ) THEN
        ALTER TABLE blood_requests
            ADD INDEX idx_requests_donor_public (
                verification_status, request_status, requested_blood_group, location_city
            );
    END IF;
END //
DELIMITER ;

CALL bb_apply_v5_donor_connection();
DROP PROCEDURE IF EXISTS bb_apply_v5_donor_connection;

-- Backfill location_city from hospital city for existing hospital requests if null
UPDATE blood_requests br
INNER JOIN hospitals h ON br.requesting_hospital_id = h.id
SET br.location_city = h.city
WHERE br.location_city IS NULL;

-- 3. Donor Volunteer Responses (prevents duplicate active responses per donor+request)
CREATE TABLE IF NOT EXISTS donor_responses (
    id                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    response_code         VARCHAR(40)     NOT NULL,
    donor_id              BIGINT UNSIGNED NOT NULL,
    request_id            BIGINT UNSIGNED NOT NULL,
    response_status       ENUM(
                              'PENDING',
                              'CONTACTED',
                              'ACCEPTED',
                              'DECLINED',
                              'WITHDRAWN',
                              'COMPLETED'
                          ) NOT NULL DEFAULT 'PENDING',
    share_contact_consent BOOLEAN         NOT NULL DEFAULT TRUE,
    donor_message         VARCHAR(500)    NULL,
    hospital_notes        VARCHAR(500)    NULL,
    reviewed_by           VARCHAR(120)    NULL,
    active_donor_id       BIGINT UNSIGNED GENERATED ALWAYS AS (
                              IF(response_status IN ('PENDING', 'CONTACTED', 'ACCEPTED'), donor_id, NULL)
                          ) STORED,
    active_request_id     BIGINT UNSIGNED GENERATED ALWAYS AS (
                              IF(response_status IN ('PENDING', 'CONTACTED', 'ACCEPTED'), request_id, NULL)
                          ) STORED,
    responded_at          TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at           TIMESTAMP       NULL,
    completed_at          TIMESTAMP       NULL,
    created_at            TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_donor_responses_code (response_code),
    UNIQUE KEY uq_active_donor_request_response (active_donor_id, active_request_id),
    KEY idx_responses_request_status (request_id, response_status),
    KEY idx_responses_donor (donor_id, response_status),
    CONSTRAINT fk_donor_responses_donor
        FOREIGN KEY (donor_id) REFERENCES donors (id)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,
    CONSTRAINT fk_donor_responses_request
        FOREIGN KEY (request_id) REFERENCES blood_requests (id)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Donation History (confirmed completed donations only)
CREATE TABLE IF NOT EXISTS donation_history (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    donation_code     VARCHAR(40)     NOT NULL,
    donor_id          BIGINT UNSIGNED NOT NULL,
    request_id        BIGINT UNSIGNED NULL,
    donor_response_id BIGINT UNSIGNED NULL,
    hospital_id       BIGINT UNSIGNED NOT NULL,
    blood_group       ENUM(
                          'O_NEG', 'O_POS',
                          'A_NEG', 'A_POS',
                          'B_NEG', 'B_POS',
                          'AB_NEG', 'AB_POS'
                      ) NOT NULL,
    component         ENUM(
                          'WHOLE_BLOOD',
                          'PACKED_RBC',
                          'PLATELETS',
                          'FRESH_FROZEN_PLASMA',
                          'CRYOPRECIPITATE'
                      ) NOT NULL,
    donation_date     DATE            NOT NULL,
    units_donated     INT UNSIGNED    NOT NULL DEFAULT 1,
    confirmed_by      VARCHAR(120)    NOT NULL,
    outcome_notes     VARCHAR(500)    NULL,
    created_at        TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_donation_history_code (donation_code),
    UNIQUE KEY uq_donation_response_id (donor_response_id),
    KEY idx_donation_history_donor (donor_id, donation_date),
    KEY idx_donation_history_hospital (hospital_id, donation_date),
    CONSTRAINT fk_donation_donor
        FOREIGN KEY (donor_id) REFERENCES donors (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_donation_request
        FOREIGN KEY (request_id) REFERENCES blood_requests (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_donation_response
        FOREIGN KEY (donor_response_id) REFERENCES donor_responses (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_donation_hospital
        FOREIGN KEY (hospital_id) REFERENCES hospitals (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT chk_donation_units_positive CHECK (units_donated > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
