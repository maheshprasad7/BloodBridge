package com.bloodbridge.infrastructure.repository;

import com.bloodbridge.common.exception.DatabaseException;
import com.bloodbridge.domain.enums.BloodComponent;
import com.bloodbridge.domain.enums.BloodGroup;
import com.bloodbridge.domain.model.DonationHistoryRecord;
import com.bloodbridge.infrastructure.database.ConnectionFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * JDBC implementation of {@link DonationHistoryRepository} backed by MySQL 8+.
 */
public class JdbcDonationHistoryRepository implements DonationHistoryRepository {

    private static final String BASE_SELECT = """
            SELECT id, donation_code, donor_id, request_id, donor_response_id, hospital_id,
                   blood_group, component, donation_date, units_donated, confirmed_by,
                   outcome_notes, created_at
            FROM donation_history
            """;

    private final ConnectionFactory connectionFactory;

    public JdbcDonationHistoryRepository(ConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "ConnectionFactory must not be null");
    }

    @Override
    public List<DonationHistoryRecord> findByDonorId(long donorId) {
        String sql = BASE_SELECT + " WHERE donor_id = ? ORDER BY donation_date DESC, id DESC";
        return queryList(sql, donorId, "Failed to retrieve donation history for donorId=" + donorId);
    }

    @Override
    public List<DonationHistoryRecord> findByHospitalId(long hospitalId) {
        String sql = BASE_SELECT + " WHERE hospital_id = ? ORDER BY donation_date DESC, id DESC";
        return queryList(sql, hospitalId, "Failed to retrieve donation history for hospitalId=" + hospitalId);
    }

    private List<DonationHistoryRecord> queryList(String sql, long idParam, String errorMsg) {
        try (Connection connection = connectionFactory.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, idParam);
            try (ResultSet rs = ps.executeQuery()) {
                List<DonationHistoryRecord> records = new ArrayList<>();
                while (rs.next()) {
                    records.add(mapRow(rs));
                }
                return records;
            }
        } catch (SQLException ex) {
            throw new DatabaseException(errorMsg, ex);
        }
    }

    private static DonationHistoryRecord mapRow(ResultSet rs) throws SQLException {
        long requestIdRaw = rs.getLong("request_id");
        Long requestId = rs.wasNull() ? null : requestIdRaw;
        long responseIdRaw = rs.getLong("donor_response_id");
        Long responseId = rs.wasNull() ? null : responseIdRaw;
        Timestamp createdTs = rs.getTimestamp("created_at");
        LocalDateTime createdAt = createdTs != null ? createdTs.toLocalDateTime() : null;

        return new DonationHistoryRecord(
                rs.getLong("id"),
                rs.getString("donation_code"),
                rs.getLong("donor_id"),
                requestId,
                responseId,
                rs.getLong("hospital_id"),
                BloodGroup.fromDbCode(rs.getString("blood_group")),
                BloodComponent.fromDbCode(rs.getString("component")),
                rs.getDate("donation_date").toLocalDate(),
                rs.getInt("units_donated"),
                rs.getString("confirmed_by"),
                rs.getString("outcome_notes"),
                createdAt
        );
    }
}
