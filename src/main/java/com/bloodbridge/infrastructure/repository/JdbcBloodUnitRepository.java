package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.InventoryStatus;
import com.bloodbridge.domain.model.BloodUnit;
import com.bloodbridge.domain.model.InventorySearchCriteria;
import com.bloodbridge.domain.model.InventorySummary;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * JDBC implementation of {@link BloodUnitRepository} backed by MySQL 8+.
 */
public class JdbcBloodUnitRepository implements BloodUnitRepository {

    private static final String BASE_SELECT = """
            SELECT id, unit_code, blood_group, component, storage_hospital_id,
                   collection_date, expiry_date, unit_status, quarantine_reason,
                   version, created_at, updated_at
            FROM blood_units
            """;

    private static final String INSERT_SQL = """
            INSERT INTO blood_units (
                unit_code, blood_group, component, storage_hospital_id,
                collection_date, expiry_date, unit_status, quarantine_reason, version
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE_SQL = """
            UPDATE blood_units
            SET blood_group = ?,
                component = ?,
                collection_date = ?,
                expiry_date = ?,
                quarantine_reason = ?,
                version = version + 1
            WHERE unit_code = ?
            """;

    private static final String UPDATE_STATUS_SQL = """
            UPDATE blood_units
            SET unit_status = ?,
                quarantine_reason = ?,
                version = version + 1
            WHERE unit_code = ?
            """;

    private final ConnectionFactory connectionFactory;

    public JdbcBloodUnitRepository(ConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "ConnectionFactory must not be null");
    }

    @Override
    public BloodUnit save(BloodUnit bloodUnit) {
        Objects.requireNonNull(bloodUnit, "BloodUnit must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, bloodUnit.getUnitId());
            ps.setString(2, bloodUnit.getBloodGroup().dbCode());
            ps.setString(3, bloodUnit.getComponent().dbCode());
            ps.setLong(4, bloodUnit.getHospitalId());
            ps.setDate(5, Date.valueOf(bloodUnit.getCollectionDate()));
            ps.setDate(6, Date.valueOf(bloodUnit.getExpiryDate()));
            ps.setString(7, bloodUnit.getStatus().dbCode());
            if (bloodUnit.getQuarantineReason() != null) {
                ps.setString(8, bloodUnit.getQuarantineReason());
            } else {
                ps.setNull(8, Types.VARCHAR);
            }
            ps.setInt(9, bloodUnit.getVersion());

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new DatabaseException("Failed to retrieve generated ID after saving blood unit.");
                }
                long generatedId = keys.getLong(1);
                return findById(generatedId).orElseThrow(() ->
                        new DatabaseException("Blood unit was inserted but could not be reloaded (id=" + generatedId + ")."));
            }
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw handleIntegrityException(bloodUnit, ex);
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save blood unit " + bloodUnit.getUnitId(), ex);
        }
    }

    @Override
    public Optional<BloodUnit> findById(long id) {
        String sql = BASE_SELECT + " WHERE id = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to find blood unit by id=" + id, ex);
        }
    }

    @Override
    public Optional<BloodUnit> findByUnitId(String unitId) {
        String sql = BASE_SELECT + " WHERE unit_code = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, unitId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to find blood unit by unitId=" + unitId, ex);
        }
    }

    @Override
    public List<BloodUnit> findByHospital(long hospitalId) {
        return search(new InventorySearchCriteria(null, null, hospitalId, null));
    }

    @Override
    public List<BloodUnit> findByBloodGroup(BloodGroup bloodGroup) {
        return search(new InventorySearchCriteria(bloodGroup, null, null, null));
    }

    @Override
    public List<BloodUnit> findByComponent(BloodComponent component) {
        return search(new InventorySearchCriteria(null, component, null, null));
    }

    @Override
    public List<BloodUnit> findByStatus(InventoryStatus status) {
        return search(new InventorySearchCriteria(null, null, null, status));
    }

    @Override
    public List<BloodUnit> search(InventorySearchCriteria criteria) {
        Objects.requireNonNull(criteria, "Search criteria must not be null");
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (criteria.bloodGroup() != null) {
            sql.append(" AND blood_group = ?");
            params.add(criteria.bloodGroup().dbCode());
        }
        if (criteria.component() != null) {
            sql.append(" AND component = ?");
            params.add(criteria.component().dbCode());
        }
        if (criteria.hospitalId() != null) {
            sql.append(" AND storage_hospital_id = ?");
            params.add(criteria.hospitalId());
        }
        if (criteria.status() != null) {
            sql.append(" AND unit_status = ?");
            params.add(criteria.status().dbCode());
        }
        sql.append(" ORDER BY expiry_date ASC, id ASC");

        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<BloodUnit> units = new ArrayList<>();
                while (rs.next()) {
                    units.add(mapRow(rs));
                }
                return units;
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to search blood inventory", ex);
        }
    }

    @Override
    public List<BloodUnit> findAvailableInventory(LocalDate asOfDate) {
        Objects.requireNonNull(asOfDate, "Reference date must not be null");
        String sql = BASE_SELECT + """
                 WHERE unit_status = 'AVAILABLE'
                   AND expiry_date >= ?
                 ORDER BY expiry_date ASC, id ASC
                """;
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(asOfDate));
            try (ResultSet rs = ps.executeQuery()) {
                List<BloodUnit> units = new ArrayList<>();
                while (rs.next()) {
                    units.add(mapRow(rs));
                }
                return units;
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to retrieve available blood inventory", ex);
        }
    }

    @Override
    public BloodUnit update(BloodUnit bloodUnit) {
        Objects.requireNonNull(bloodUnit, "BloodUnit must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_SQL)) {
            ps.setString(1, bloodUnit.getBloodGroup().dbCode());
            ps.setString(2, bloodUnit.getComponent().dbCode());
            ps.setDate(3, Date.valueOf(bloodUnit.getCollectionDate()));
            ps.setDate(4, Date.valueOf(bloodUnit.getExpiryDate()));
            if (bloodUnit.getQuarantineReason() != null) {
                ps.setString(5, bloodUnit.getQuarantineReason());
            } else {
                ps.setNull(5, Types.VARCHAR);
            }
            ps.setString(6, bloodUnit.getUnitId());

            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new EntityNotFoundException("Blood unit not found with unitId=" + bloodUnit.getUnitId());
            }
            return findByUnitId(bloodUnit.getUnitId()).orElseThrow(() ->
                    new EntityNotFoundException("Blood unit not found with unitId=" + bloodUnit.getUnitId()));
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update blood unit " + bloodUnit.getUnitId(), ex);
        }
    }

    @Override
    public void updateStatus(String unitId, InventoryStatus status, String quarantineReason) {
        Objects.requireNonNull(status, "Status must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_STATUS_SQL)) {
            ps.setString(1, status.dbCode());
            if (quarantineReason != null && !quarantineReason.isBlank()) {
                ps.setString(2, quarantineReason.trim());
            } else {
                ps.setNull(2, Types.VARCHAR);
            }
            ps.setString(3, unitId);

            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new EntityNotFoundException("Blood unit not found with unitId=" + unitId);
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update status for blood unit " + unitId, ex);
        }
    }

    @Override
    public InventorySummary getInventorySummary(LocalDate asOfDate) {
        Objects.requireNonNull(asOfDate, "Reference date must not be null");
        String totalsSql = """
                SELECT
                    COUNT(*) AS total_units,
                    COALESCE(SUM(CASE WHEN unit_status = 'AVAILABLE' AND expiry_date >= ? THEN 1 ELSE 0 END), 0) AS available_units,
                    COALESCE(SUM(CASE WHEN unit_status = 'EXPIRED' OR expiry_date < ? THEN 1 ELSE 0 END), 0) AS expired_units
                FROM blood_units
                """;
        String byGroupSql = "SELECT blood_group, COUNT(*) AS unit_count FROM blood_units GROUP BY blood_group";
        String byComponentSql = "SELECT component, COUNT(*) AS unit_count FROM blood_units GROUP BY component";
        String byHospitalSql = "SELECT storage_hospital_id, COUNT(*) AS unit_count FROM blood_units GROUP BY storage_hospital_id";
        String byStatusSql = """
                SELECT
                    CASE
                        WHEN unit_status = 'AVAILABLE' AND expiry_date < ? THEN 'EXPIRED'
                        ELSE unit_status
                    END AS effective_status,
                    COUNT(*) AS unit_count
                FROM blood_units
                GROUP BY effective_status
                """;

        try (Connection connection = connectionFactory.getConnection()) {
            long totalUnits = 0;
            long availableUnits = 0;
            long expiredUnits = 0;

            Date sqlDate = Date.valueOf(asOfDate);
            try (PreparedStatement ps = connection.prepareStatement(totalsSql)) {
                ps.setDate(1, sqlDate);
                ps.setDate(2, sqlDate);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        totalUnits = rs.getLong("total_units");
                        availableUnits = rs.getLong("available_units");
                        expiredUnits = rs.getLong("expired_units");
                    }
                }
            }

            Map<BloodGroup, Long> byGroup = new EnumMap<>(BloodGroup.class);
            try (PreparedStatement ps = connection.prepareStatement(byGroupSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    byGroup.put(BloodGroup.fromDbCode(rs.getString("blood_group")), rs.getLong("unit_count"));
                }
            }

            Map<BloodComponent, Long> byComponent = new EnumMap<>(BloodComponent.class);
            try (PreparedStatement ps = connection.prepareStatement(byComponentSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    byComponent.put(BloodComponent.fromDbCode(rs.getString("component")), rs.getLong("unit_count"));
                }
            }

            Map<Long, Long> byHospital = new HashMap<>();
            try (PreparedStatement ps = connection.prepareStatement(byHospitalSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    byHospital.put(rs.getLong("storage_hospital_id"), rs.getLong("unit_count"));
                }
            }

            Map<InventoryStatus, Long> byStatus = new EnumMap<>(InventoryStatus.class);
            try (PreparedStatement ps = connection.prepareStatement(byStatusSql)) {
                ps.setDate(1, sqlDate);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        InventoryStatus status = InventoryStatus.fromDbCode(rs.getString("effective_status"));
                        byStatus.merge(status, rs.getLong("unit_count"), Long::sum);
                    }
                }
            }

            return new InventorySummary(
                    totalUnits,
                    availableUnits,
                    expiredUnits,
                    byGroup,
                    byComponent,
                    byHospital,
                    byStatus
            );
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to compute blood inventory summary", ex);
        }
    }

    private static BloodUnit mapRow(ResultSet rs) throws SQLException {
        return new BloodUnit(
                rs.getLong("id"),
                rs.getString("unit_code"),
                BloodGroup.fromDbCode(rs.getString("blood_group")),
                BloodComponent.fromDbCode(rs.getString("component")),
                rs.getDate("collection_date").toLocalDate(),
                rs.getDate("expiry_date").toLocalDate(),
                rs.getLong("storage_hospital_id"),
                InventoryStatus.fromDbCode(rs.getString("unit_status")),
                rs.getString("quarantine_reason"),
                rs.getInt("version"),
                toLocalDateTime(rs.getTimestamp("created_at")),
                toLocalDateTime(rs.getTimestamp("updated_at"))
        );
    }

    private static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts != null ? ts.toLocalDateTime() : null;
    }

    private static RuntimeException handleIntegrityException(BloodUnit unit, SQLIntegrityConstraintViolationException ex) {
        if (ex.getErrorCode() == 1062) {
            return new DuplicateEntityException("Blood unit ID already exists: " + unit.getUnitId(), ex);
        }
        return new DatabaseException("Referential integrity violation saving blood unit " + unit.getUnitId(), ex);
    }
}
