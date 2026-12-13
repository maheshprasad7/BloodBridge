-- =============================================================================
-- BloodBridge — Migration V4: Basic Blood Matching & Allocation History
-- Target: MySQL 8.0+
--
-- Usage:
--   mysql -u root -p bloodbridge < database/migrations/V4__blood_matching_and_allocation.sql
--
-- Notes:
--   - Preserves the existing Stage 1 request_allocations table and all demo rows.
--   - Adds 'ALLOCATED' to allocation_status and updates the STORED generated
--     column active_unit_id so uq_active_unit_allocation enforces at most one
--     active/successful allocation per blood_unit_id.
--   - Adds nullable allocated_by text label (for pre-auth stages) and notes.
-- =============================================================================

ALTER TABLE request_allocations
    MODIFY COLUMN allocation_status ENUM(
        'ALLOCATED',
        'RESERVED',
        'DISPATCHED',
        'RELEASED',
        'CANCELLED'
    ) NOT NULL DEFAULT 'ALLOCATED',
    MODIFY COLUMN active_unit_id BIGINT UNSIGNED GENERATED ALWAYS AS (
        IF(allocation_status IN ('ALLOCATED', 'RESERVED', 'DISPATCHED'), blood_unit_id, NULL)
    ) STORED,
    ADD COLUMN allocated_by VARCHAR(120) NULL AFTER allocated_by_user_id,
    ADD COLUMN notes VARCHAR(500) NULL AFTER release_reason,
    ADD INDEX idx_allocations_allocated_at (allocated_at);
