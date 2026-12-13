# BloodBridge — Database Design (MySQL 8+)

## 1. Design Goals

The BloodBridge schema is normalized to **Third Normal Form (3NF)** and targets **MySQL 8.0+ (InnoDB)** with `utf8mb4` encoding. It is designed for transactional integrity, auditability, expiry-aware inventory management, and concurrency-safe allocation—not simple CRUD.

## 2. Entity-Relationship Overview

```
hospitals (1) ──────< (N) app_users
    |
    +──────< (N) blood_units (storage_hospital_id)
    |
    +──────< (N) blood_requests (requesting_hospital_id)
                   |
                   | (1)
                   v
           (N) request_allocations (N) >────── (1) blood_units
                   |
                   +──────> (0..1) compatibility_rules

audit_logs (standalone append-style event log referencing entity_type + entity_id + actor_user_id)
```

## 3. Core Tables & Constraints

### 3.1 `hospitals`
Stores registered hospitals, trauma centers, and blood banks.
- **Primary Key**: `id` (`BIGINT UNSIGNED AUTO_INCREMENT`)
- **Unique Keys**: `hospital_code`, `contact_email` (`uq_hospitals_email`, added in V2), and `(name, city, postal_code)` (`uq_hospitals_name_city_postal`, added in V2)
- **Address & Geographic Fields**: `address` (added in V2), `city`, `state_region`, `postal_code`, `latitude` (`DECIMAL(9,6)`), `longitude` (`DECIMAL(9,6)`) with `CHECK` constraints (`-90..90`, `-180..180`) to support Haversine distance calculations in location-based matching.
- **Lifecycle**: `is_active` flag avoids destructive deletes that would break historical foreign keys or delete existing inventory.

### 3.2 `app_users`
Stores system operators and hospital/blood-bank staff.
- **Primary Key**: `id`
- **Unique Keys**: `username`, `email`
- **Foreign Keys**: `hospital_id` -> `hospitals(id)` (`ON DELETE RESTRICT`). Nullable so central coordinators/system admins are not forced to belong to a single hospital.
- **Security**: Stores `password_hash` (never plaintext passwords).

### 3.3 `compatibility_rules`
Stores configurable, versioned, component-specific compatibility rules.
- **Primary Key**: `id`
- **Unique Key**: `(rule_set_version, component, recipient_blood_group, donor_blood_group)`
- **Traceability Fields**: `rule_set_version`, `source_reference`, `verified_by`, `verified_at`, `is_active`.
- **Clinical Safety Note**: No unverified clinical rules are seeded. Rules must be explicitly configured from verified institutional/clinical references before automated cross-group matching runs.

### 3.4 `blood_units`
Models inventory at the **individual unit** level.
- **Primary Key**: `id`
- **Unique Keys**: `unit_code`
- **Foreign Keys**: `storage_hospital_id` -> `hospitals(id)` (`ON DELETE RESTRICT`)
- **Key Constraints**:
  - `CHECK (expiry_date >= collection_date)` (application layer further enforces strictly `expiry_date > collection_date` for new registrations)
- **Statuses**: `AVAILABLE`, `RESERVED`, `ALLOCATED` (added in V2), `DISPATCHED`, `USED`, `EXPIRED`, `QUARANTINED`, `UNAVAILABLE` (added in V2), `DISCARDED`.
- **Concurrency & Expiry**:
  - `version` column supports optimistic checks alongside row locks.
  - Composite index `idx_units_matching (unit_status, component, blood_group, expiry_date)` optimizes FEFO (First-Expired, First-Out) queries for eligible stock.
  - Composite index `idx_units_hospital_group_component (storage_hospital_id, blood_group, component, unit_status)` (added in V2) optimizes filtered hospital inventory searches.

### 3.5 `blood_requests`
Models hospital demand for a specific blood group and component.
- **Primary Key**: `id`
- **Unique Keys**: `request_code`
- **Foreign Keys**:
  - `requesting_hospital_id` -> `hospitals(id)`
  - `requested_by_user_id` -> `app_users(id)` (made nullable in V3 prior to authentication)
- **Partial Fulfillment Support**:
  - Tracks both `units_requested` and `units_allocated` (mapped to `fulfilledUnits`).
  - `CHECK (units_requested > 0)` and `CHECK (units_allocated <= units_requested)`.
  - Status transitions among `PENDING`, `PARTIALLY_FULFILLED`, `FULFILLED`, and `CANCELLED` (`EXPIRED` retained in schema ENUM for future lifecycle support).
  - V3 adds `reason VARCHAR(500) NULL`, makes `needed_by` nullable for optional `requiredBy` deadlines, and expands `urgency_level` to support `NORMAL`, `URGENT`, and `EMERGENCY` alongside Stage 1 demo values.
