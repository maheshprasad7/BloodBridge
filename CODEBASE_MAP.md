# BloodBridge — Beginner-Friendly Codebase Map

A complete guide to every layer, folder, important class, workflow, and design pattern in **BloodBridge** (`com.bloodbridge:bloodbridge`, Java 21 + JavaFX 21 + MySQL 8.4 + JDBC + Maven + JUnit 5), verified directly against the source code.

---

## 1. Complete Folder & File Structure

```text
C:\Desktop\BloodBridge
├── pom.xml                                  # Maven build config: Java 21, JavaFX 21.0.5, MySQL Connector/J 8.4.0, JUnit 5.11.4
├── README.md                                # Project setup & usage guide
├── DEVELOPMENT_LOG.md                       # Stage-by-stage development notes
├── CODEBASE_MAP.md                          # This complete codebase reference map
├── config/
│   ├── database.properties.example          # Safe template showing db.url / username / password keys
│   └── database.properties                  # Local git-ignored MySQL credentials (never committed)
├── database/
│   ├── schema.sql                           # Base Stage 1 schema (hospitals, app_users, compatibility_rules, blood_units, blood_requests, request_allocations, audit_logs)
│   ├── init_bloodbridge.sql                 # Repeatable local setup script combining V1–V4 schema setup
│   ├── migrations/
│   │   ├── V2__hospital_and_inventory.sql   # Stage 2 hospital address & blood_units alignment
│   │   ├── V3__blood_request_management.sql # Stage 3 request fields, indexes, and constraints
│   │   ├── V4__blood_matching_and_allocation.sql # Stage 4 allocation tracking columns & constraints
│   │   └── V5__donor_connection.sql         # Donors, donor_responses, donation_history & family request verification columns
│   ├── seed_demo.sql                        # Core academic demo dataset (Karnataka demo hospitals, units, requests, allocations, audit logs)
│   └── seed_donor_demo.sql                  # Repeatable Karnataka (Mysuru/Bengaluru) + Indian donor demo dataset
├── docs/
│   ├── PRODUCT_SCOPE.md                     # Feature scope & safety boundaries
│   ├── ARCHITECTURE.md                      # Layered architecture specification
│   └── DATABASE_DESIGN.md                   # Schema relationships & constraints guide
├── scripts/
│   └── setup-mysql.ps1                      # Interactive PowerShell script initializing MySQL & local config/database.properties
└── src/
    ├── main/
    │   ├── resources/styles/bloodbridge.css # Desktop UI CSS theme (navy sidebar, clean panels, status badges)
    │   └── java/com/bloodbridge/
    │       ├── common/exception/            # Custom RuntimeException hierarchy (8 classes)
    │       ├── domain/
    │       │   ├── enums/                   # BloodGroup, BloodComponent, InventoryStatus, RequestStatus, etc. (10 enums)
    │       │   └── model/                   # Entities, search filters, immutable summaries/views, EligibilityRuleConfiguration (14 classes/records)
    │       ├── application/service/         # Business logic services (7 services)
    │       ├── infrastructure/
    │       │   ├── database/                # DatabaseConfig, ConnectionFactory, JdbcConnectionFactory
    │       │   └── repository/              # 7 Repository interfaces + 7 JDBC implementations
    │       └── presentation/javafx/         # Launcher, AppContext, AppSession, AsyncTaskRunner, LoginView, MainShellView, UI helpers & 7 views
    └── test/java/com/bloodbridge/
        ├── application/service/             # 6 unit test classes (Hospital, Inventory, Request, Matching, DonorConnection, DemoData)
        ├── domain/model/                    # BloodUnitDomainTest
        ├── infrastructure/
        │   ├── database/                    # DatabaseConfigTest
        │   └── repository/                  # JdbcRepositoriesIntegrationTest (runs against live MySQL when env vars set)
        ├── presentation/javafx/             # UiPresentationSupportTest
        └── testdouble/                      # 7 InMemory*Repository classes used for fast, DB-free unit testing
```

---

## 2. The Four Architectural Layers

BloodBridge follows a **strict 4-layer architecture** so UI, business rules, and SQL never get mixed together:

