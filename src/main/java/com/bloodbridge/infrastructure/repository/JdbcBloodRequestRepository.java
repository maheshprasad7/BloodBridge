package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.RequestPriority;
import com.bloodbridge.domain.enums.RequestSource;
import com.bloodbridge.domain.enums.RequestStatus;
import com.bloodbridge.domain.enums.RequestVerificationStatus;
import com.bloodbridge.domain.model.BloodRequest;
import com.bloodbridge.domain.model.RequestSearchCriteria;
import com.bloodbridge.infrastructure.database.ConnectionFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * JDBC implementation of {@link BloodRequestRepository} backed by MySQL 8+.
 */
public class JdbcBloodRequestRepository implements BloodRequestRepository {

    private static final String BASE_SELECT = """
            SELECT id, request_code, request_source, requesting_hospital_id, location_city,
                   submitted_by_name, submitted_by_contact, requested_blood_group,
                   requested_component, units_requested, units_allocated, urgency_level,
                   request_status, verification_status, verified_by, verified_at,
                   verification_notes, reason, needed_by, created_at, updated_at
            FROM blood_requests
            """;

    private static final String INSERT_SQL = """
            INSERT INTO blood_requests (
                request_code, request_source, requesting_hospital_id, location_city,
                submitted_by_name, submitted_by_contact, requested_blood_group,
                requested_component, units_requested, units_allocated, urgency_level,
                request_status, verification_status, verified_by, verified_at,
                verification_notes, reason, needed_by
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE_SQL = """
            UPDATE blood_requests
            SET requested_blood_group = ?,
                requested_component = ?,
                units_requested = ?,
                urgency_level = ?,
                request_status = ?,
                verification_status = ?,
                verified_by = ?,
                verified_at = ?,
                verification_notes = ?,
                reason = ?,
                needed_by = ?
            WHERE id = ?
            """;

    private static final String UPDATE_FULFILLED_SQL = """
            UPDATE blood_requests
            SET units_allocated = ?,
                request_status = ?
            WHERE id = ?
            """;

    private final ConnectionFactory connectionFactory;

    public JdbcBloodRequestRepository(ConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "ConnectionFactory must not be null");
    }

    @Override
    public BloodRequest save(BloodRequest request) {
        Objects.requireNonNull(request, "BloodRequest must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, request.getRequestCode());
            ps.setString(2, request.getRequestSource().dbCode());
            ps.setLong(3, request.getHospitalId());
            setNullableString(ps, 4, request.getLocationCity());
            setNullableString(ps, 5, request.getSubmittedByName());
            setNullableString(ps, 6, request.getSubmittedByContact());
            ps.setString(7, request.getBloodGroup().dbCode());
            ps.setString(8, request.getComponent().dbCode());
            ps.setInt(9, request.getRequestedUnits());
            ps.setInt(10, request.getFulfilledUnits());
            ps.setString(11, request.getPriority().dbCode());
            ps.setString(12, request.getStatus().dbCode());
            ps.setString(13, request.getVerificationStatus().dbCode());
            setNullableString(ps, 14, request.getVerifiedBy());
            setNullableTimestamp(ps, 15, request.getVerifiedAt());
            setNullableString(ps, 16, request.getVerificationNotes());
            setNullableString(ps, 17, request.getReason());
            setNullableTimestamp(ps, 18, request.getRequiredBy());

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new DatabaseException("Failed to retrieve generated ID after saving blood request.");
                }
                long generatedId = keys.getLong(1);
                return findById(generatedId).orElseThrow(() ->
                        new DatabaseException("Blood request was inserted but could not be reloaded (id=" + generatedId + ")."));
            }
        } catch (SQLIntegrityConstraintViolationException ex) {
            if (ex.getErrorCode() == 1062) {
                throw new DuplicateEntityException("Blood request code already exists: " + request.getRequestCode(), ex);
            }
            throw new DatabaseException("Integrity constraint violation saving blood request " + request.getRequestCode(), ex);
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save blood request " + request.getRequestCode(), ex);
        }
    }

    @Override
    public Optional<BloodRequest> findById(long id) {
        String sql = BASE_SELECT + " WHERE id = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to find blood request by id=" + id, ex);
        }
    }

    @Override
    public Optional<BloodRequest> findByRequestCode(String requestCode) {
        String sql = BASE_SELECT + " WHERE request_code = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, requestCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to find blood request by code=" + requestCode, ex);
        }
    }

    @Override
    public List<BloodRequest> findAll() {
        String sql = BASE_SELECT + " ORDER BY created_at DESC, id DESC";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<BloodRequest> requests = new ArrayList<>();
            while (rs.next()) {
                requests.add(mapRow(rs));
            }
            return requests;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to retrieve all blood requests", ex);
        }
    }

    @Override
    public List<BloodRequest> findByHospital(long hospitalId) {
        return search(new RequestSearchCriteria(hospitalId, null, null, null, null));
    }

    @Override
    public List<BloodRequest> search(RequestSearchCriteria criteria) {
        Objects.requireNonNull(criteria, "Request search criteria must not be null");
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (criteria.hospitalId() != null) {
            sql.append(" AND requesting_hospital_id = ?");
            params.add(criteria.hospitalId());
        }
        if (criteria.bloodGroup() != null) {
            sql.append(" AND requested_blood_group = ?");
            params.add(criteria.bloodGroup().dbCode());
        }
        if (criteria.component() != null) {
            sql.append(" AND requested_component = ?");
            params.add(criteria.component().dbCode());
        }
        if (criteria.priority() != null) {
            appendPriorityClause(sql, params, criteria.priority());
        }
        if (criteria.status() != null) {
            sql.append(" AND request_status = ?");
            params.add(criteria.status().dbCode());
        }
        sql.append(" ORDER BY created_at DESC, id DESC");

        return executeQuery(sql.toString(), params, "Failed to search blood requests");
    }

    @Override
    public List<BloodRequest> findPublicVerifiedActive(
            BloodGroup bloodGroup,
            BloodComponent component,
            String locationCity,
            RequestPriority priority
    ) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append("""
                 WHERE verification_status = 'VERIFIED'
                   AND request_status IN ('PENDING', 'PARTIALLY_FULFILLED')
                """);
        List<Object> params = new ArrayList<>();

        if (bloodGroup != null) {
            sql.append(" AND requested_blood_group = ?");
            params.add(bloodGroup.dbCode());
        }
        if (component != null) {
            sql.append(" AND requested_component = ?");
            params.add(component.dbCode());
        }
        if (locationCity != null && !locationCity.isBlank()) {
            sql.append(" AND LOWER(location_city) LIKE ? ESCAPE '!'");
            params.add("%" + escapeLike(locationCity.trim().toLowerCase()) + "%");
        }
        if (priority != null) {
            appendPriorityClause(sql, params, priority);
        }
        sql.append(" ORDER BY created_at DESC, id DESC");

        return executeQuery(sql.toString(), params, "Failed to load public verified blood requests");
    }

    @Override
    public BloodRequest update(BloodRequest request) {
        Objects.requireNonNull(request, "BloodRequest must not be null");
        if (request.getId() == null) {
            throw new IllegalArgumentException("Cannot update a blood request without an existing id.");
        }
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_SQL)) {
            ps.setString(1, request.getBloodGroup().dbCode());
            ps.setString(2, request.getComponent().dbCode());
            ps.setInt(3, request.getRequestedUnits());
            ps.setString(4, request.getPriority().dbCode());
            ps.setString(5, request.getStatus().dbCode());
            ps.setString(6, request.getVerificationStatus().dbCode());
            setNullableString(ps, 7, request.getVerifiedBy());
            setNullableTimestamp(ps, 8, request.getVerifiedAt());
            setNullableString(ps, 9, request.getVerificationNotes());
            setNullableString(ps, 10, request.getReason());
            setNullableTimestamp(ps, 11, request.getRequiredBy());
            ps.setLong(12, request.getId());

            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new EntityNotFoundException("Blood request not found with id=" + request.getId());
            }
            return findById(request.getId()).orElseThrow(() ->
                    new EntityNotFoundException("Blood request not found with id=" + request.getId()));
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update blood request id=" + request.getId(), ex);
        }
    }

    @Override
    public BloodRequest updateFulfilledUnits(long requestId, int fulfilledUnits, RequestStatus newStatus) {
        Objects.requireNonNull(newStatus, "RequestStatus must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_FULFILLED_SQL)) {
            ps.setInt(1, fulfilledUnits);
            ps.setString(2, newStatus.dbCode());
            ps.setLong(3, requestId);

            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new EntityNotFoundException("Blood request not found with id=" + requestId);
            }
            return findById(requestId).orElseThrow(() ->
                    new EntityNotFoundException("Blood request not found with id=" + requestId));
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update fulfilled units for blood request id=" + requestId, ex);
        }
    }

    @Override
    public long countRequestsInYear(int year) {
        String sql = "SELECT COUNT(*) FROM blood_requests WHERE request_code LIKE ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, "BR-" + year + "-%");
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to count requests for year=" + year, ex);
        }
    }

    private List<BloodRequest> executeQuery(String sql, List<Object> params, String errorMessage) {
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<BloodRequest> results = new ArrayList<>();
                while (rs.next()) {
                    results.add(mapRow(rs));
                }
                return results;
            }
        } catch (SQLException ex) {
            throw new DatabaseException(errorMessage, ex);
        }
    }

    private static void appendPriorityClause(StringBuilder sql, List<Object> params, RequestPriority priority) {
        switch (priority) {
            case NORMAL -> {
                sql.append(" AND urgency_level IN (?, ?, ?)");
                params.add("NORMAL");
                params.add("STANDARD");
                params.add("SCHEDULED");
            }
            case URGENT -> {
                sql.append(" AND urgency_level IN (?, ?)");
                params.add("URGENT");
                params.add("HIGH");
            }
            case EMERGENCY -> {
                sql.append(" AND urgency_level IN (?, ?)");
                params.add("EMERGENCY");
                params.add("CRITICAL");
            }
        }
    }

    private static BloodRequest mapRow(ResultSet rs) throws SQLException {
        return new BloodRequest(
                rs.getLong("id"),
                rs.getString("request_code"),
                RequestSource.fromDbCode(rs.getString("request_source")),
                rs.getLong("requesting_hospital_id"),
                rs.getString("location_city"),
                rs.getString("submitted_by_name"),
                rs.getString("submitted_by_contact"),
                BloodGroup.fromDbCode(rs.getString("requested_blood_group")),
                BloodComponent.fromDbCode(rs.getString("requested_component")),
                rs.getInt("units_requested"),
                rs.getInt("units_allocated"),
                RequestPriority.fromDbCode(rs.getString("urgency_level")),
                RequestStatus.fromDbCode(rs.getString("request_status")),
                RequestVerificationStatus.fromDbCode(rs.getString("verification_status")),
                rs.getString("verified_by"),
                toLocalDateTime(rs.getTimestamp("verified_at")),
                rs.getString("verification_notes"),
                rs.getString("reason"),
                toLocalDateTime(rs.getTimestamp("needed_by")),
                toLocalDateTime(rs.getTimestamp("created_at")),
                toLocalDateTime(rs.getTimestamp("updated_at"))
        );
    }

    private static String escapeLike(String input) {
        return input.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value != null && !value.isBlank()) {
            ps.setString(index, value.trim());
        } else {
            ps.setNull(index, Types.VARCHAR);
        }
    }

    private static void setNullableTimestamp(PreparedStatement ps, int index, LocalDateTime value) throws SQLException {
        if (value != null) {
            ps.setTimestamp(index, Timestamp.valueOf(value));
        } else {
            ps.setNull(index, Types.TIMESTAMP);
        }
    }

    private static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts != null ? ts.toLocalDateTime() : null;
    }
}
