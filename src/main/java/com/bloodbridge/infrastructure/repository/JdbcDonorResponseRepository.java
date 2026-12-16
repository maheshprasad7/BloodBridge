package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.BloodBridgeException;
import com.bloodbridge.common.exception.BusinessRuleException;
import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.common.exception.DuplicateEntityException;
import com.bloodbridge.common.exception.EntityNotFoundException;
import com.bloodbridge.domain.enums.DonorResponseStatus;
import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.domain.model.DonorResponse;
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
 * JDBC implementation of {@link DonorResponseRepository} backed by MySQL 8+.
 */
public class JdbcDonorResponseRepository implements DonorResponseRepository {

    private static final String BASE_SELECT = """
            SELECT id, response_code, donor_id, request_id, response_status,
                   share_contact_consent, donor_message, hospital_notes, reviewed_by,
                   responded_at, reviewed_at, completed_at, created_at, updated_at
            FROM donor_responses
            """;

    private static final String INSERT_SQL = """
            INSERT INTO donor_responses (
                response_code, donor_id, request_id, response_status,
                share_contact_consent, donor_message, responded_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE_SQL = """
            UPDATE donor_responses
            SET response_status = ?,
                hospital_notes = ?,
                reviewed_by = ?,
                reviewed_at = ?,
                completed_at = ?
            WHERE id = ?
            """;

    private static final String COMPLETE_RESPONSE_SQL = """
            UPDATE donor_responses
            SET response_status = 'COMPLETED',
                hospital_notes = ?,
                reviewed_by = ?,
                completed_at = ?
            WHERE id = ?
              AND response_status = 'ACCEPTED'
            """;

    private static final String INSERT_DONATION_HISTORY_SQL = """
            INSERT INTO donation_history (
                donation_code, donor_id, request_id, donor_response_id, hospital_id,
                blood_group, component, donation_date, units_donated, confirmed_by, outcome_notes
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE_DONOR_LAST_DONATION_SQL = """
            UPDATE donors
            SET last_donation_date = CASE
                WHEN last_donation_date IS NULL OR last_donation_date < ? THEN ?
                ELSE last_donation_date
            END
            WHERE id = ?
            """;

    private final ConnectionFactory connectionFactory;

    public JdbcDonorResponseRepository(ConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "ConnectionFactory must not be null");
    }

