# BloodBridge — Software Architecture

## 1. Architectural Style

BloodBridge follows a **strict Layered Architecture** built with Core Java 21, JDBC, MySQL 8+, and (in later stages) JavaFX. No heavyweight frameworks (such as Spring Boot, Hibernate, or JPA) are used so that dependency management, SQL execution, transaction boundaries, and concurrency control remain explicit and observable.

```
+-------------------------------------------------------+
|             Presentation Layer (JavaFX)               |
|  com.bloodbridge.presentation.javafx                  |
+-------------------------------------------------------+
                           |
                           v
+-------------------------------------------------------+
|                  Application Layer                    |
|  com.bloodbridge.application.service                  |
+-------------------------------------------------------+
                 |                       |
                 v                       v
+-------------------------------+  +--------------------+
|         Domain Layer          |  | Infrastructure     |
|  com.bloodbridge.domain.*     |  | (Interfaces/Impls) |
|  - model                      |  | - repository       |
|  - enums                      |  | - database         |
+-------------------------------+  +--------------------+
                 ^                       |
                 +-----------------------+
                 (implements / maps domain)

Shared Cross-Cutting: com.bloodbridge.common.exception
```

## 2. Layer Responsibilities & Dependency Rules

### 2.1 `com.bloodbridge.domain`
- **Subpackages**:
  - `com.bloodbridge.domain.model`: Core business entities and value objects (`Hospital`, `BloodUnit`, `InventorySearchCriteria`, `InventorySummary`, `BloodRequest`, `RequestSearchCriteria`, `BloodMatchResult`, `BloodAllocation`, `EligibilityRuleConfiguration`).
  - `com.bloodbridge.domain.enums`: Strongly typed domain enumerations (`BloodGroup`, `BloodComponent`, `InventoryStatus`, `HospitalType`, `RequestPriority`, `RequestStatus`).
- **Responsibilities**:
  - Encapsulate state, domain invariants, and validation rules (e.g., `expiryDate > collectionDate`, controlled-date expiry checks, `InventoryStatus` state transitions, hospital contact/email validation, `BloodRequest` pending-only edits/cancellations and fulfillment status derivation, explicit clinical eligibility gate).
  - Map cleanly between Java enum names (`A_POSITIVE`, `PACKED_RED_CELLS`, `NORMAL`) and Stage 1 MySQL ENUM codes (`A_POS`, `PACKED_RBC`, `STANDARD`) via explicit `dbCode` mappings.
  - Remain completely independent of JDBC, SQL, and JavaFX.

### 2.2 `com.bloodbridge.application`
- **Subpackages**:
  - `com.bloodbridge.application.service`: Use-case orchestration (`HospitalService`, `BloodInventoryService`, `BloodRequestService`, `BloodMatchingService`).
- **Responsibilities**:
  - Coordinate domain objects and repository interfaces (`HospitalRepository`, `BloodUnitRepository`, `BloodRequestRepository`, `BloodAllocationRepository`).
  - Enforce cross-entity business rules (active hospital checks, FEFO matching without broadening blood group/component, partial & full allocation validation, controlled `Clock` injection).
  - Delegate multi-table atomic allocation updates to `BloodAllocationRepository.allocateAtomically(...)`.
  - Never depend on JavaFX UI classes or raw `java.sql` types directly.
  - Define transaction boundaries for multi-step operations in upcoming allocation stages.
  - Never depend on JavaFX UI classes or raw `java.sql` types directly.

### 2.3 `com.bloodbridge.infrastructure`
- **Subpackages**:
  - `com.bloodbridge.infrastructure.database`: External configuration loading (`DatabaseConfig`), JDBC connection creation (`ConnectionFactory`), and future transaction management utilities.
  - `com.bloodbridge.infrastructure.repository`: Repository interfaces and JDBC implementations using `PreparedStatement` and explicit `ResultSet` mapping.
