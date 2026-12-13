-- =============================================================================
-- BloodBridge — Repeatable MySQL 8.0+ / 8.4+ Database Initialization Script
--
-- Purpose:
--   Safely initializes or upgrades the `bloodbridge` schema to match Stages 1–5
--   without dropping existing tables or deleting existing data.
--   Safe to run multiple times (idempotent).
--
-- Safety Notice:
--   Does NOT insert unverified clinical transfusion compatibility rules.
-- =============================================================================

CREATE DATABASE IF NOT EXISTS bloodbridge
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE bloodbridge;

-- -----------------------------------------------------------------------------
-- 1. Create Tables If Missing (With Stage 1–4 Schema Definitions)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hospitals (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    hospital_code   VARCHAR(32)     NOT NULL,
    name            VARCHAR(150)    NOT NULL,
    hospital_type   ENUM('HOSPITAL', 'BLOOD_BANK', 'TRAUMA_CENTER') NOT NULL DEFAULT 'HOSPITAL',
    address         VARCHAR(255)    NOT NULL DEFAULT '',
    city            VARCHAR(100)    NOT NULL,
    state_region    VARCHAR(100)    NOT NULL,
    postal_code     VARCHAR(20)     NOT NULL,
    latitude        DECIMAL(9, 6)   NOT NULL DEFAULT 0.000000,
    longitude       DECIMAL(9, 6)   NOT NULL DEFAULT 0.000000,
    contact_email   VARCHAR(150)    NOT NULL,
    contact_phone   VARCHAR(30)     NOT NULL,
    is_active       BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_hospitals_code (hospital_code),
    UNIQUE KEY uq_hospitals_email (contact_email),
    UNIQUE KEY uq_hospitals_name_city_postal (name, city, postal_code),
    KEY idx_hospitals_active_city (is_active, city),
    CONSTRAINT chk_hospitals_latitude  CHECK (latitude BETWEEN -90.000000 AND 90.000000),
    CONSTRAINT chk_hospitals_longitude CHECK (longitude BETWEEN -180.000000 AND 180.000000)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS app_users (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    username        VARCHAR(64)     NOT NULL,
    email           VARCHAR(150)    NOT NULL,
    password_hash   VARCHAR(255)    NOT NULL,
    full_name       VARCHAR(120)    NOT NULL,
    role            ENUM(
                        'SYSTEM_ADMIN',
                        'COORDINATOR',
                        'HOSPITAL_STAFF',
                        'BLOOD_BANK_OPERATOR',
                        'AUDITOR'
                    ) NOT NULL,
    hospital_id     BIGINT UNSIGNED NULL,
    is_active       BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_app_users_username (username),
    UNIQUE KEY uq_app_users_email (email),
    KEY idx_app_users_hospital (hospital_id, is_active),
    CONSTRAINT fk_app_users_hospital
        FOREIGN KEY (hospital_id) REFERENCES hospitals (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS compatibility_rules (
    id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    rule_set_version        VARCHAR(32)     NOT NULL,
    component               ENUM(
                                'WHOLE_BLOOD',
                                'PACKED_RBC',
                                'PLATELETS',
                                'FRESH_FROZEN_PLASMA',
                                'CRYOPRECIPITATE'
                            ) NOT NULL,
    recipient_blood_group   ENUM(
                                'O_NEG', 'O_POS',
                                'A_NEG', 'A_POS',
                                'B_NEG', 'B_POS',
                                'AB_NEG', 'AB_POS'
                            ) NOT NULL,
    donor_blood_group       ENUM(
                                'O_NEG', 'O_POS',
                                'A_NEG', 'A_POS',
                                'B_NEG', 'B_POS',
                                'AB_NEG', 'AB_POS'
                            ) NOT NULL,
    match_priority          TINYINT UNSIGNED NOT NULL DEFAULT 1,
    is_active               BOOLEAN         NOT NULL DEFAULT TRUE,
    source_reference        VARCHAR(255)    NOT NULL,
    verified_by             VARCHAR(120)    NULL,
    verified_at             TIMESTAMP       NULL,
    notes                   VARCHAR(500)    NULL,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_compatibility_rule (
        rule_set_version,
        component,
        recipient_blood_group,
        donor_blood_group
    ),
    KEY idx_compatibility_lookup (
        is_active,
        component,
        recipient_blood_group,
        match_priority
    ),
    CONSTRAINT chk_compatibility_priority CHECK (match_priority >= 1)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS blood_units (
    id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    unit_code           VARCHAR(40)     NOT NULL,
    blood_group         ENUM(
                            'O_NEG', 'O_POS',
                            'A_NEG', 'A_POS',
                            'B_NEG', 'B_POS',
                            'AB_NEG', 'AB_POS'
                        ) NOT NULL,
    component           ENUM(
                            'WHOLE_BLOOD',
                            'PACKED_RBC',
                            'PLATELETS',
                            'FRESH_FROZEN_PLASMA',
                            'CRYOPRECIPITATE'
                        ) NOT NULL,
    storage_hospital_id BIGINT UNSIGNED NOT NULL,
    collection_date     DATE            NOT NULL,
    expiry_date         DATE            NOT NULL,
    unit_status         ENUM(
                            'AVAILABLE',
                            'RESERVED',
                            'ALLOCATED',
                            'DISPATCHED',
                            'USED',
                            'EXPIRED',
                            'QUARANTINED',
                            'UNAVAILABLE',
                            'DISCARDED'
                        ) NOT NULL DEFAULT 'AVAILABLE',
    quarantine_reason   VARCHAR(255)    NULL,
    version             INT UNSIGNED    NOT NULL DEFAULT 1,
    created_at          TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_blood_units_code (unit_code),
    KEY idx_units_matching (unit_status, component, blood_group, expiry_date),
    KEY idx_units_hospital_status (storage_hospital_id, unit_status),
    KEY idx_units_expiry (expiry_date, unit_status),
    KEY idx_units_hospital_group_component (storage_hospital_id, blood_group, component, unit_status),
    CONSTRAINT fk_blood_units_hospital
        FOREIGN KEY (storage_hospital_id) REFERENCES hospitals (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT chk_blood_units_dates CHECK (expiry_date >= collection_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS blood_requests (
    id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    request_code            VARCHAR(40)     NOT NULL,
    requesting_hospital_id  BIGINT UNSIGNED NOT NULL,
    requested_by_user_id    BIGINT UNSIGNED NULL DEFAULT NULL,
    requested_blood_group   ENUM(
                                'O_NEG', 'O_POS',
                                'A_NEG', 'A_POS',
                                'B_NEG', 'B_POS',
                                'AB_NEG', 'AB_POS'
                            ) NOT NULL,
    requested_component     ENUM(
                                'WHOLE_BLOOD',
                                'PACKED_RBC',
                                'PLATELETS',
                                'FRESH_FROZEN_PLASMA',
                                'CRYOPRECIPITATE'
                            ) NOT NULL,
    units_requested         INT UNSIGNED    NOT NULL,
    units_allocated         INT UNSIGNED    NOT NULL DEFAULT 0,
    urgency_level           ENUM(
                                'NORMAL',
                                'URGENT',
                                'EMERGENCY',
                                'CRITICAL',
                                'HIGH',
                                'STANDARD',
                                'SCHEDULED'
                            ) NOT NULL,
    request_status          ENUM(
                                'PENDING',
                                'PARTIALLY_FULFILLED',
                                'FULFILLED',
                                'CANCELLED',
                                'EXPIRED'
                            ) NOT NULL DEFAULT 'PENDING',
    needed_by               TIMESTAMP       NULL DEFAULT NULL,
    reason                  VARCHAR(500)    NULL,
    cancellation_reason     VARCHAR(255)    NULL,
    notes                   VARCHAR(500)    NULL,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_blood_requests_code (request_code),
    KEY idx_requests_priority (request_status, urgency_level, needed_by),
    KEY idx_requests_hospital (requesting_hospital_id, request_status),
    KEY idx_requests_group_component (requested_blood_group, requested_component, request_status),
    KEY idx_requests_priority_only (urgency_level),
    KEY idx_requests_status (request_status),
    KEY idx_requests_component (requested_component),
    CONSTRAINT fk_requests_hospital
        FOREIGN KEY (requesting_hospital_id) REFERENCES hospitals (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_requests_user
        FOREIGN KEY (requested_by_user_id) REFERENCES app_users (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT chk_requests_units_positive  CHECK (units_requested > 0),
    CONSTRAINT chk_requests_units_allocated CHECK (units_allocated <= units_requested)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS request_allocations (
    id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    allocation_code         VARCHAR(40)     NOT NULL,
    request_id              BIGINT UNSIGNED NOT NULL,
    blood_unit_id           BIGINT UNSIGNED NOT NULL,
    compatibility_rule_id   BIGINT UNSIGNED NULL,
    allocation_status       ENUM(
                                'ALLOCATED',
                                'RESERVED',
                                'DISPATCHED',
                                'RELEASED',
                                'CANCELLED'
                            ) NOT NULL DEFAULT 'ALLOCATED',
    allocated_by_user_id    BIGINT UNSIGNED NULL,
    allocated_by            VARCHAR(120)    NULL,
    distance_km             DECIMAL(8, 2)   NULL,
    active_unit_id          BIGINT UNSIGNED GENERATED ALWAYS AS (
                                IF(allocation_status IN ('ALLOCATED', 'RESERVED', 'DISPATCHED'), blood_unit_id, NULL)
                            ) STORED,
    allocated_at            TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    dispatched_at           TIMESTAMP       NULL,
    released_at             TIMESTAMP       NULL,
    release_reason          VARCHAR(255)    NULL,
    notes                   VARCHAR(500)    NULL,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_allocations_code (allocation_code),
    UNIQUE KEY uq_active_unit_allocation (active_unit_id),
    KEY idx_allocations_request (request_id, allocation_status),
    KEY idx_allocations_unit (blood_unit_id, allocation_status),
    KEY idx_allocations_allocated_at (allocated_at),
    CONSTRAINT fk_allocations_request
        FOREIGN KEY (request_id) REFERENCES blood_requests (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_allocations_unit
        FOREIGN KEY (blood_unit_id) REFERENCES blood_units (id)
        ON DELETE RESTRICT
        ON UPDATE RESTRICT,
    CONSTRAINT fk_allocations_rule
        FOREIGN KEY (compatibility_rule_id) REFERENCES compatibility_rules (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_allocations_user
        FOREIGN KEY (allocated_by_user_id) REFERENCES app_users (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS audit_logs (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    entity_type     VARCHAR(64)     NOT NULL,
    entity_id       BIGINT UNSIGNED NOT NULL,
    action          VARCHAR(64)     NOT NULL,
    actor_user_id   BIGINT UNSIGNED NULL,
    correlation_id  VARCHAR(64)     NULL,
    previous_state  JSON            NULL,
    new_state       JSON            NULL,
    details         VARCHAR(500)    NULL,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    KEY idx_audit_entity (entity_type, entity_id, created_at),
    KEY idx_audit_correlation (correlation_id),
    KEY idx_audit_actor (actor_user_id, created_at),
    CONSTRAINT fk_audit_actor
        FOREIGN KEY (actor_user_id) REFERENCES app_users (id)
        ON DELETE SET NULL
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- -----------------------------------------------------------------------------
-- 2. Idempotent Upgrade Checks (If Older Stage 1–3 Tables Already Existed)
-- -----------------------------------------------------------------------------
DROP PROCEDURE IF EXISTS bb_apply_schema_upgrades;

DELIMITER //
CREATE PROCEDURE bb_apply_schema_upgrades()
BEGIN
    -- V2: hospitals.address & defaults & unique indexes
    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hospitals' AND COLUMN_NAME = 'address'
    ) THEN
        ALTER TABLE hospitals ADD COLUMN address VARCHAR(255) NOT NULL DEFAULT '' AFTER hospital_type;
    END IF;

    ALTER TABLE hospitals
        MODIFY COLUMN hospital_type ENUM('HOSPITAL', 'BLOOD_BANK', 'TRAUMA_CENTER') NOT NULL DEFAULT 'HOSPITAL',
        MODIFY COLUMN latitude DECIMAL(9, 6) NOT NULL DEFAULT 0.000000,
        MODIFY COLUMN longitude DECIMAL(9, 6) NOT NULL DEFAULT 0.000000;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hospitals' AND INDEX_NAME = 'uq_hospitals_email'
    ) THEN
        ALTER TABLE hospitals ADD UNIQUE KEY uq_hospitals_email (contact_email);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hospitals' AND INDEX_NAME = 'uq_hospitals_name_city_postal'
    ) THEN
        ALTER TABLE hospitals ADD UNIQUE KEY uq_hospitals_name_city_postal (name, city, postal_code);
    END IF;

    -- V2: blood_units status enum & index
    ALTER TABLE blood_units
        MODIFY COLUMN unit_status ENUM(
            'AVAILABLE', 'RESERVED', 'ALLOCATED', 'DISPATCHED', 'USED',
            'EXPIRED', 'QUARANTINED', 'UNAVAILABLE', 'DISCARDED'
        ) NOT NULL DEFAULT 'AVAILABLE';

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_units' AND INDEX_NAME = 'idx_units_hospital_group_component'
    ) THEN
        ALTER TABLE blood_units ADD INDEX idx_units_hospital_group_component (
            storage_hospital_id, blood_group, component, unit_status
        );
    END IF;

    -- V3: blood_requests nullable columns, expanded priority enum, reason, indexes
    ALTER TABLE blood_requests
        MODIFY COLUMN requested_by_user_id BIGINT UNSIGNED NULL DEFAULT NULL,
        MODIFY COLUMN urgency_level ENUM(
            'NORMAL', 'URGENT', 'EMERGENCY', 'CRITICAL', 'HIGH', 'STANDARD', 'SCHEDULED'
        ) NOT NULL,
        MODIFY COLUMN needed_by TIMESTAMP NULL DEFAULT NULL;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND COLUMN_NAME = 'reason'
    ) THEN
        ALTER TABLE blood_requests ADD COLUMN reason VARCHAR(500) NULL AFTER needed_by;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND INDEX_NAME = 'idx_requests_group_component'
    ) THEN
        ALTER TABLE blood_requests ADD INDEX idx_requests_group_component (
            requested_blood_group, requested_component, request_status
        );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND INDEX_NAME = 'idx_requests_priority_only'
    ) THEN
        ALTER TABLE blood_requests ADD INDEX idx_requests_priority_only (urgency_level);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND INDEX_NAME = 'idx_requests_status'
    ) THEN
        ALTER TABLE blood_requests ADD INDEX idx_requests_status (request_status);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'blood_requests' AND INDEX_NAME = 'idx_requests_component'
    ) THEN
        ALTER TABLE blood_requests ADD INDEX idx_requests_component (requested_component);
    END IF;

    -- V4: request_allocations status enum, generated column, allocated_by, notes, index
    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'request_allocations' AND COLUMN_NAME = 'allocated_by'
    ) THEN
        ALTER TABLE request_allocations ADD COLUMN allocated_by VARCHAR(120) NULL AFTER allocated_by_user_id;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'request_allocations' AND COLUMN_NAME = 'notes'
    ) THEN
        ALTER TABLE request_allocations ADD COLUMN notes VARCHAR(500) NULL AFTER release_reason;
    END IF;

    IF EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'request_allocations'
          AND COLUMN_NAME = 'active_unit_id'
          AND GENERATION_EXPRESSION NOT LIKE '%ALLOCATED%'
    ) THEN
        ALTER TABLE request_allocations
            DROP INDEX uq_active_unit_allocation,
            MODIFY COLUMN allocation_status ENUM(
                'ALLOCATED', 'RESERVED', 'DISPATCHED', 'RELEASED', 'CANCELLED'
            ) NOT NULL DEFAULT 'ALLOCATED',
            MODIFY COLUMN active_unit_id BIGINT UNSIGNED GENERATED ALWAYS AS (
                IF(allocation_status IN ('ALLOCATED', 'RESERVED', 'DISPATCHED'), blood_unit_id, NULL)
            ) STORED,
            ADD UNIQUE KEY uq_active_unit_allocation (active_unit_id);
    ELSEIF EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'request_allocations'
          AND COLUMN_NAME = 'allocation_status'
          AND COLUMN_TYPE NOT LIKE '%ALLOCATED%'
    ) THEN
        ALTER TABLE request_allocations
            MODIFY COLUMN allocation_status ENUM(
                'ALLOCATED', 'RESERVED', 'DISPATCHED', 'RELEASED', 'CANCELLED'
            ) NOT NULL DEFAULT 'ALLOCATED';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'request_allocations' AND INDEX_NAME = 'idx_allocations_allocated_at'
    ) THEN
        ALTER TABLE request_allocations ADD INDEX idx_allocations_allocated_at (allocated_at);
    END IF;
END //
DELIMITER ;

CALL bb_apply_schema_upgrades();
DROP PROCEDURE IF EXISTS bb_apply_schema_upgrades;
