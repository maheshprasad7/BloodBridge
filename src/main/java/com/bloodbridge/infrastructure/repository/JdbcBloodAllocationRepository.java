package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.BloodBridgeException;
import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.domain.model.BloodAllocation;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.infrastructure.database.ConnectionFactory;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * JDBC implementation of {@link BloodAllocationRepository} using explicit JDBC transactions
 * and conditional updates to prevent double allocation of blood units.
 */
public class JdbcBloodAllocationRepository implements BloodAllocationRepository {

    private static final String UPDATE_UNIT_CONDITIONAL_SQL = """
            UPDATE blood_units
            SET unit_status = 'ALLOCATED',
                version = version + 1
            WHERE id = ?
              AND unit_status = 'AVAILABLE'
              AND expiry_date >= ?
            """;

    private static final String INSERT_ALLOCATION_SQL = """
            INSERT INTO request_allocations (
                allocation_code, request_id, blood_unit_id, allocation_status,
                allocated_by, allocated_at, notes
            ) VALUES (?, ?, ?, 'ALLOCATED', ?, ?, ?)
            """;

    private static final String UPDATE_REQUEST_CONDITIONAL_SQL = """
            UPDATE blood_requests
            SET units_allocated = ?,
                request_status = ?
            WHERE id = ?
              AND request_status IN ('PENDING', 'PARTIALLY_FULFILLED')
              AND units_allocated + ? <= units_requested
            """;

    private static final String BASE_SELECT = """
            SELECT ra.id, ra.allocation_code, ra.request_id, ra.blood_unit_id,
                   bu.unit_code AS blood_unit_code, ra.allocated_at, ra.allocated_by, ra.notes
            FROM request_allocations ra
            INNER JOIN blood_units bu ON ra.blood_unit_id = bu.id
            """;

    private final ConnectionFactory connectionFactory;