- **Responsibilities**:
  - Execute parameterized SQL queries (`PreparedStatement` only, preventing SQL injection).
  - Manage JDBC connections, commits, rollbacks, and row-level locking (`SELECT ... FOR UPDATE`).
  - Translate `SQLException` failures into meaningful application/infrastructure exceptions.

### 2.4 `com.bloodbridge.presentation`
- **Subpackages**:
  - `com.bloodbridge.presentation.javafx`: JavaFX `Application` entry point (`BloodBridgeApp`, `BloodBridgeLauncher`), `AppContext` composition root, `AsyncTaskRunner` (daemon executor + `javafx.concurrent.Task` keeping JDBC calls off the FX Application Thread), `LoginView`, `MainShellView`, `UiComponents`, and `UiFormatters`.
  - `com.bloodbridge.presentation.javafx.view`: Single-window workspace screens (`DashboardView`, `HospitalsView`, `InventoryView`, `RequestsView`, `MatchingAllocationView`).
- **Responsibilities**:
  - Render views, validate form inputs, show explicit confirmation dialogs for destructive actions, and invoke `application.service` operations asynchronously.
  - Display clear, honest error states when the database is unreachable or when clinical eligibility rules are not configured.
  - **Strict rule**: UI views must never contain SQL, JDBC calls, or allocation business logic.

### 2.5 `com.bloodbridge.common`
- **Subpackages**:
  - `com.bloodbridge.common.exception`: Base and domain-neutral exceptions such as `BloodBridgeException`, `ConfigurationException`, `DatabaseException`, `ValidationException`, `DuplicateEntityException`, `EntityNotFoundException`, `InvalidStateTransitionException`, and `BusinessRuleException`.
- **Note on Package Refinement**: Database configuration classes live under `com.bloodbridge.infrastructure.database` rather than `common` so that JDBC and database-specific properties remain encapsulated within the infrastructure layer.

## 3. Key Engineering Decisions

### 3.1 Unit-Level Inventory vs. Aggregate Quantities
Storing only a numeric stock count per hospital/blood group fails when units expire on different dates, enter quarantine, or get reserved by competing requests. Representing each blood unit as its own row allows:
- **FEFO (First-Expired, First-Out)** allocation to reduce wastage.
- **Full traceability** from donor unit to allocation to final status.
- **Derived availability**: Available stock is computed from eligible `AVAILABLE`, non-expired rows rather than manually maintained counters that can drift under concurrency.

### 3.2 Preventing Double Allocation
When two concurrent allocation runs inspect the same unit, application-level checks alone are insufficient (check-then-act race condition). BloodBridge combines three layers of protection:
1. **Database Transaction (`READ COMMITTED` / `REPEATABLE READ`)** wrapping candidate selection, reservation insertion, unit status update, and request update.
2. **Pessimistic Row Locking (`SELECT ... FOR UPDATE`)** on candidate `blood_units` rows (and `SKIP LOCKED` where appropriate in MySQL 8+).
3. **Schema-Level Partial Unique Constraint** on `request_allocations` ensuring a `blood_unit_id` can appear in at most one active (`RESERVED` or `DISPATCHED`) allocation at any time.

### 3.3 Configurable, Traceable Compatibility Rules
Rather than embedding unverified transfusion compatibility logic in Java `if/switch` statements, compatibility is modeled as versioned, component-specific rows in `compatibility_rules` with `source_reference` and verification metadata. Every allocation records the `compatibility_rule_id` used.

### 3.4 Configuration & Credential Hygiene
Database settings (`db.url`, `db.username`, `db.password`, etc.) are never hardcoded in Java source. `DatabaseConfig` resolves configuration from environment variables (`BLOODBRIDGE_DB_*`) first and falls back to an external properties file (`BLOODBRIDGE_DB_CONFIG` or local `config/database.properties`, which is git-ignored). Only `config/database.properties.example` with placeholders is committed.
