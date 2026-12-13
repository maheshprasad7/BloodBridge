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
