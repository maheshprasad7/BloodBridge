# BloodBridge — Development Log

## Stage 1 — Engineering Foundation
- Established strict layered architecture (`domain`, `application`, `infrastructure`, `presentation`, `common`).
- Designed MySQL 8+ schema (`database/schema.sql`) with 7 normalized InnoDB tables, foreign keys, and active-allocation uniqueness enforcement via a `STORED` generated column (`active_unit_id`).
- Created externalized `DatabaseConfig` (environment variables + git-ignored `config/database.properties`) and `JdbcConnectionFactory`.
- Verified Maven build (`mvn clean test`, 7 tests in `DatabaseConfigTest` passing).

## Stage 2 — Hospital Management & Blood Inventory Backend
### Implemented Capabilities
- **Database Migration (`database/migrations/V2__hospital_and_inventory.sql`)**:
  - Added `address` column to `hospitals`, defaulted `hospital_type`/`latitude`/`longitude`, and added `uq_hospitals_email` and `uq_hospitals_name_city_postal` uniqueness constraints while preserving existing Stage 1 rows.
  - Expanded `blood_units.unit_status` ENUM to include `ALLOCATED` and `UNAVAILABLE` alongside Stage 1 statuses, and added `idx_units_hospital_group_component`.
- **Custom Exceptions (`com.bloodbridge.common.exception`)**:
  - Added `DuplicateEntityException`, `EntityNotFoundException`, `InvalidStateTransitionException`, and `BusinessRuleException`.
- **Domain Enums & Models (`com.bloodbridge.domain.*`)**:
  - `BloodGroup`, `BloodComponent`, `InventoryStatus` (with `EnumMap`-backed allowed state transition rules), `HospitalType`.
  - `Hospital`, `BloodUnit`, `InventorySearchCriteria`, and `InventorySummary` (derived strictly from individual `BloodUnit` records rather than mutable aggregate counters).
- **JDBC Repositories (`com.bloodbridge.infrastructure.repository`)**:
  - `HospitalRepository` & `JdbcHospitalRepository` (`save`, `findById`, `findByCode`, `findByEmail`, `existsByNameCityPostal`, `findAll`, `search`, `update`, `updateStatus`).
  - `BloodUnitRepository` & `JdbcBloodUnitRepository` (`save`, `findById`, `findByUnitId`, `findByHospital`, `findByBloodGroup`, `findByComponent`, `findByStatus`, `search`, `findAvailableInventory`, `update`, `updateStatus`, `getInventorySummary`).
- **Application Services (`com.bloodbridge.application.service`)**:
  - `HospitalService` (registration, duplicate detection, search, update, activation/deactivation preserving inventory).
  - `BloodInventoryService` (controlled `Clock` injection for repeatable expiry verification, hospital existence/active checks, unit-ID uniqueness, filtered search, validated status transitions, and unit-derived inventory summaries).
- **Automated Tests**:
  - Unit tests using simple in-memory test doubles (`InMemoryHospitalRepository`, `InMemoryBloodUnitRepository`) for `HospitalServiceTest`, `BloodInventoryServiceTest`, and `BloodUnitDomainTest`.
  - Isolated JDBC integration test (`JdbcRepositoriesIntegrationTest`, `@Tag("integration")`) gated by `BLOODBRIDGE_TEST_DB_URL`.

## Stage 3 — Blood Request Management
### Implemented Capabilities
- **Database Migration (`database/migrations/V3__blood_request_management.sql`)**:
  - Altered existing `blood_requests` table non-destructively (preserving Stage 1/2 rows and `request_allocations` foreign key): made `requested_by_user_id` and `needed_by` nullable, expanded `urgency_level` to support `NORMAL`, `URGENT`, and `EMERGENCY`, added `reason VARCHAR(500) NULL`, and added indexes for blood group, component, priority, and status.
