# BloodBridge — Blood Availability Coordination System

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

1. Create the schema by running `database/schema.sql` against MySQL 8+:
   ```sql
   SOURCE database/schema.sql;
   ```
   Or from a terminal:
   ```bash
   mysql -u root -p < database/schema.sql
   ```

2. Optionally load synthetic demonstration data (no clinical compatibility rules or patient PII):
   ```bash
   mysql -u root -p < database/seed_demo.sql
   ```

3. Configure database credentials **outside** version control using either:
   - **Option A — External properties file:**
     Copy `config/database.properties.example` to `config/database.properties` (git-ignored) and replace the placeholder values.
   - **Option B — Environment variables** (override file properties if both are set):
     - `BLOODBRIDGE_DB_URL`
     - `BLOODBRIDGE_DB_USER`
     - `BLOODBRIDGE_DB_PASSWORD`
     - `BLOODBRIDGE_DB_CONNECT_TIMEOUT_SECONDS` (optional, default `5`)
     - `BLOODBRIDGE_DB_CONFIG` (optional path to an alternate properties file)

## 6. Maven Build & Test Instructions

Compile and run unit tests:
```bash
mvn clean test
```

Package without running integration tests:
```bash
mvn clean package
```

## 7. Project Structure

```text
BloodBridge/
├── config/
│   └── database.properties.example
├── database/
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
│   └── test/java/com/bloodbridge/
│       └── infrastructure/database/
├── .gitignore
├── pom.xml
└── README.md
```

## 8. Current Implementation Status

- **Stage 1 (Complete):** Project foundation, architecture & database design documentation, MySQL 8+ schema and synthetic demo seed, Java 21 Maven setup, package structure, exception hierarchy, externalized `DatabaseConfig`, `JdbcConnectionFactory`, and unit tests for configuration validation.
- **Upcoming Stages (Pending):** Domain models & enums, repositories, compatibility rule management, allocation engine, audit service, and JavaFX desktop screens.
