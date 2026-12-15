package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.enums.DonorAvailabilityStatus;
import com.bloodbridge.domain.model.Donor;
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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * JDBC implementation of {@link DonorRepository} backed by MySQL 8+.
 */
public class JdbcDonorRepository implements DonorRepository {

    private static final String BASE_SELECT = """
            SELECT id, donor_code, full_name, blood_group, city, state_region, postal_code,
                   contact_phone, contact_email, availability_status, consent_to_share_contact,
                   last_donation_date, notes, created_at, updated_at
            FROM donors
            """;

    private static final String INSERT_SQL = """
            INSERT INTO donors (
                donor_code, full_name, blood_group, city, state_region, postal_code,
                contact_phone, contact_email, availability_status, consent_to_share_contact,
                last_donation_date, notes
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE_SQL = """
            UPDATE donors
            SET full_name = ?,
                blood_group = ?,
                city = ?,
                state_region = ?,
                postal_code = ?,
                contact_phone = ?,
                contact_email = ?,
                availability_status = ?,
                consent_to_share_contact = ?,
                notes = ?
            WHERE id = ?
            """;

    private static final String UPDATE_AVAILABILITY_SQL = """
            UPDATE donors
            SET availability_status = ?
            WHERE id = ?
            """;

    private final ConnectionFactory connectionFactory;

    public JdbcDonorRepository(ConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "ConnectionFactory must not be null");
    }

    @Override
    public Donor save(Donor donor) {
        Objects.requireNonNull(donor, "Donor must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, donor.getDonorCode());
            ps.setString(2, donor.getFullName());
            ps.setString(3, donor.getBloodGroup().dbCode());
            ps.setString(4, donor.getCity());
            ps.setString(5, donor.getState());
            ps.setString(6, donor.getPostalCode());
            ps.setString(7, donor.getContactNumber());
            ps.setString(8, donor.getEmail());
            ps.setString(9, donor.getAvailabilityStatus().dbCode());
            ps.setBoolean(10, donor.isConsentToShareContact());
            if (donor.getLastDonationDate() != null) {
                ps.setDate(11, Date.valueOf(donor.getLastDonationDate()));
            } else {
                ps.setNull(11, Types.DATE);
            }
            if (donor.getNotes() != null) {
                ps.setString(12, donor.getNotes());
            } else {
                ps.setNull(12, Types.VARCHAR);
            }

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new DatabaseException("Failed to retrieve generated ID after saving donor.");
                }
                long id = keys.getLong(1);
                return findById(id).orElseThrow(() ->
                        new DatabaseException("Donor was inserted but could not be reloaded (id=" + id + ")."));
            }
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw new DuplicateEntityException("A donor with the same code or email already exists.", ex);
        } catch (SQLException ex) {
            throw translateSqlException("Failed to save donor " + donor.getFullName(), ex);
        }
    }

    @Override
    public Optional<Donor> findById(long id) {
        String sql = BASE_SELECT + " WHERE id = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to find donor by id=" + id, ex);
        }
    }

    @Override
    public Optional<Donor> findByCode(String donorCode) {
        String sql = BASE_SELECT + " WHERE donor_code = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, donorCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to find donor by code=" + donorCode, ex);
        }
    }

    @Override
    public Optional<Donor> findByEmail(String email) {
        String sql = BASE_SELECT + " WHERE LOWER(contact_email) = LOWER(?)";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to find donor by email", ex);
        }
    }

    @Override
    public List<Donor> findAll() {
        String sql = BASE_SELECT + " ORDER BY full_name ASC, id ASC";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Donor> donors = new ArrayList<>();
            while (rs.next()) {
                donors.add(mapRow(rs));
            }
            return donors;
        } catch (SQLException ex) {
            throw translateSqlException("Failed to retrieve donors", ex);
        }
    }

    @Override
    public List<Donor> findAvailableByBloodGroup(BloodGroup bloodGroup) {
        Objects.requireNonNull(bloodGroup, "BloodGroup must not be null");
        String sql = BASE_SELECT + """
                 WHERE availability_status = 'AVAILABLE'
                   AND blood_group = ?
                 ORDER BY last_donation_date ASC, id ASC
                """;
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, bloodGroup.dbCode());
            try (ResultSet rs = ps.executeQuery()) {
                List<Donor> donors = new ArrayList<>();
                while (rs.next()) {
                    donors.add(mapRow(rs));
                }
                return donors;
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to retrieve available donors for " + bloodGroup, ex);
        }
    }

    @Override
    public Donor update(Donor donor) {
        Objects.requireNonNull(donor, "Donor must not be null");
        if (donor.getId() == null) {
            throw new IllegalArgumentException("Cannot update a donor without an existing id.");
        }
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_SQL)) {
            ps.setString(1, donor.getFullName());
            ps.setString(2, donor.getBloodGroup().dbCode());
            ps.setString(3, donor.getCity());
            ps.setString(4, donor.getState());
            ps.setString(5, donor.getPostalCode());
            ps.setString(6, donor.getContactNumber());
            ps.setString(7, donor.getEmail());
            ps.setString(8, donor.getAvailabilityStatus().dbCode());
            ps.setBoolean(9, donor.isConsentToShareContact());
            if (donor.getNotes() != null) {
                ps.setString(10, donor.getNotes());
            } else {
                ps.setNull(10, Types.VARCHAR);
            }
            ps.setLong(11, donor.getId());

            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new EntityNotFoundException("Donor not found with id=" + donor.getId());
            }
            return findById(donor.getId()).orElseThrow(() ->
                    new EntityNotFoundException("Donor not found with id=" + donor.getId()));
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw new DuplicateEntityException("Another donor already uses the same email.", ex);
        } catch (SQLException ex) {
            throw translateSqlException("Failed to update donor id=" + donor.getId(), ex);
        }
    }

    @Override
    public void updateAvailability(long donorId, DonorAvailabilityStatus status) {
        Objects.requireNonNull(status, "Availability status must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_AVAILABILITY_SQL)) {
            ps.setString(1, status.dbCode());
            ps.setLong(2, donorId);
            if (ps.executeUpdate() == 0) {
                throw new EntityNotFoundException("Donor not found with id=" + donorId);
            }
        } catch (SQLException ex) {
            throw translateSqlException("Failed to update donor availability for id=" + donorId, ex);
        }
    }

    private static Donor mapRow(ResultSet rs) throws SQLException {
        Date lastDonation = rs.getDate("last_donation_date");
        return new Donor(
                rs.getLong("id"),
                rs.getString("donor_code"),
                rs.getString("full_name"),
                BloodGroup.fromDbCode(rs.getString("blood_group")),
                rs.getString("city"),
                rs.getString("state_region"),
                rs.getString("postal_code"),
                rs.getString("contact_phone"),
                rs.getString("contact_email"),
                DonorAvailabilityStatus.fromDbCode(rs.getString("availability_status")),
                rs.getBoolean("consent_to_share_contact"),
                lastDonation != null ? lastDonation.toLocalDate() : null,
                rs.getString("notes"),
                toLocalDateTime(rs.getTimestamp("created_at")),
                toLocalDateTime(rs.getTimestamp("updated_at"))
        );
    }

    private static LocalDateTime toLocalDateTime(Timestamp ts) {
        return ts != null ? ts.toLocalDateTime() : null;
    }

    private static DatabaseException translateSqlException(String message, SQLException ex) {
        if (ex.getErrorCode() == 1062) {
            throw new DuplicateEntityException(message + ": duplicate key violation", ex);
        }
        return new DatabaseException(message + " (SQLState=" + ex.getSQLState() + ")", ex);
    }
}