    @Override
    public DonorResponse save(DonorResponse response) {
        Objects.requireNonNull(response, "DonorResponse must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, response.getResponseCode());
            ps.setLong(2, response.getDonorId());
            ps.setLong(3, response.getRequestId());
            ps.setString(4, response.getStatus().dbCode());
            ps.setBoolean(5, response.isShareContactConsent());
            setNullableString(ps, 6, response.getDonorMessage());
            ps.setTimestamp(7, Timestamp.valueOf(response.getRespondedAt()));

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new DatabaseException("Failed to retrieve generated ID for donor response.");
                }
                long id = keys.getLong(1);
                return findById(id).orElseThrow(() ->
                        new DatabaseException("Donor response was inserted but could not be reloaded (id=" + id + ")."));
            }
        } catch (SQLIntegrityConstraintViolationException ex) {
            if (ex.getErrorCode() == 1062) {
                throw new DuplicateEntityException(
                        "An active volunteer response already exists for this donor and request.", ex
                );
            }
            throw new DatabaseException("Integrity violation saving donor response.", ex);
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to save donor response", ex);
        }
    }

    @Override
    public Optional<DonorResponse> findById(long id) {
        String sql = BASE_SELECT + " WHERE id = ?";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to find donor response id=" + id, ex);
        }
    }

    @Override
    public Optional<DonorResponse> findActiveByDonorAndRequest(long donorId, long requestId) {
        String sql = BASE_SELECT + """
                 WHERE donor_id = ?
                   AND request_id = ?
                   AND response_status IN ('PENDING', 'CONTACTED', 'ACCEPTED')
                """;
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, donorId);
            ps.setLong(2, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to check active donor response", ex);
        }
    }

    @Override
    public List<DonorResponse> findByDonorId(long donorId) {
        String sql = BASE_SELECT + " WHERE donor_id = ? ORDER BY responded_at DESC, id DESC";
        return queryList(sql, donorId, "Failed to find responses for donorId=" + donorId);
    }

    @Override
    public List<DonorResponse> findByRequestId(long requestId) {
        String sql = BASE_SELECT + " WHERE request_id = ? ORDER BY responded_at ASC, id ASC";
        return queryList(sql, requestId, "Failed to find responses for requestId=" + requestId);
    }

    @Override
    public List<DonorResponse> findAll() {
        String sql = BASE_SELECT + " ORDER BY responded_at DESC, id DESC";
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<DonorResponse> list = new ArrayList<>();
            while (rs.next()) {
                list.add(mapRow(rs));
            }
            return list;
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to load donor responses", ex);
        }
    }

    @Override
    public DonorResponse update(DonorResponse response) {
        Objects.requireNonNull(response, "DonorResponse must not be null");
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(UPDATE_SQL)) {
            ps.setString(1, response.getStatus().dbCode());
            setNullableString(ps, 2, response.getHospitalNotes());
            setNullableString(ps, 3, response.getReviewedBy());
            setNullableTimestamp(ps, 4, response.getReviewedAt());
            setNullableTimestamp(ps, 5, response.getCompletedAt());
            ps.setLong(6, response.getId());

            if (ps.executeUpdate() == 0) {
                throw new EntityNotFoundException("Donor response not found with id=" + response.getId());
            }
            return findById(response.getId()).orElseThrow(() ->
                    new EntityNotFoundException("Donor response not found with id=" + response.getId()));
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to update donor response id=" + response.getId(), ex);
        }
    }

    @Override
    public DonationHistoryRecord confirmCompletedDonationAtomically(
            DonorResponse completedResponse,
            DonationHistoryRecord historyRecord
    ) {
        Objects.requireNonNull(completedResponse, "Completed response must not be null");
        Objects.requireNonNull(historyRecord, "History record must not be null");

        try (Connection connection = connectionFactory.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try {
                try (PreparedStatement psResp = connection.prepareStatement(COMPLETE_RESPONSE_SQL)) {
                    setNullableString(psResp, 1, completedResponse.getHospitalNotes());
                    setNullableString(psResp, 2, completedResponse.getReviewedBy());
                    psResp.setTimestamp(3, Timestamp.valueOf(completedResponse.getCompletedAt()));
                    psResp.setLong(4, completedResponse.getId());
                    if (psResp.executeUpdate() != 1) {
                        throw new BusinessRuleException(
                                "Donor response must be in ACCEPTED status before confirming completion."
                        );
                    }
                }

                long generatedHistoryId;
                try (PreparedStatement psHist = connection.prepareStatement(
                        INSERT_DONATION_HISTORY_SQL, Statement.RETURN_GENERATED_KEYS)) {
                    psHist.setString(1, historyRecord.getDonationCode());
                    psHist.setLong(2, historyRecord.getDonorId());
                    if (historyRecord.getRequestId() != null) {
                        psHist.setLong(3, historyRecord.getRequestId());
                    } else {
                        psHist.setNull(3, Types.BIGINT);
                    }
                    if (historyRecord.getDonorResponseId() != null) {
                        psHist.setLong(4, historyRecord.getDonorResponseId());
                    } else {
                        psHist.setNull(4, Types.BIGINT);
                    }
                    psHist.setLong(5, historyRecord.getHospitalId());
                    psHist.setString(6, historyRecord.getBloodGroup().dbCode());
                    psHist.setString(7, historyRecord.getComponent().dbCode());
                    psHist.setDate(8, Date.valueOf(historyRecord.getDonationDate()));
                    psHist.setInt(9, historyRecord.getUnitsDonated());
                    psHist.setString(10, historyRecord.getConfirmedBy());
                    setNullableString(psHist, 11, historyRecord.getOutcomeNotes());
                    psHist.executeUpdate();

                    try (ResultSet keys = psHist.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new DatabaseException("Failed to retrieve generated donation history ID.");
                        }
                        generatedHistoryId = keys.getLong(1);
                    }
                }

                try (PreparedStatement psDonor = connection.prepareStatement(UPDATE_DONOR_LAST_DONATION_SQL)) {
                    Date donationSqlDate = Date.valueOf(historyRecord.getDonationDate());
                    psDonor.setDate(1, donationSqlDate);
                    psDonor.setDate(2, donationSqlDate);
                    psDonor.setLong(3, historyRecord.getDonorId());
                    psDonor.executeUpdate();
                }

                connection.commit();
                return new DonationHistoryRecord(
                        generatedHistoryId,
                        historyRecord.getDonationCode(),
                        historyRecord.getDonorId(),
                        historyRecord.getRequestId(),
                        historyRecord.getDonorResponseId(),
                        historyRecord.getHospitalId(),
                        historyRecord.getBloodGroup(),
                        historyRecord.getComponent(),
                        historyRecord.getDonationDate(),
                        historyRecord.getUnitsDonated(),
                        historyRecord.getConfirmedBy(),
                        historyRecord.getOutcomeNotes(),
                        LocalDateTime.now()
                );
            } catch (Exception ex) {
                rollbackQuietly(connection, ex);
                if (ex instanceof BloodBridgeException bbe) {
                    throw bbe;
                }
                if (ex instanceof SQLIntegrityConstraintViolationException
                        || (ex instanceof SQLException sqlEx && sqlEx.getErrorCode() == 1062)) {
                    throw new DuplicateEntityException("Donation already recorded for this response.", ex);
                }
                throw new DatabaseException("Donation completion transaction failed and was rolled back.", ex);
            } finally {
                restoreAutoCommitQuietly(connection, originalAutoCommit);
            }
        } catch (SQLException ex) {
            throw new DatabaseException("Failed to manage JDBC connection for donation completion.", ex);
        }
    }

    private List<DonorResponse> queryList(String sql, long idParam, String errorMsg) {
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, idParam);
            try (ResultSet rs = ps.executeQuery()) {
                List<DonorResponse> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
                return list;
            }
        } catch (SQLException ex) {
            throw new DatabaseException(errorMsg, ex);
        }
    }

    private static DonorResponse mapRow(ResultSet rs) throws SQLException {
        return new DonorResponse(
                rs.getLong("id"),
                rs.getString("response_code"),
                rs.getLong("donor_id"),
                rs.getLong("request_id"),
                DonorResponseStatus.fromDbCode(rs.getString("response_status")),
                rs.getBoolean("share_contact_consent"),
                rs.getString("donor_message"),
                rs.getString("hospital_notes"),
                rs.getString("reviewed_by"),
                toLocalDateTime(rs.getTimestamp("responded_at")),
                toLocalDateTime(rs.getTimestamp("reviewed_at")),
                toLocalDateTime(rs.getTimestamp("completed_at")),
                toLocalDateTime(rs.getTimestamp("created_at")),
                toLocalDateTime(rs.getTimestamp("updated_at"))
        );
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
            // Connection closes immediately.
        }
    }
}
