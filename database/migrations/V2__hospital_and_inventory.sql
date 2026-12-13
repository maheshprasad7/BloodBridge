-- =============================================================================
-- BloodBridge — Migration V2: Hospital Management & Blood Inventory Enhancements
-- Target: MySQL 8.0+
--
-- Usage:
--   mysql -u root -p bloodbridge < database/migrations/V2__hospital_and_inventory.sql
--
-- Notes:
--   - Preserves all existing Stage 1 tables and records.
--   - Adds hospital street address and uniqueness constraints for duplicate detection.
--   - Expands blood_units.unit_status to include ALLOCATED and UNAVAILABLE while
--     preserving Stage 1 status values for backward compatibility.
-- =============================================================================

-- 1. Hospital table enhancements
ALTER TABLE hospitals
    ADD COLUMN address VARCHAR(255) NOT NULL DEFAULT '' AFTER hospital_type,
    MODIFY COLUMN hospital_type ENUM('HOSPITAL', 'BLOOD_BANK', 'TRAUMA_CENTER') NOT NULL DEFAULT 'HOSPITAL',
    MODIFY COLUMN latitude DECIMAL(9, 6) NOT NULL DEFAULT 0.000000,
    MODIFY COLUMN longitude DECIMAL(9, 6) NOT NULL DEFAULT 0.000000,
    ADD UNIQUE KEY uq_hospitals_email (contact_email),
    ADD UNIQUE KEY uq_hospitals_name_city_postal (name, city, postal_code);

-- Backfill synthetic street addresses for Stage 1 demo rows if present
UPDATE hospitals
SET address = CASE hospital_code
    WHEN 'HOSP-DEMO-001' THEN '100 Northside Medical Plaza'
    WHEN 'BBANK-DEMO-001' THEN '240 Central Donor Way'
    WHEN 'TRAUMA-DEMO-001' THEN '75 Eastgate Emergency Blvd'
    ELSE address
END
WHERE address = ''
  AND hospital_code IN ('HOSP-DEMO-001', 'BBANK-DEMO-001', 'TRAUMA-DEMO-001');

-- 2. Blood units table enhancements
ALTER TABLE blood_units
    MODIFY COLUMN unit_status ENUM(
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
    ADD INDEX idx_units_hospital_group_component (
        storage_hospital_id,
        blood_group,
        component,
        unit_status
    );
