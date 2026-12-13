-- =============================================================================
-- BloodBridge — Migration V3: Blood Request Management Enhancements
-- Target: MySQL 8.0+
--
-- Usage:
--   mysql -u root -p bloodbridge < database/migrations/V3__blood_request_management.sql
--
-- Notes:
--   - Preserves the existing Stage 1 blood_requests table, foreign keys from
--     request_allocations, and all existing Stage 1/Stage 2 records.
--   - Makes requested_by_user_id and needed_by nullable for Stage 3 workflows
--     (prior to authentication and optional required-by deadlines).
--   - Expands urgency_level ENUM to include NORMAL, URGENT, and EMERGENCY while
--     retaining Stage 1 demo values for backward compatibility.
--   - Adds reason column and dedicated search indexes.
-- =============================================================================

ALTER TABLE blood_requests
    MODIFY COLUMN requested_by_user_id BIGINT UNSIGNED NULL DEFAULT NULL,
    MODIFY COLUMN urgency_level ENUM(
        'NORMAL',
        'URGENT',
        'EMERGENCY',
        'CRITICAL',
        'HIGH',
        'STANDARD',
        'SCHEDULED'
    ) NOT NULL,
    MODIFY COLUMN needed_by TIMESTAMP NULL DEFAULT NULL,
    ADD COLUMN reason VARCHAR(500) NULL AFTER needed_by,
    ADD INDEX idx_requests_group_component (requested_blood_group, requested_component, request_status),
    ADD INDEX idx_requests_priority_only (urgency_level),
    ADD INDEX idx_requests_status (request_status),
    ADD INDEX idx_requests_component (requested_component);

-- Backfill reason from notes on any existing Stage 1 demo rows
UPDATE blood_requests
SET reason = notes
WHERE reason IS NULL
  AND notes IS NOT NULL;