| Layer | Package | Responsibility | Allowed Dependencies |
| :--- | :--- | :--- | :--- |
| **1. Presentation** | `com.bloodbridge.presentation.javafx` | Desktop windows, tables, dialogs, form validation, background task dispatch | Services (`application.service`), Domain models/enums, `AppContext` (never calls SQL directly) |
| **2. Application** | `com.bloodbridge.application.service` | Use cases, cross-entity validation, code generation, state workflows, orchestration | Domain models/enums + Repository **interfaces** (`infrastructure.repository`) |
| **3. Domain** | `com.bloodbridge.domain` | Core entities, enums, self-validation rules, value objects, match result records | Zero UI and zero SQL/JDBC imports |
| **4. Infrastructure** | `com.bloodbridge.infrastructure` | Loading DB settings, opening MySQL connections, executing parameterized SQL & JDBC transactions | Domain entities/enums + `java.sql.*` |
| *(Cross-cutting)* | `com.bloodbridge.common.exception` | Typed domain & infrastructure runtime exceptions | Standard Java only |

**Why this matters for viva:** Because services depend on **repository interfaces** (like `BloodUnitRepository`) instead of directly creating `JdbcBloodUnitRepository`, unit tests can plug in fast `InMemory*Repository` classes without needing MySQL running, while the real app plugs in JDBC repositories via `AppContext`.

---

## 3. How the Application Starts (Main Class → Dashboard)

1. **`BloodBridgeLauncher.main(String[] args)`** (`presentation.javafx`) calls `Application.launch(BloodBridgeApp.class, args)`. *(A separate non-`Application` launcher avoids JavaFX module launch issues across runtimes.)*
2. **`BloodBridgeApp.start(Stage stage)`** creates a single `AppContext` instance and calls `appContext.refreshConnection()`.
3. **`AppContext.refreshConnection()`** loads `DatabaseConfig`, opens a `JdbcConnectionFactory`, runs `SELECT 1` via `verifyConnectivity()`, and wires all 7 JDBC repositories + 7 application services.
4. **`BloodBridgeApp.showLogin()`** renders **`LoginView`** (demonstration operator name + role selector, plus a DB status banner and **Retry DB Check** button).
5. Clicking **Open Workspace** validates non-blank name/role via `AppSession` and invokes `BloodBridgeApp.showMainShell(session)`.
6. **`MainShellView.build()`** creates a fixed `BorderPane` layout: dark-navy left sidebar (7 page buttons + live clock + `DB: Connected` status + Sign Out / Exit) and switches the center pane via `navigateTo(Page)` — **defaulting immediately to `DashboardView`** (or whichever sidebar page you click).

---

## 4. How `AppContext` Connects Everything

[`AppContext.java`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/AppContext.java) is the **Composition Root** (manual Dependency Injection without Spring):

```text
DatabaseConfig.load() ──► JdbcConnectionFactory
                                 │
          ┌──────────────────────┼──────────────────────┐
          ▼                      ▼                      ▼
  7 Jdbc*Repositories   (passed into Services)   AsyncTaskRunner (2 daemon threads)
          │
          ▼
  HospitalService, BloodInventoryService, BloodRequestService,
  BloodMatchingService, DonorService, DonorConnectionService, DemoDataService
```

- **Eligibility configuration in `AppContext`**: `buildNonClinicalDemoConfig()` creates `EligibilityRuleConfiguration.unverifiedDemoConfiguration(rules, true)` for exact `(BloodGroup, BloodComponent)` pairs (`clinicallyValidated = false`). Every match still carries a mandatory unverified-demo warning banner and never infers cross-group rules.
- **No silent fake data**: If MySQL is unreachable, `databaseAvailable` becomes `false`, getters call `requireAvailable()` and throw `IllegalStateException`, and screens show a friendly error + **Retry** banner.

---

## 5. How Frontend ↔ Services ↔ Repositories ↔ MySQL Communicate

1. **Frontend → Service (`AsyncTaskRunner`)**:
   - Every view action wraps its service call in `appContext.getTaskRunner().run(backgroundWork, onSuccess, onError)`.
   - `AsyncTaskRunner` executes `backgroundWork` on a JavaFX `Task` inside a 2-thread daemon pool (`bloodbridge-ui-worker`), then delivers the result or exception back onto the **JavaFX Application Thread** (`setOnSucceeded` / `setOnFailed`).
   - Views pass caught `Throwable` errors into `UiFormatters.toUserFriendlyError(...)` to display human-readable red/yellow banners.