- **Domain Enums & Models (`com.bloodbridge.domain.*`)**:
  - `RequestPriority` (`NORMAL`, `URGENT`, `EMERGENCY`) with Stage 1 backward-compatible `fromDbCode` mapping.
  - `RequestStatus` (`PENDING`, `PARTIALLY_FULFILLED`, `FULFILLED`, `CANCELLED`).
  - `BloodRequest` (mandatory field validation, quantity bounds, pending-only updates/cancellations, automatic status derivation from `fulfilledUnits`) and `RequestSearchCriteria`.
- **JDBC Repository (`com.bloodbridge.infrastructure.repository`)**:
  - `BloodRequestRepository` & `JdbcBloodRequestRepository` (`save`, `findById`, `findByRequestCode`, `findAll`, `findByHospital`, `search`, `update`, `updateFulfilledUnits`, `countRequestsInYear`).
- **Application Service (`com.bloodbridge.application.service`)**:
  - `BloodRequestService` (`createRequest`, `getRequestById`, `getRequestByCode`, `getAllRequests`, `getRequestsByHospital`, `searchRequests`, `getRequestStatus`, `updateRequest`, `cancelRequest`, and simulated pre-Stage-4 `updateFulfilledUnits`).
- **Automated Tests & Known Limitations**:
  - Added `InMemoryBloodRequestRepository`, `BloodRequestServiceTest`, and `blood_requests` coverage inside `JdbcRepositoriesIntegrationTest`.
  - Known limitation: `updateFulfilledUnits` is a simulated/manual status update until Stage 4 introduces inventory allocation and compatibility matching.

## Stage 4 — Basic Blood Matching & Allocation
### Implemented Capabilities
- **Database Migration (`database/migrations/V4__blood_matching_and_allocation.sql`)**:
  - Altered `request_allocations` non-destructively: added `'ALLOCATED'` to `allocation_status`, updated `active_unit_id` generated column so `uq_active_unit_allocation` prevents duplicate active allocations for any `ALLOCATED` unit, added `allocated_by` (`VARCHAR(120)`), `notes` (`VARCHAR(500)`), and `idx_allocations_allocated_at`.
- **Domain Models (`com.bloodbridge.domain.model`)**:
  - `EligibilityRuleConfiguration`: Safe-by-default exact-match eligibility gate requiring explicitly configured, clinically validated rules; unconfigured or unverified demo configs return zero allocatable units with a clinical verification notice.
  - `BloodMatchResult`: Immutable matching summary displaying request details, remaining required quantity, eligible unit count, FEFO-sorted `MatchedUnit` items (earliest expiry date first), and eligibility status message.
  - `BloodAllocation`: Allocation history entity linking `requestId`, `bloodUnitId`, `allocationCode`, `allocatedAt`, `allocatedBy`, and `notes`.
- **JDBC Repository & Transaction Handling (`com.bloodbridge.infrastructure.repository`)**:
  - `BloodAllocationRepository` & `JdbcBloodAllocationRepository`: `allocateAtomically(...)` disables auto-commit (`setAutoCommit(false)`), executes conditional `UPDATE blood_units ... WHERE unit_status = 'AVAILABLE' AND expiry_date >= ?`, inserts `request_allocations` records, conditionally updates `blood_requests` fulfilled count & status, commits only on full success, rolls back on any error, and restores `autoCommit` in `finally`.
- **Matching & Allocation Service (`com.bloodbridge.application.service`)**:
  - `BloodMatchingService`: `findMatchingUnits(long requestId)` (exact blood group/component, excludes expired/quarantined/reserved/allocated/unavailable units and inactive hospitals, FEFO `Comparator` sorting) and `allocateUnits(...)` (partial & full allocation, prevents over-allocation, duplicate unit allocation, cancelled/fulfilled requests).
- **Automated Tests & Known Limitations**:
  - Added `InMemoryBloodAllocationRepository`, `BloodMatchingServiceTest`, and transactional allocation coverage in `JdbcRepositoriesIntegrationTest`.
  - Known limitation: Matches exact `(BloodGroup, BloodComponent)` labels only when clinically validated configuration is provided; cross-group compatibility and clinical transfusion sign-off remain outside prototype scope.