- **Indexes**: `idx_requests_priority`, `idx_requests_hospital`, plus V3 indexes `idx_requests_group_component`, `idx_requests_priority_only`, `idx_requests_status`, and `idx_requests_component`.
- **Privacy**: Intentionally excludes patient names, MRNs, and clinical PHI.

### 3.6 `request_allocations`
Links a `blood_request` to specific `blood_units`, preserving full allocation history.
- **Primary Key**: `id`
- **Unique Keys**:
  - `allocation_code`
  - `uq_active_unit_allocation (active_unit_id)` — **Critical concurrency invariant** (see Section 4).
- **Foreign Keys**:
  - `request_id` -> `blood_requests(id)`
  - `blood_unit_id` -> `blood_units(id)`
  - `compatibility_rule_id` -> `compatibility_rules(id)` (`ON DELETE RESTRICT`)
  - `allocated_by_user_id` -> `app_users(id)`
- **Statuses**: `ALLOCATED` (added in V4), `RESERVED`, `DISPATCHED`, `RELEASED`, `CANCELLED`.
- **Stage 4 Additions (V4)**: Added nullable `allocated_by VARCHAR(120)` and `notes VARCHAR(500)`, indexed `allocated_at`, and updated `active_unit_id` so `'ALLOCATED'` rows are protected by `uq_active_unit_allocation`.

### 3.7 `audit_logs`
Records immutable operational history across entities.
- **Primary Key**: `id`
- **Foreign Keys**: `actor_user_id` -> `app_users(id)` (`ON DELETE SET NULL` if ever archived, though users are deactivated rather than deleted).
- **Fields**: `entity_type`, `entity_id`, `action`, `correlation_id`, `previous_state` (`JSON`), `new_state` (`JSON`), `details`, `created_at`.
- **Indexes**: `idx_audit_entity (entity_type, entity_id, created_at)`, `idx_audit_correlation (correlation_id)`.

## 4. Enforcing "At Most One Active Allocation Per Blood Unit"

A blood unit may have multiple historical allocations over time (for example, it was `RESERVED` for Request A, then `RELEASED` when Request A was cancelled, and later `RESERVED` for Request B). However, a unit must **never** be simultaneously `RESERVED` or `DISPATCHED` for two requests.

To enforce this at the database layer in MySQL 8+, `request_allocations` defines a `STORED` generated column:

```sql
active_unit_id BIGINT UNSIGNED GENERATED ALWAYS AS (
    IF(allocation_status IN ('ALLOCATED', 'RESERVED', 'DISPATCHED'), blood_unit_id, NULL)
) STORED,
UNIQUE KEY uq_active_unit_allocation (active_unit_id)
```

Because MySQL `UNIQUE` indexes permit multiple `NULL` values while rejecting duplicate non-`NULL` values:
- Historical rows (`RELEASED`, `CANCELLED`) evaluate `active_unit_id` to `NULL` and are retained indefinitely.
- Active rows (`ALLOCATED`, `RESERVED`, `DISPATCHED`) evaluate `active_unit_id` to `blood_unit_id`, making a second concurrent active allocation for the same unit impossible even if an application bug occurs.

## 5. Key Operational Scenarios Supported by the Schema

1. **Multi-unit & Partial Fulfillment**: A request with `units_requested = 5` can be linked to 2 `RESERVED` rows in `request_allocations` (`units_allocated = 2`, status `PARTIALLY_FULFILLED`), and receive 3 more units later when stock arrives.
2. **Unit Expiration**: Units whose `expiry_date < CURRENT_DATE` can be excluded by query predicates and transitioned to `EXPIRED` by an inventory maintenance service.
3. **Request Cancellation**: Cancelling a `PENDING` or `PARTIALLY_FULFILLED` request transitions its `RESERVED` allocations to `RELEASED` (setting `active_unit_id` to `NULL`) and returns the corresponding `blood_units` back to `AVAILABLE` inside one transaction.
4. **Quarantine / Unavailability**: Marking a unit `QUARANTINED` removes it from eligible `AVAILABLE` stock while preserving its history and audit log entry.
