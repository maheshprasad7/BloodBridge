package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.HospitalType;
import com.bloodbridge.domain.model.Hospital;
import com.bloodbridge.infrastructure.database.ConnectionFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * JDBC implementation of {@link HospitalRepository} backed by MySQL 8+.
 */
public class JdbcHospitalRepository implements HospitalRepository {

    private static final String BASE_SELECT = """
            SELECT id, hospital_code, name, hospital_type, address, city, state_region,
                   postal_code, latitude, longitude, contact_email, contact_phone,
                   is_active, created_at, updated_at
            FROM hospitals
            """;

    private static final String INSERT_SQL = """
            INSERT INTO hospitals (
                hospital_code, name, hospital_type, address, city, state_region,
                postal_code, latitude, longitude, contact_email, contact_phone, is_active
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE_SQL = """
            UPDATE hospitals
            SET name = ?,
                hospital_type = ?,
                address = ?,
                city = ?,
                state_region = ?,
                postal_code = ?,
                latitude = ?,
                longitude = ?,
                contact_email = ?,
                contact_phone = ?
            WHERE id = ?
            """;

    private static final String UPDATE_STATUS_SQL = """
            UPDATE hospitals
            SET is_active = ?
            WHERE id = ?
            """;

    private final ConnectionFactory connectionFactory;

    public JdbcHospitalRepository(ConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "ConnectionFactory must not be null");
    }

    @Override
    public Hospital save(Hospital hospital) {
        Objects.requireNonNull(hospital, "Hospital must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, hospital.getHospitalCode());
            ps.setString(2, hospital.getName());
            ps.setString(3, hospital.getHospitalType().name());
            ps.setString(4, hospital.getAddress());
            ps.setString(5, hospital.getCity());
            ps.setString(6, hospital.getState());
            ps.setString(7, hospital.getPostalCode());
            ps.setDouble(8, hospital.getLatitude());
            ps.setDouble(9, hospital.getLongitude());
            ps.setString(10, hospital.getEmail());
            ps.setString(11, hospital.getContactNumber());
            ps.setBoolean(12, hospital.isActive());

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new DatabaseException("Failed to retrieve generated ID after saving hospital.");
                }
                long generatedId = keys.getLong(1);
                return findById(generatedId).orElseThrow(() ->
                        new DatabaseException("Hospital was inserted but could not be reloaded (id=" + generatedId + ")."));
            }
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw new DuplicateEntityException("A hospital with the same code, email, or location already exists.", ex);
        } catch (SQLException ex) {
            throw translateSqlException("Failed to save hospital " + hospital.getName(), ex);
        }
    }

    @Override
    public Optional<Hospital> findById(long id) {
        String sql = BASE_SELECT + " WHERE id = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to find hospital by id=" + id, ex);
        }
    }

    @Override
    public Optional<Hospital> findByCode(String hospitalCode) {
        String sql = BASE_SELECT + " WHERE hospital_code = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, hospitalCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to find hospital by code=" + hospitalCode, ex);
        }
    }

    @Override
    public Optional<Hospital> findByEmail(String email) {
        String sql = BASE_SELECT + " WHERE LOWER(contact_email) = LOWER(?)";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to find hospital by email", ex);
        }
    }

    @Override
    public boolean existsByNameCityPostal(String name, String city, String postalCode, Long excludeHospitalId) {
        String sql = """
                SELECT 1
                FROM hospitals
                WHERE LOWER(name) = LOWER(?)
                  AND LOWER(city) = LOWER(?)
                  AND LOWER(postal_code) = LOWER(?)
                """ + (excludeHospitalId != null ? " AND id <> ?" : "") + " LIMIT 1";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, city);
            ps.setString(3, postalCode);
            if (excludeHospitalId != null) {
                ps.setLong(4, excludeHospitalId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to check hospital uniqueness", ex);
        }
    }

    @Override
    public List<Hospital> findAll() {
        String sql = BASE_SELECT + " ORDER BY name ASC, id ASC";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Hospital> hospitals = new ArrayList<>();
            while (rs.next()) {
                hospitals.add(mapRow(rs));
            }
            return hospitals;
        } catch (SQLException ex) {
            throw translateSqlException("Failed to retrieve all hospitals", ex);
        }
    }

    @Override
    public List<Hospital> search(String query) {
        String escaped = escapeLike(query.trim().toLowerCase());
        String pattern = "%" + escaped + "%";
        String sql = BASE_SELECT + """
                 WHERE LOWER(name) LIKE ? ESCAPE '!'
                    OR LOWER(city) LIKE ? ESCAPE '!'
                 ORDER BY name ASC, id ASC
                """;
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, pattern);
            ps.setString(2, pattern);
            try (ResultSet rs = ps.executeQuery()) {
                List<Hospital> hospitals = new ArrayList<>();
                while (rs.next()) {
                    hospitals.add(mapRow(rs));
                }
                return hospitals;
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to search hospitals", ex);
        }
    }

    @Override
    public Hospital update(Hospital hospital) {
        Objects.requireNonNull(hospital, "Hospital must not be null");
        if (hospital.getId() == null) {
            throw new IllegalArgumentException("Cannot update a hospital without an existing id.");
        }
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_SQL)) {
            ps.setString(1, hospital.getName());
            ps.setString(2, hospital.getHospitalType().name());
            ps.setString(3, hospital.getAddress());
            ps.setString(4, hospital.getCity());
            ps.setString(5, hospital.getState());
            ps.setString(6, hospital.getPostalCode());
            ps.setDouble(7, hospital.getLatitude());
            ps.setDouble(8, hospital.getLongitude());
            ps.setString(9, hospital.getEmail());
            ps.setString(10, hospital.getContactNumber());
            ps.setLong(11, hospital.getId());

            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new EntityNotFoundException("Hospital not found with id=" + hospital.getId());
            }
            return findById(hospital.getId()).orElseThrow(() ->
                    new EntityNotFoundException("Hospital not found with id=" + hospital.getId()));
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw new DuplicateEntityException("Another hospital already uses the same email or location.", ex);
        } catch (SQLException ex) {
            throw translateSqlException("Failed to update hospital id=" + hospital.getId(), ex);
        }
    }

    @Override
    public void updateStatus(long id, boolean active) {
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_STATUS_SQL)) {
            ps.setBoolean(1, active);
            ps.setLong(2, id);
            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new EntityNotFoundException("Hospital not found with id=" + id);
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to update hospital status for id=" + id, ex);
        }
    }

    private static Hospital mapRow(ResultSet rs) throws SQLException {
        return new Hospital(
                rs.getLong("id"),
                rs.getString("hospital_code"),
                rs.getString("name"),
                HospitalType.fromDbCode(rs.getString("hospital_type")),
                rs.getString("address"),
                rs.getString("city"),
                rs.getString("state_region"),
                rs.getString("postal_code"),
                rs.getDouble("latitude"),
                rs.getDouble("longitude"),
                rs.getString("contact_phone"),
                rs.getString("contact_email"),
                rs.getBoolean("is_active"),
                toLocalDateTime(rs.getTimestamp("created_at")),
                toLocalDateTime(rs.getTimestamp("updated_at"))
        );
    }

    private static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts != null ? ts.toLocalDateTime() : null;
    }

    private static String escapeLike(String input) {
        return input
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    private static DatabaseException translateSqlException(String message, SQLException ex) {
        if (ex.getErrorCode() == 1062) {
            throw new DuplicateEntityException(message + ": duplicate key violation", ex);
        }
        return new DatabaseException(message + " (SQLState=" + ex.getSQLState() + ")", ex);
    }
}
