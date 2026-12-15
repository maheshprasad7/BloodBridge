# BloodBridge 

> **Safety Notice:** BloodBridge is an educational software engineering prototype designed to explore multi-hospital resource coordination, transactional concurrency control, and clean layered Java architecture. It is **not** clinically validated and must never be used for real-world medical or transfusion decisions.

## 1. Project Overview

BloodBridge coordinates limited blood inventory across multiple hospitals and blood banks. The core engineering challenge is reliably identifying eligible stock, prioritizing competing requests, supporting partial fulfillment, and preventing double allocation of individual blood units under concurrent access.

For detailed scope and architecture notes, see:
- [Product Scope](docs/PRODUCT_SCOPE.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Database Design](docs/DATABASE_DESIGN.md)

## 2. Technology Stack

- **Language:** Java 21 (Core Java)
- **Desktop UI (planned):** JavaFX 21
- **Database:** MySQL 8.0+ (InnoDB)
- **Connectivity:** JDBC (`mysql-connector-j`, `PreparedStatement`, explicit transactions — no JPA/Hibernate/Spring)
- **Build Tool:** Apache Maven
- **Testing:** JUnit 5

## 3. Architecture Overview

BloodBridge uses a strict layered architecture under `com.bloodbridge`:
- `domain.model` & `domain.enums` — Pure business entities, value objects, and enums (no SQL or JavaFX dependencies).
- `application.service` — Business orchestration, allocation logic, and transaction boundaries.
- `infrastructure.database` & `infrastructure.repository` — Externalized DB configuration, JDBC connections, `PreparedStatement` repositories, and locking.
- `presentation.javafx` — Thin JavaFX desktop views/controllers (delegates to application services; never executes SQL).
- `common.exception` — Shared application and validation exception hierarchy.

## 4. Prerequisites

- **JDK 21** (Temurin / OpenJDK 21+)
- **Apache Maven 3.9+**
- **MySQL Server 8.0+** (and `mysql` CLI or MySQL Workbench)

## 5. Database Setup Instructions

### Recommended (Repeatable & Idempotent Setup)
Run the local PowerShell helper (prompts securely for your MySQL password without echoing or committing it, applies `database/init_bloodbridge.sql`, optionally loads synthetic demo data, and writes untracked `config/database.properties`):
```powershell
.\scripts\setup-mysql.ps1
```

Or run the repeatable SQL scripts manually:
```bash
mysql -u root -p < database/init_bloodbridge.sql
mysql -u root -p bloodbridge < database/migrations/V5__donor_connection.sql
mysql -u root -p < database/seed_demo.sql
```

### Manual Step-by-Step Alternative
1. Create the base schema by running `database/schema.sql` against MySQL 8+:
   ```bash
   mysql -u root -p < database/schema.sql
   ```

2. Apply Stage 2–5 migrations to the `bloodbridge` database:
   ```bash
   mysql -u root -p bloodbridge < database/migrations/V2__hospital_and_inventory.sql
   mysql -u root -p bloodbridge < database/migrations/V3__blood_request_management.sql
   mysql -u root -p bloodbridge < database/migrations/V4__blood_matching_and_allocation.sql
   mysql -u root -p bloodbridge < database/migrations/V5__donor_connection.sql
   ```

3. Optionally load synthetic demonstration data (no clinical compatibility rules or patient PII):
   ```bash
   mysql -u root -p < database/seed_demo.sql
   ```

4. Configure database credentials **outside** version control using either:
   - **Option A — External properties file:**
     Copy `config/database.properties.example` to `config/database.properties` (git-ignored) and replace the placeholder values.
   - **Option B — Environment variables** (override file properties if both are set):
     - `BLOODBRIDGE_DB_URL`
     - `BLOODBRIDGE_DB_USER`
     - `BLOODBRIDGE_DB_PASSWORD`
     - `BLOODBRIDGE_DB_CONNECT_TIMEOUT_SECONDS` (optional, default `5`)
     - `BLOODBRIDGE_DB_CONFIG` (optional path to an alternate properties file)

## 6. Maven Build & Test Instructions

Compile and run all unit tests (no database required; integration tests are skipped unless `BLOODBRIDGE_TEST_DB_URL` is set):
```bash
mvn clean test
```

Run JDBC integration tests against an **isolated** test database (ensure `schema.sql` and migrations `V2`–`V4` are applied to the test database first):
```powershell
$env:BLOODBRIDGE_TEST_DB_URL="jdbc:mysql://localhost:3306/bloodbridge_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:BLOODBRIDGE_TEST_DB_USER="bloodbridge_test_user"
$env:BLOODBRIDGE_TEST_DB_PASSWORD="your_test_password"
mvn test
```

Package without running integration tests:
```bash
mvn clean package
```

