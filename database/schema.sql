-- =============================================================================
-- BloodBridge — Blood Availability Coordination System
-- MySQL 8.0+ Database Schema (Stage 1: Foundation)
--
-- Safety Notice:
--   This schema supports an educational software prototype. It does not encode
--   clinical transfusion compatibility rules in SQL logic; compatibility rules
--   are stored as configurable, versioned, source-traceable records.
-- =============================================================================

CREATE DATABASE IF NOT EXISTS bloodbridge
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE bloodbridge;

-- -----------------------------------------------------------------------------
-- 1. Hospitals and Blood Banks
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS hospitals (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    hospital_code   VARCHAR(32)     NOT NULL,
    name            VARCHAR(150)    NOT NULL,
    hospital_type   ENUM('HOSPITAL', 'BLOOD_BANK', 'TRAUMA_CENTER') NOT NULL,
    city            VARCHAR(100)    NOT NULL,
    state_region    VARCHAR(100)    NOT NULL,
    postal_code     VARCHAR(20)     NOT NULL,
    latitude        DECIMAL(9, 6)   NOT NULL,
    longitude       DECIMAL(9, 6)   NOT NULL,
    contact_email   VARCHAR(150)    NOT NULL,
    contact_phone   VARCHAR(30)     NOT NULL,
    is_active       BOOLEAN         NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_hospitals_code (hospital_code),
    KEY idx_hospitals_active_city (is_active, city),
    CONSTRAINT chk_hospitals_latitude  CHECK (latitude BETWEEN -90.000000 AND 90.000000),
    CONSTRAINT chk_hospitals_longitude CHECK (longitude BETWEEN -180.000000 AND 180.000000)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- -----------------------------------------------------------------------------
-- 2. Application Users
-- -----------------------------------------------------------------------------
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

-- -----------------------------------------------------------------------------
-- 3. Configurable Compatibility Rules (Versioned & Source-Traceable)
-- -----------------------------------------------------------------------------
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

-- -----------------------------------------------------------------------------
-- 4. Individual Blood Units (Unit-Level Inventory Model)
-- -----------------------------------------------------------------------------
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
                            'DISPATCHED',
                            'USED',
                            'EXPIRED',
                            'QUARANTINED',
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
    CONSTRAINT fk_blood_units_hospital
        FOREIGN KEY (storage_hospital_id) REFERENCES hospitals (id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT chk_blood_units_dates CHECK (expiry_date >= collection_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- -----------------------------------------------------------------------------
-- 5. Blood Requests (Supports Multi-Unit & Partial Fulfillment; No Patient PII)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS blood_requests (
    id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    request_code            VARCHAR(40)     NOT NULL,
    requesting_hospital_id  BIGINT UNSIGNED NOT NULL,
    requested_by_user_id    BIGINT UNSIGNED NOT NULL,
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
    urgency_level           ENUM('CRITICAL', 'HIGH', 'STANDARD', 'SCHEDULED') NOT NULL,
    request_status          ENUM(
                                'PENDING',
                                'PARTIALLY_FULFILLED',
                                'FULFILLED',
                                'CANCELLED',
                                'EXPIRED'
                            ) NOT NULL DEFAULT 'PENDING',
    needed_by               TIMESTAMP       NOT NULL,
    cancellation_reason     VARCHAR(255)    NULL,
    notes                   VARCHAR(500)    NULL,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_blood_requests_code (request_code),
    KEY idx_requests_priority (request_status, urgency_level, needed_by),
    KEY idx_requests_hospital (requesting_hospital_id, request_status),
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

-- -----------------------------------------------------------------------------
-- 6. Request Allocations (Enforces At Most One Active Allocation Per Unit)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS request_allocations (
    id                      BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    allocation_code         VARCHAR(40)     NOT NULL,
    request_id              BIGINT UNSIGNED NOT NULL,
    blood_unit_id           BIGINT UNSIGNED NOT NULL,
    compatibility_rule_id   BIGINT UNSIGNED NULL,
    allocation_status       ENUM('RESERVED', 'DISPATCHED', 'RELEASED', 'CANCELLED') NOT NULL DEFAULT 'RESERVED',
    allocated_by_user_id    BIGINT UNSIGNED NULL,
    distance_km             DECIMAL(8, 2)   NULL,
    -- Generated column is non-NULL only while allocation is active (RESERVED/DISPATCHED).
    -- Combined with the UNIQUE index below, MySQL guarantees a blood unit cannot have
    -- two simultaneous active allocations while preserving RELEASED/CANCELLED history.
    active_unit_id          BIGINT UNSIGNED GENERATED ALWAYS AS (
                                IF(allocation_status IN ('RESERVED', 'DISPATCHED'), blood_unit_id, NULL)
                            ) STORED,
    allocated_at            TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    dispatched_at           TIMESTAMP       NULL,
    released_at             TIMESTAMP       NULL,
    release_reason          VARCHAR(255)    NULL,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    PRIMARY KEY (id),
    UNIQUE KEY uq_allocations_code (allocation_code),
    UNIQUE KEY uq_active_unit_allocation (active_unit_id),
    KEY idx_allocations_request (request_id, allocation_status),
    KEY idx_allocations_unit (blood_unit_id, allocation_status),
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

-- -----------------------------------------------------------------------------
-- 7. Audit Logs
-- -----------------------------------------------------------------------------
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