2. **Service → Repository Interface**:
   - Services enforce cross-entity business rules (e.g., `BloodInventoryService` checks `Hospital.isActive()` before calling `BloodUnitRepository.save(...)`) and never contain SQL strings.
3. **Repository Implementation → MySQL (`ConnectionFactory` + JDBC)**:
   - `Jdbc*Repository` classes receive `ConnectionFactory` in their constructor.
   - Each method acquires a fresh `Connection` with `try (Connection conn = connectionFactory.getConnection(); PreparedStatement ps = ...)` so connections/statements/result sets always auto-close.
   - Multi-table writes (`JdbcBloodAllocationRepository.allocateAtomically` and `JdbcDonorResponseRepository.confirmCompletedDonationAtomically`) disable auto-commit (`conn.setAutoCommit(false)`), execute conditional `UPDATE`s (`WHERE unit_status = 'AVAILABLE'` / `WHERE response_status = 'ACCEPTED'`), call `conn.commit()`, and roll back (`conn.rollback()`) on any failure.

---

## 6. How JDBC Connects to MySQL

1. [`DatabaseConfig.java`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/database/DatabaseConfig.java) resolves `db.url`, `db.username`, `db.password`, and `db.connectTimeoutSeconds`:
   - **Priority 1**: Environment variables (`BLOODBRIDGE_DB_URL`, `BLOODBRIDGE_DB_USER`, `BLOODBRIDGE_DB_PASSWORD`, `BLOODBRIDGE_DB_CONNECT_TIMEOUT_SECONDS`).
   - **Priority 2**: External file at `BLOODBRIDGE_DB_CONFIG` or default `config/database.properties` (git-ignored).
   - Validates `db.url` starts with `jdbc:mysql:` and masks passwords in `toString()`.
2. [`JdbcConnectionFactory.java`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/database/JdbcConnectionFactory.java) builds `Properties` (`user`, `password`, `connectTimeout` in ms) and calls `DriverManager.getConnection(config.url(), props)` using MySQL Connector/J `8.4.0`.
3. `db.url` uses `connectionTimeZone=LOCAL` so Java `LocalDateTime` values match your local system clock and MySQL `SYSTEM` timezone.

---

## 7. How the 7 Main Application Screens Are Connected

[`MainShellView.java`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/MainShellView.java) defines the `Page` enum in exact sidebar order and swaps the `BorderPane` center node on click (`navigateTo(Page)`), creating a fresh view that loads live data from MySQL:

1. **Dashboard** ([`DashboardView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/DashboardView.java)) → summarizes Hospitals + Inventory + Requests.
2. **Hospitals** ([`HospitalsView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/HospitalsView.java)) → manages hospital entities needed by Inventory, Requests, and Coordination.
3. **Blood Inventory** ([`InventoryView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/InventoryView.java)) → manages individual blood units consumed by Matching & Allocation.
4. **Blood Requests** ([`RequestsView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/RequestsView.java)) → creates Hospital (`VERIFIED`) or Patient Family (`PENDING_VERIFICATION`) requests.
5. **Donor Portal** ([`DonorPortalView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/DonorPortalView.java)) → shows verified active requests, allows volunteering (**I'm Willing to Donate**), withdrawal, profile registration/editing, **Load Demo Data**, and confirmed donation history.
6. **Donor Coordination** ([`DonorCoordinationView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/DonorCoordinationView.java)) → verifies/rejects family requests so they appear on Donor Portal, views volunteer responses (all requests or single request) with consent-gated contact visibility, progresses responses (`CONTACTED → ACCEPTED → COMPLETED`), and runs **Find Potential Donors**.
7. **Matching & Allocation** ([`MatchingAllocationView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/MatchingAllocationView.java)) → runs **Run Matching** (FEFO order), allocates selected units atomically via `BloodMatchingService`, and shows allocation history.

---

## 8. File-by-File Map of Important Java Classes

### A. Presentation Layer (`com.bloodbridge.presentation.javafx`)

| File | Responsibility | Important Methods / Members | Called By | Calls | Frontend / DB Connection |
| :--- | :--- | :--- | :--- | :--- | :--- |
| [`BloodBridgeLauncher`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/BloodBridgeLauncher.java) | JVM entry point | `main(String[])` | Maven `javafx:run` / JVM | `Application.launch(BloodBridgeApp.class)` | Starts JavaFX |
| [`BloodBridgeApp`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/BloodBridgeApp.java) | Primary `Stage` lifecycle & scene switching | `start()`, `showLogin()`, `showMainShell()`, `stop()` | JavaFX runtime | `AppContext`, `LoginView`, `MainShellView` | Owns `AppContext` & CSS |
| [`AppContext`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/AppContext.java) | Dependency container & DB status holder | `refreshConnection()`, `buildNonClinicalDemoConfig()`, service getters, `shutdown()` | `BloodBridgeApp`, all Views | `DatabaseConfig`, `JdbcConnectionFactory`, all Repos & Services | Wires frontend to MySQL |
| [`AppSession`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/AppSession.java) | Holds active demo operator name & role | `AppSession(name, role)`, `getOperatorName()`, `getRoleLabel()` | `LoginView`, `MainShellView`, `DonorCoordinationView`, `MatchingAllocationView` | `ValidationException` | UI session state only |
| [`AsyncTaskRunner`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/AsyncTaskRunner.java) | Background executor delivering callbacks to UI thread | `run(work, onSuccess, onError)`, `shutdown()` | All 7 Views + `LoginView` | `javafx.concurrent.Task`, `ExecutorService` | Keeps UI responsive during JDBC calls |
| [`LoginView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/LoginView.java) | Demo operator sign-in & DB retry check | `build()`, `updateConnectionBanner()` | `BloodBridgeApp` | `AppContext`, `AppSession`, `UiComponents` | Tests `AppContext.refreshConnection()` |
| [`MainShellView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/MainShellView.java) | Fixed sidebar shell & live clock | `Page` enum, `build()`, `navigateTo()`, `refreshDbStatusLabel()` | `BloodBridgeApp` | All 7 `view.*` classes, `UiComponents` | Hosts all screens |
| [`UiComponents`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/UiComponents.java) & [`UiFormatters`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/UiFormatters.java) | Shared banners, badges, live clock, date/enum formatters, error translator | `createBanner()`, `badgeColumn()`, `createLiveClockLabel()`, `toUserFriendlyError()` | All Views & `LoginView` | `BloodBridgeException` subclasses | Pure UI helpers |
| [`DashboardView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/DashboardView.java) | Live KPI cards, recent requests, blood group totals | `build()`, `loadSnapshot()`, `applySnapshot()` | `MainShellView` | `HospitalService`, `BloodInventoryService`, `BloodRequestService` | Reads live DB via 3 services |
| [`HospitalsView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/HospitalsView.java) | Hospital table, search, register/edit dialog, activate/deactivate | `build()`, `loadHospitals()`, `openHospitalDialog()`, `toggleHospitalStatus()` | `MainShellView` | `HospitalService` | Manages `hospitals` table |
| [`InventoryView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/InventoryView.java) | Unit inventory table, multi-filters, add/edit/quarantine/status | `build()`, `loadInventory()`, `openAddUnitDialog()`, `quarantineSelected()` | `MainShellView` | `BloodInventoryService`, `HospitalService` | Manages `blood_units` table |
| [`RequestsView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/RequestsView.java) | Request table, create Hospital/Family request, edit/cancel pending | `build()`, `loadRequests()`, `openCreateDialog()`, `cancelSelected()` | `MainShellView` | `BloodRequestService`, `HospitalService` | Manages `blood_requests` table |
| [`DonorPortalView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/DonorPortalView.java) | Donor selector, **Load Demo Data**, public request filters, **I'm Willing to Donate**, withdraw, history | `build()`, `loadInitialData()`, `loadDemoData()`, `openDonorDialog()`, `openVolunteerDialog()`, `withdrawSelectedResponse()` | `MainShellView` | `DonorService`, `DonorConnectionService`, `BloodRequestService`, `DemoDataService`, `HospitalService` | Reads/writes `donors`, `donor_responses`, `donation_history` |
| [`DonorCoordinationView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/DonorCoordinationView.java) | Review responses (all/per-request), contact masking, confirm donation, potential donor match, verify family requests | `build()`, `loadAllData()`, `reloadResponses()`, `runPotentialDonorMatch()`, `updateSelectedResponseStatus()`, `openConfirmDonationDialog()`, `verifySelectedFamilyRequest()` | `MainShellView` | `DonorConnectionService`, `BloodRequestService`, `HospitalService` | Coordinates `donor_responses`, `donation_history`, `blood_requests` |
| [`MatchingAllocationView`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/presentation/javafx/view/MatchingAllocationView.java) | FEFO matching UI, unit checkboxes, atomic allocation, allocation history | `build()`, `loadRequests()`, `runMatching()`, `allocateSelected()`, `loadAllocationHistory()` | `MainShellView` | `BloodMatchingService`, `BloodRequestService`, `HospitalService` | Writes `blood_units`, `request_allocations`, `blood_requests` |

---

### B. Application Layer (`com.bloodbridge.application.service`)

| File | Responsibility | Important Methods | Called By | Calls | DB Connection |
| :--- | :--- | :--- | :--- | :--- | :--- |
| [`HospitalService`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/application/service/HospitalService.java) | Hospital registration, uniqueness, search, status toggle | `registerHospital()`, `getAllHospitals()`, `searchHospitals()`, `updateHospital()`, `activateHospital()`, `deactivateHospital()` | Views, `DemoDataService`, Tests | `HospitalRepository`, `Hospital` | Via `HospitalRepository` |
| [`BloodInventoryService`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/application/service/BloodInventoryService.java) | Blood unit validation, expiry filtering, quarantine/status changes, computed stock totals | `addBloodUnit()`, `searchInventory()`, `quarantineUnit()`, `updateUnitStatus()`, `getInventorySummary(LocalDate)` | `DashboardView`, `InventoryView`, Tests | `BloodUnitRepository`, `HospitalRepository`, `BloodUnit` | Via `BloodUnitRepository` |
| [`BloodRequestService`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/application/service/BloodRequestService.java) | Hospital & family request creation, verification, public privacy DTOs, cancellation | `createRequest()`, `createFamilyRequest()`, `verifyRequest()`, `rejectRequestVerification()`, `getPublicVerifiedActiveRequests()`, `updateRequest()`, `cancelRequest()` | Views, `DemoDataService`, Tests | `BloodRequestRepository`, `HospitalRepository`, `BloodRequest` | Via `BloodRequestRepository` |
| [`BloodMatchingService`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/application/service/BloodMatchingService.java) | Exact eligibility check, FEFO unit sorting, atomic multi-unit allocation | `findMatchingUnits()`, `allocateUnits()`, `getAllocationsForRequest()` | `MatchingAllocationView`, Tests | `BloodRequestRepository`, `BloodUnitRepository`, `HospitalRepository`, `BloodAllocationRepository`, `EligibilityRuleConfiguration` | Transactional via `BloodAllocationRepository` |
| [`DonorService`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/application/service/DonorService.java) | Donor profile registration, email uniqueness, updates, availability | `registerDonor()`, `getAllDonors()`, `updateDonorProfile()`, `updateAvailability()` | `DonorPortalView`, `DemoDataService`, Tests | `DonorRepository`, `Donor` | Via `DonorRepository` |
| [`DonorConnectionService`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/application/service/DonorConnectionService.java) | Donor city-priority matching, volunteering, withdrawal, consent/role contact masking, donation confirmation | `findPotentialDonorsForRequest()`, `volunteerToDonate()`, `withdrawResponse()`, `getResponsesForRequest()`, `getAllResponses()`, `updateResponseByHospital()`, `confirmCompletedDonation()` | `DonorPortalView`, `DonorCoordinationView`, `DemoDataService`, Tests | `DonorRepository`, `DonorResponseRepository`, `DonationHistoryRepository`, `BloodRequestRepository`, `HospitalRepository`, `EligibilityRuleConfiguration` | Atomic completion via `DonorResponseRepository` |
| [`DemoDataService`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/application/service/DemoDataService.java) | Idempotent Karnataka demo dataset loader | `loadDemoData()` returning `DemoLoadResult` | `DonorPortalView` (**Load Demo Data**), `DemoDataServiceTest` | `HospitalService`, `DonorService`, `BloodRequestService`, `DonorConnectionService`, Repositories | Persists via services |

---

### C. Domain Layer (`com.bloodbridge.domain.model` & `domain.enums`)

**Entities & Rule Models (`domain.model`):**
- [`Hospital`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/domain/model/Hospital.java): Validates address/city/email/phone regex, coordinates, `activate()`/`deactivate()`.
- [`BloodUnit`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/domain/model/BloodUnit.java): Enforces collection/expiry date rules, `isExpiredAsOf(LocalDate)`, `isAvailableAsOf(LocalDate)`, `quarantine(reason)`, `transitionStatus(...)`.
- [`BloodRequest`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/domain/model/BloodRequest.java): Factory `familyRequest(...)`, `verify(...)`, `rejectVerification(...)`, `isPubliclyVisibleToDonors()`, `applyFulfilledUnits(...)`, `cancel()`.
- [`BloodAllocation`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/domain/model/BloodAllocation.java): Links allocation code, `requestId`, `bloodUnitId`, `allocatedAt`, `allocatedBy`, `notes`.
- [`Donor`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/domain/model/Donor.java): Validates donor email/phone regex and non-future `lastDonationDate`.
- [`DonorResponse`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/domain/model/DonorResponse.java): Enforces volunteer state lifecycle (`PENDING → CONTACTED / ACCEPTED / DECLINED / WITHDRAWN`, `ACCEPTED → COMPLETED`).
- [`DonationHistoryRecord`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/domain/model/DonationHistoryRecord.java): Immutable record of a hospital-confirmed donation.
- [`EligibilityRuleConfiguration`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/domain/model/EligibilityRuleConfiguration.java): Registry with `unconfigured()`, `withValidatedRules(...)`, `unverifiedDemoConfiguration(..., boolean)` and `evaluate(BloodGroup, BloodComponent)`.

**DTOs, Criteria & Results (`domain.model`):** `InventorySearchCriteria`, `InventorySummary`, `RequestSearchCriteria`, `BloodMatchResult` (contains `MatchedUnit`), `DonorMatchResult` (contains `MatchedDonorCandidate`), `DonorPublicRequestView` (hides family PII), `HospitalDonorResponseView` (carries masked or revealed donor contacts).

**Enums (`domain.enums`):** `BloodGroup` (8 groups + `dbCode()` / `displayLabel()`), `BloodComponent` (5 components + `dbCode()`), `HospitalType`, `InventoryStatus`, `RequestPriority` (maps UI `NORMAL`/`URGENT`/`EMERGENCY` cleanly to SQL enum `STANDARD`/`HIGH`/`CRITICAL`), `RequestSource` (`HOSPITAL`, `PATIENT_FAMILY`), `RequestStatus`, `RequestVerificationStatus`, `DonorAvailabilityStatus`, `DonorResponseStatus` (with `canTransitionTo(...)` & `isActive()`).

---

### D. Infrastructure & Exception Layers

**Database (`com.bloodbridge.infrastructure.database`):**
- [`DatabaseConfig`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/database/DatabaseConfig.java) — immutable config record/class reading env vars + `config/database.properties`.
- [`ConnectionFactory`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/database/ConnectionFactory.java) (interface) → implemented by [`JdbcConnectionFactory`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/database/JdbcConnectionFactory.java).

**Repositories (`com.bloodbridge.infrastructure.repository`):**
1. [`HospitalRepository`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/repository/HospitalRepository.java) → `JdbcHospitalRepository` (`hospitals` table)
2. [`BloodUnitRepository`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/repository/BloodUnitRepository.java) → `JdbcBloodUnitRepository` (`blood_units` table)
3. [`BloodRequestRepository`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/repository/BloodRequestRepository.java) → `JdbcBloodRequestRepository` (`blood_requests` table)
4. [`BloodAllocationRepository`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/repository/BloodAllocationRepository.java) → `JdbcBloodAllocationRepository` (atomic transaction across `blood_units`, `request_allocations`, `blood_requests`)
5. [`DonorRepository`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/repository/DonorRepository.java) → `JdbcDonorRepository` (`donors` table)
6. [`DonorResponseRepository`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/repository/DonorResponseRepository.java) → `JdbcDonorResponseRepository` (`donor_responses` + atomic transaction updating `donor_responses`, `donation_history`, and `donors.last_donation_date`)
7. [`DonationHistoryRepository`](file:///C:/Desktop/BloodBridge/src/main/java/com/bloodbridge/infrastructure/repository/DonationHistoryRepository.java) → `JdbcDonationHistoryRepository` (`donation_history` table)

**Exceptions (`com.bloodbridge.common.exception`):**
`BloodBridgeException` *(extends `RuntimeException`)* is the parent of:
- `ValidationException`
- `BusinessRuleException` *(parent of `InvalidStateTransitionException`)*
- `DuplicateEntityException`
- `EntityNotFoundException`
- `ConfigurationException`
- `DatabaseException`

---

## 9. Feature-to-File Mapping

| Feature | UI Screen | Application Service | Domain Entities / Enums | JDBC Persistence |
| :--- | :--- | :--- | :--- | :--- |
| **Hospital Registry** | `HospitalsView` | `HospitalService` | `Hospital`, `HospitalType` | `JdbcHospitalRepository` (`hospitals`) |
| **Unit Inventory & Quarantine** | `InventoryView` | `BloodInventoryService` | `BloodUnit`, `InventoryStatus`, `InventorySummary` | `JdbcBloodUnitRepository` (`blood_units`) |
| **Requests & Family Verification** | `RequestsView`, `DonorCoordinationView` | `BloodRequestService` | `BloodRequest`, `RequestSource`, `RequestVerificationStatus` | `JdbcBloodRequestRepository` (`blood_requests`) |
| **FEFO Matching & Allocation** | `MatchingAllocationView` | `BloodMatchingService` | `BloodMatchResult`, `BloodAllocation`, `EligibilityRuleConfiguration` | `JdbcBloodAllocationRepository` (`request_allocations` + `blood_units` + `blood_requests`) |
| **Donor Volunteering & History** | `DonorPortalView` | `DonorService`, `DonorConnectionService` | `Donor`, `DonorResponse`, `DonationHistoryRecord` | `JdbcDonorRepository`, `JdbcDonorResponseRepository`, `JdbcDonationHistoryRepository` |
| **Coordinator Review & Consent Masking** | `DonorCoordinationView` | `DonorConnectionService` | `HospitalDonorResponseView`, `DonorMatchResult` | `JdbcDonorResponseRepository` (`donor_responses` + `donation_history`) |
| **Repeatable Demo Seeding** | `DonorPortalView` (**Load Demo Data**) | `DemoDataService` | `Hospital`, `Donor`, `BloodRequest`, `DonorResponse` | All demo-related JDBC repositories + `database/seed_donor_demo.sql` |

---

## 10. Key Design Patterns & Java Concepts Used

1. **Layered Architecture + Dependency Inversion**: Services program against `Repository` interfaces (`HospitalRepository`, etc.), letting `AppContext` inject JDBC implementations in production and `src/test/java/.../testdouble/InMemory*Repository` in unit tests.
2. **Manual Dependency Injection (Composition Root)**: `AppContext` wires all dependencies in one place without needing Spring Boot.
3. **Repository & DAO Pattern**: Keeps every `PreparedStatement`, `ResultSet` mapping, and `SQLException` inside `infrastructure.repository`.
4. **Immutable Value Objects / Java `record`s**: Used heavily for DTOs, search criteria, and results (`InventorySearchCriteria`, `InventorySummary`, `BloodMatchResult.MatchedUnit`, `DonorPublicRequestView`, `HospitalDonorResponseView`, `DemoLoadResult`, `EligibilityRuleConfiguration.EligibilityRule`).
5. **Domain State Machine + Enum Behavior**: `BloodUnit`, `BloodRequest`, and `DonorResponse` encapsulate legal state transitions (`DonorResponseStatus.canTransitionTo(...)`) so invalid workflow jumps fail cleanly with `InvalidStateTransitionException`.
6. **JDBC Transactions + Optimistic / Conditional Guards**: `allocateAtomically(...)` and `confirmCompletedDonationAtomically(...)` disable auto-commit, perform conditional `WHERE` checks, and commit/roll back all affected tables together, backed by MySQL generated-column unique indexes (`active_unit_id`, `active_donor_id`/`active_request_id`).
7. **Deterministic `Clock` Injection**: Services accept `java.time.Clock` so unit tests control dates/expiries without flakiness while production uses `Clock.systemDefaultZone()`.
8. **Background Concurrency in JavaFX**: `AsyncTaskRunner` prevents slow database queries from freezing UI rendering using `javafx.concurrent.Task` + `ExecutorService`.