## 7. Launching the JavaFX Desktop Application

1. Ensure JDK 21, Maven 3.9+, and MySQL 8+ (with `schema.sql` and migrations `V2`–`V4` applied) are ready, and configure `config/database.properties` or `BLOODBRIDGE_DB_*` environment variables.
2. Launch the desktop UI from PowerShell:
```powershell
mvn javafx:run
```
If MySQL is offline or unconfigured, the desktop app still launches safely, displays a connection error banner with setup instructions, and provides a retry action without substituting fake sample data.

## 7. Project Structure

```text
BloodBridge/
├── config/
│   └── database.properties.example
├── database/
│   ├── migrations/
│   │   ├── V2__hospital_and_inventory.sql
│   │   ├── V3__blood_request_management.sql
│   │   ├── V4__blood_matching_and_allocation.sql
│   │   └── V5__donor_connection.sql
│   ├── schema.sql
│   └── seed_demo.sql
├── docs/
│   ├── ARCHITECTURE.md
│   ├── DATABASE_DESIGN.md
│   └── PRODUCT_SCOPE.md
├── src/
│   ├── main/java/com/bloodbridge/
│   │   ├── application/service/
│   │   ├── common/exception/
│   │   ├── domain/
│   │   │   ├── enums/
│   │   │   └── model/
│   │   ├── infrastructure/
│   │   │   ├── database/
│   │   │   └── repository/
│   │   └── presentation/javafx/
│   │       └── view/
│   ├── main/resources/styles/
│   └── test/java/com/bloodbridge/
│       ├── application/service/
│       ├── domain/model/
│       ├── infrastructure/
│       │   ├── database/
│       │   └── repository/
│       ├── presentation/javafx/
│       └── testdouble/
├── .gitignore
├── DEVELOPMENT_LOG.md
├── pom.xml
└── README.md
```

## 8. Current Implementation Status

- **Stage 1 (Complete):** Project foundation, architecture & database design documentation, MySQL 8+ schema and synthetic demo seed, Java 21 Maven setup, package structure, exception hierarchy, externalized `DatabaseConfig`, `JdbcConnectionFactory`, and configuration unit tests.
- **Stage 2 (Complete):** `V2__hospital_and_inventory.sql` migration, `Hospital` & `BloodUnit` domain models, `BloodGroup`/`BloodComponent`/`InventoryStatus`/`HospitalType` enums, `InventorySummary` & `InventorySearchCriteria`, `JdbcHospitalRepository` & `JdbcBloodUnitRepository`, `HospitalService` & `BloodInventoryService`, and comprehensive JUnit 5 unit tests + env-gated JDBC integration tests.
- **Stage 3 (Complete):** `V3__blood_request_management.sql` migration, `BloodRequest` & `RequestSearchCriteria` models, `RequestPriority` (`NORMAL`, `URGENT`, `EMERGENCY`) & `RequestStatus` (`PENDING`, `PARTIALLY_FULFILLED`, `FULFILLED`, `CANCELLED`), `BloodRequestRepository` & `JdbcBloodRequestRepository`, `BloodRequestService` (request creation, `BR-YYYY-NNNN` code generation, filtering, pending updates/cancellations, and simulated fulfillment tracking), and JUnit 5 unit + integration tests.
- **Stage 4 (Complete):** `V4__blood_matching_and_allocation.sql` migration, `EligibilityRuleConfiguration` (safe-by-default exact-match gate requiring clinically validated configuration), `BloodMatchResult` (FEFO earliest-expiry-first ordering), `BloodAllocation`, `BloodAllocationRepository` & `JdbcBloodAllocationRepository` (explicit JDBC transactions + conditional `AVAILABLE` updates), `BloodMatchingService` (matching & partial/full allocation), and JUnit 5 unit + integration tests.
- **Stage 5 (Complete):** JavaFX 21 desktop application (`BloodBridgeApp`, `LoginView`, `MainShellView`, `DashboardView`, `HospitalsView`, `InventoryView`, `RequestsView`, `MatchingAllocationView`) wired to existing services via `AppContext` and background `AsyncTaskRunner`, styled with a clinical hospital theme (`bloodbridge.css`), plus presentation unit tests.
- **Donor Connection Extension (Complete):** `V5__donor_connection.sql` migration (`donors`, `donor_responses`, `donation_history`, and family-request verification fields on `blood_requests`), `DonorService`, `DonorConnectionService` (privacy-safe public verified requests, smart donor matching gated by validated eligibility rules, volunteer response duplicate prevention & withdrawal, consent-gated hospital coordination, and atomic completed-donation recording), plus `DonorPortalView` and `DonorCoordinationView` in JavaFX.
- **Upcoming Stages (Pending):** Audit logging service and shortage/expiry analytics.