## Stage 5 — JavaFX Desktop User Interface
### Implemented Capabilities
- **Build & Launch Configuration (`pom.xml`)**:
  - Added `javafx-maven-plugin:0.0.8` targeting `com.bloodbridge.presentation.javafx.BloodBridgeApp` (`mvn javafx:run`), plus `BloodBridgeLauncher`.
- **Desktop Shell & Styling (`com.bloodbridge.presentation.javafx`, `styles/bloodbridge.css`)**:
  - `AppContext`: Wires JDBC repositories and services (`HospitalService`, `BloodInventoryService`, `BloodRequestService`, `BloodMatchingService`) with safe-by-default `EligibilityRuleConfiguration.unconfigured()` and honest offline error reporting (never substitutes fake data).
  - `AsyncTaskRunner`: Executes backend/JDBC work on daemon threads using `javafx.concurrent.Task` so the JavaFX Application Thread never blocks.
  - `LoginView`: Demonstration operator sign-in screen (explicitly labeled non-production demo mode) with DB connectivity check/retry.
  - `MainShellView`: Hospital operations shell with fixed dark navy sidebar, active-page highlighting, single-window center view switching, DB status indicator, sign-out, and exit.
- **Operational Screens (`com.bloodbridge.presentation.javafx.view`)**:
  - `DashboardView`: Live active hospitals, available units, pending/partially fulfilled counts, recent requests table, and blood-group summary table.
  - `HospitalsView`: Search, table view, registration/edit dialog, and activate/deactivate confirmation.
  - `InventoryView`: Multi-filter inventory view, add/edit unit dialogs, mandatory-reason quarantine, and validated status transitions.
  - `RequestsView`: Filter/search requests, create/edit pending requests, view details, and cancel pending requests with confirmation.
  - `MatchingAllocationView`: Select request, run `BloodMatchingService.findMatchingUnits`, inspect FEFO-sorted units & clinical eligibility notice, check units, allocate via `BloodMatchingService.allocateUnits`, and inspect allocation history.
- **Tests & Known Limitations**:
  - Added `UiPresentationSupportTest` covering session validation, formatters, friendly error translation, and `AppContext` offline safety.
  - Known limitation: Interactive CRUD/matching/allocation UI flows require a live MySQL 8+ server with `schema.sql` and `V2`–`V4` applied.

## Donor Connection Extension
### Implemented Capabilities
- **Database Migration (`database/migrations/V5__donor_connection.sql`)**:
  - Added `donors`, `donor_responses` (with `uq_active_donor_request_response` generated-column unique constraint preventing duplicate active volunteer offers), and `donation_history` (with `uq_donation_response_id`).
  - Extended `blood_requests` non-destructively with `request_source`, `verification_status`, `location_city`, `submitted_by_name`, `submitted_by_contact`, `verified_by`, `verified_at`, and `verification_notes`.
- **Domain & Service Layer**:
  - Added `Donor`, `DonorResponse`, `DonorPublicRequestView`, `DonorMatchResult`, `HospitalDonorResponseView`, `DonationHistoryRecord`, and enums (`DonorAvailabilityStatus`, `RequestSource`, `RequestVerificationStatus`, `DonorResponseStatus`).
  - Added `DonorService`, `DonorConnectionService`, and family-request verification/public-feed support in `BloodRequestService`.
  - Preserved strict safety & privacy rules: no unvalidated clinical matching, donor contact details masked unless consent & hospital role hold, and donation history recorded only on atomic hospital confirmation of an `ACCEPTED` response.
- **JavaFX UI**:
  - Added `DonorPortalView` (profile management, verified request dashboard, "I'm willing to donate", response withdrawal, confirmed donation history) and `DonorCoordinationView` (family request verification queue, response coordination, completed donation confirmation, and smart donor matching).
  - Updated `RequestsView` to display source/location/verification and support family request submissions.
