package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** A player's place in a team's squad (LLD §B.2). applicant_id is DB-unique: sold only once (BR-AUC-07/08). */
@Repository
public class SquadMemberRepository {

    public record MemberRow(UUID id, UUID tournamentId, UUID teamId, UUID applicantId, String role, int price,
                            String acquiredVia, Integer round, UUID lotId, String status, Instant acquiredAt,
                            Instant withdrawnAt, String withdrawnReason, UUID replacesMemberId) {
    }

    private static final String COLS = """
            id, tournament_id, team_id, applicant_id, role, price, acquired_via, round, lot_id, status,
            acquired_at, withdrawn_at, withdrawn_reason, replaces_member_id""";

    private final JdbcClient jdbc;

    public SquadMemberRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID teamId, UUID applicantId, String role, int price, String acquiredVia,
                       Integer round, UUID lotId, UUID replacesMemberId) {
        jdbc.sql("""
                INSERT INTO squad_member (id, tournament_id, team_id, applicant_id, role, price, acquired_via,
                                          round, lot_id, replaces_member_id)
                VALUES (:id, :tid, :team, :applicant, :role, :price, :via, :round, :lot, :replaces)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("applicant", applicantId)
                .param("role", role).param("price", price).param("via", acquiredVia).param("round", round)
                .param("lot", lotId).param("replaces", replacesMemberId).update();
    }

    public Optional<MemberRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM squad_member WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(SquadMemberRepository::map).optional();
    }

    public Optional<MemberRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM squad_member WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(SquadMemberRepository::map).optional();
    }

    public List<MemberRow> listByTournament(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM squad_member WHERE tournament_id = :tid ORDER BY acquired_at")
                .param("tid", tid).query(SquadMemberRepository::map).list();
    }

    public List<MemberRow> listByTeam(UUID tid, UUID teamId) {
        return jdbc.sql("SELECT " + COLS + " FROM squad_member WHERE tournament_id = :tid AND team_id = :team ORDER BY acquired_at")
                .param("tid", tid).param("team", teamId).query(SquadMemberRepository::map).list();
    }

    /** Applicants already in a squad (sold, automatic or replaced) - the complement of "remaining" (LLD §B.3). */
    public Set<UUID> applicantIds(UUID tid) {
        return listByTournament(tid).stream().map(MemberRow::applicantId).collect(Collectors.toSet());
    }

    public void withdraw(UUID tid, UUID id, String reason) {
        jdbc.sql("""
                UPDATE squad_member SET status = 'WITHDRAWN', withdrawn_at = now(), withdrawn_reason = :reason
                WHERE tournament_id = :tid AND id = :id AND status = 'ACTIVE'""")
                .param("reason", reason).param("tid", tid).param("id", id).update();
    }

    public boolean alreadyReplaced(UUID tid, UUID memberId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM squad_member WHERE tournament_id = :tid AND replaces_member_id = :id)
                    OR EXISTS (SELECT 1 FROM purse_entry WHERE tournament_id = :tid AND squad_member_id = :id
                               AND kind = 'REPLACEMENT_REFUND')
                """)
                .param("tid", tid).param("id", memberId).query(Boolean.class).single();
    }

    static MemberRow map(ResultSet rs, int n) throws SQLException {
        Object round = rs.getObject("round");
        return new MemberRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), (UUID) rs.getObject("team_id"),
                (UUID) rs.getObject("applicant_id"), rs.getString("role"), rs.getInt("price"), rs.getString("acquired_via"),
                round == null ? null : ((Number) round).intValue(), (UUID) rs.getObject("lot_id"), rs.getString("status"),
                ts(rs, "acquired_at"), ts(rs, "withdrawn_at"), rs.getString("withdrawn_reason"),
                (UUID) rs.getObject("replaces_member_id"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
