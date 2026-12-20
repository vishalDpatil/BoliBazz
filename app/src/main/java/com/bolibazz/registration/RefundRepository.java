package com.bolibazz.registration;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** One refund per applicant (BR-FEE-01 to 03), private to the organizer. */
@Repository
public class RefundRepository {

    public record RefundRow(UUID id, UUID tournamentId, UUID applicantId, String reasonCode, int proposedAmount,
                            int recordedAmount, String reasonText, UUID recordedBy, Instant recordedAt) {
    }

    private static final String COLS = """
            id, tournament_id, applicant_id, reason_code, proposed_amount, recorded_amount, reason_text,
            recorded_by, recorded_at""";

    private final JdbcClient jdbc;

    public RefundRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID applicantId, String reasonCode, int proposedAmount, int recordedAmount,
                       String reasonText, UUID recordedBy) {
        jdbc.sql("""
                INSERT INTO refund (id, tournament_id, applicant_id, reason_code, proposed_amount, recorded_amount,
                                    reason_text, recorded_by)
                VALUES (:id, :tid, :applicant, :code, :proposed, :recorded, :reasonText, :by)""")
                .param("id", id).param("tid", tid).param("applicant", applicantId).param("code", reasonCode)
                .param("proposed", proposedAmount).param("recorded", recordedAmount).param("reasonText", reasonText)
                .param("by", recordedBy).update();
    }

    public List<RefundRow> list(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM refund WHERE tournament_id = :tid ORDER BY recorded_at DESC")
                .param("tid", tid).query(RefundRepository::map).list();
    }

    public java.util.Optional<RefundRow> findByApplicant(UUID tid, UUID applicantId) {
        return jdbc.sql("SELECT " + COLS + " FROM refund WHERE tournament_id = :tid AND applicant_id = :applicant")
                .param("tid", tid).param("applicant", applicantId).query(RefundRepository::map).optional();
    }

    static RefundRow map(ResultSet rs, int n) throws SQLException {
        return new RefundRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("applicant_id"), rs.getString("reason_code"), rs.getInt("proposed_amount"),
                rs.getInt("recorded_amount"), rs.getString("reason_text"), (UUID) rs.getObject("recorded_by"),
                rs.getTimestamp("recorded_at").toInstant());
    }
}
