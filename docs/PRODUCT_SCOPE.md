# BloodBridge — Product Scope & Engineering Vision

## 1. Overview

**BloodBridge** is a centralized blood availability coordination prototype connecting multiple hospitals and blood banks. It addresses a core distributed-resource coordination problem: matching scarce, perishable, component-specific blood inventory to competing hospital requests accurately, transparently, and safely against concurrent updates.

## 2. The Core Engineering Problem

> When multiple hospitals request limited blood inventory, how can the system identify eligible stock, prioritize requests, and allocate available units reliably without allocating the same unit twice?

Solving this requires combining:
- **Unit-level inventory modeling** (tracking individual bags/units rather than mutable aggregate counts).
- **Multi-criteria matching & prioritization** (urgency level, time-to-need, expiry/FEFO ordering, and inter-hospital distance).
- **Transactional concurrency control** (database transactions, row-level locking, and schema-enforced uniqueness constraints).
- **Configurable, traceable compatibility** (data-driven compatibility rules with version and source metadata rather than hardcoded assumptions).

## 3. Planned Functional Scope (Multi-Stage Roadmap)

Across upcoming stages, BloodBridge will support:
1. **Hospital & Blood Bank Registry**: Manage participating facilities, geographic coordinates, and active status.
2. **Role-Based User Accounts**: Distinguish coordinators, hospital staff, blood bank operators, administrators, and auditors.
3. **Individual-Unit Blood Inventory**: Register units with blood group, component, collection date, expiry date, storage hospital, and lifecycle state (`AVAILABLE`, `RESERVED`, `DISPATCHED`, `USED`, `EXPIRED`, `QUARANTINED`, `DISCARDED`).
4. **Hospital Blood Requests**: Submit requests with component, blood group, requested unit count, urgency level, and deadline; support partial fulfillment and cancellation.
5. **Configurable Compatibility Engine**: Evaluate donor-recipient pairings using versioned, source-traceable component compatibility rules stored in the database.
6. **Automated Allocation Engine**: Prioritize pending/partially fulfilled requests, filter eligible non-expired units, rank by expiry (FEFO) and distance, and reserve units atomically inside database transactions.
7. **Allocation Lifecycle & Audit Trail**: Track reservations, dispatches, releases, and cancellations with structured audit logs.
8. **Shortage & Expiry Analytics**: Surface stock deficits, expiring inventory, and fulfillment metrics.
9. **JavaFX Desktop Interface**: Thin desktop UI built on top of the tested application/domain layers.

## 4. Safety, Clinical & Data Constraints

- **Educational Prototype Only**: BloodBridge is a computer science engineering prototype. It is **not** clinically validated, certified, or approved for real-world medical or transfusion decisions.
- **No Unverified Medical Rules**: Clinical transfusion compatibility rules must never be invented, guessed, or silently hardcoded in Java code. Compatibility mappings must be loaded from configurable, versioned, source-traceable records verified by authorized domain experts.
- **Synthetic Data Only**: All demonstration data uses fictional hospital names, synthetic identifiers, and non-sensitive placeholders. The system does **not** store patient names, medical record numbers (MRNs), or other protected health information (PHI).

## 5. Stage 1 Scope Boundary

Stage 1 establishes **only** the engineering foundation:
- Architectural documentation and package structure
- Normalized MySQL 8+ database schema and synthetic demo seed (without unverified clinical rules)
- Java 21 Maven project configuration
- Externalized database configuration and JDBC connection utility
- Baseline project verification and documentation