    public JdbcBloodAllocationRepository(ConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "ConnectionFactory must not be null");
    }

    @Override
    public List<BloodAllocation> allocateAtomically(
            BloodRequest updatedRequest,
            List<BloodUnit> unitsToAllocate,
            List<BloodAllocation> allocationsToInsert,
            LocalDate asOfDate
    ) {
        Objects.requireNonNull(updatedRequest, "Updated request must not be null");
        Objects.requireNonNull(unitsToAllocate, "Units list must not be null");
        Objects.requireNonNull(allocationsToInsert, "Allocations list must not be null");
        Objects.requireNonNull(asOfDate, "Reference date must not be null");

        if (unitsToAllocate.size() != allocationsToInsert.size()) {
            throw new IllegalArgumentException("Units list size must match allocations list size.");
        }

        try (Connection connection = connectionFactory.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try {
                Date sqlToday = Date.valueOf(asOfDate);

                // 1. Conditionally transition each blood unit from AVAILABLE -> ALLOCATED.
                try (PreparedStatement psUnit = connection.prepareStatement(UPDATE_UNIT_CONDITIONAL_SQL)) {
                    for (BloodUnit unit : unitsToAllocate) {
                        psUnit.setLong(1, unit.getId());
                        psUnit.setDate(2, sqlToday);
                        int updatedRows = psUnit.executeUpdate();
                        if (updatedRows != 1) {
                            throw new BusinessRuleException(
                                    "Blood unit " + unit.getUnitId()
                                            + " is no longer eligible (must be AVAILABLE and not expired)."
                            );
                        }
                    }
                }

                // 2. Insert allocation history rows (uq_active_unit_allocation enforces at most 1 active allocation).
                List<BloodAllocation> savedAllocations = new ArrayList<>(allocationsToInsert.size());
                try (PreparedStatement psAlloc = connection.prepareStatement(
                        INSERT_ALLOCATION_SQL, Statement.RETURN_GENERATED_KEYS)) {
                    for (BloodAllocation alloc : allocationsToInsert) {
                        psAlloc.setString(1, alloc.getAllocationCode());
                        psAlloc.setLong(2, alloc.getRequestId());
                        psAlloc.setLong(3, alloc.getBloodUnitId());
                        setNullableString(psAlloc, 4, alloc.getAllocatedBy());
                        psAlloc.setTimestamp(5, Timestamp.valueOf(alloc.getAllocatedAt()));
                        setNullableString(psAlloc, 6, alloc.getNotes());
                        psAlloc.executeUpdate();

                        try (ResultSet keys = psAlloc.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new DatabaseException("Failed to retrieve generated ID for allocation.");
                            }
                            long generatedId = keys.getLong(1);
                            savedAllocations.add(new BloodAllocation(
                                    generatedId,
                                    alloc.getAllocationCode(),
                                    alloc.getRequestId(),
                                    alloc.getBloodUnitId(),
                                    alloc.getBloodUnitCode(),
                                    alloc.getAllocatedAt(),
                                    alloc.getAllocatedBy(),
                                    alloc.getNotes()
                            ));
                        }
                    }
                }

                // 3. Conditionally update request fulfillment count and derived status.
                try (PreparedStatement psReq = connection.prepareStatement(UPDATE_REQUEST_CONDITIONAL_SQL)) {
                    psReq.setInt(1, updatedRequest.getFulfilledUnits());
                    psReq.setString(2, updatedRequest.getStatus().dbCode());
                    psReq.setLong(3, updatedRequest.getId());
                    psReq.setInt(4, allocationsToInsert.size());
                    int updatedReq = psReq.executeUpdate();
                    if (updatedReq != 1) {
                        throw new BusinessRuleException(
                                "Blood request " + updatedRequest.getRequestCode()
                                        + " could not be updated (status or remaining capacity changed)."
                        );
                    }
                }

                connection.commit();
                return savedAllocations;
            } catch (Exception ex) {
                rollbackQuietly(connection, ex);
                if (ex instanceof BloodBridgeException bbe) {
                    throw bbe;
                }
                if (ex instanceof SQLIntegrityConstraintViolationException
                        || (ex instanceof SQLException sqlEx && sqlEx.getErrorCode() == 1062)) {
                    throw new DuplicateEntityException("Duplicate allocation or already-allocated blood unit.", ex);
                }
                throw new DatabaseException("Allocation transaction failed and was rolled back.", ex);
            } finally {
                restoreAutoCommitQuietly(connection, originalAutoCommit);
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to manage JDBC connection for allocation transaction.", ex);
        }
    }

    @Override
    public List<BloodAllocation> findByRequestId(long requestId) {
        String sql = BASE_SELECT + " WHERE ra.request_id = ? ORDER BY ra.allocated_at ASC, ra.id ASC";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                List<BloodAllocation> results = new ArrayList<>();
                while (rs.next()) {
                    results.add(mapRow(rs));
                }
                return results;
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to find allocations for requestId=" + requestId, ex);
        }
    }

    @Override
    public Optional<BloodAllocation> findActiveByBloodUnitId(long bloodUnitId) {
        String sql = BASE_SELECT + """
                 WHERE ra.blood_unit_id = ?
                   AND ra.allocation_status IN ('ALLOCATED', 'RESERVED', 'DISPATCHED')
                """;
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, bloodUnitId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to check active allocation for bloodUnitId=" + bloodUnitId, ex);
        }
    }

    @Override
    public Optional<BloodAllocation> findByAllocationCode(String allocationCode) {
        String sql = BASE_SELECT + " WHERE ra.allocation_code = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, allocationCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to find allocation by code=" + allocationCode, ex);
        }
    }

    private static BloodAllocation mapRow(ResultSet rs) throws SQLException {
        Timestamp allocatedTs = rs.getTimestamp("allocated_at");
        return new BloodAllocation(
                rs.getLong("id"),
                rs.getString("allocation_code"),
                rs.getLong("request_id"),
                rs.getLong("blood_unit_id"),
                rs.getString("blood_unit_code"),
                allocatedTs != null ? allocatedTs.toLocalDateTime() : null,
                rs.getString("allocated_by"),
                rs.getString("notes")
        );
    }

    private static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value != null && !value.isBlank()) {
            ps.setString(index, value.trim());
        } else {
            ps.setNull(index, Types.VARCHAR);
        }
    }

    private static void rollbackQuietly(Connection connection, Exception original) {
        try {
            connection.rollback();
        } catch (SQLException rollbackEx) {
            original.addSuppressed(rollbackEx);
        }
    }

    private static void restoreAutoCommitQuietly(Connection connection, boolean originalAutoCommit) {
        try {
            connection.setAutoCommit(originalAutoCommit);
        } catch (SQLException ignored) {
            // Connection is being closed immediately by try-with-resources.
        }
    }
}
