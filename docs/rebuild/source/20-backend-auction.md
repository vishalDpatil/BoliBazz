# Backend source: package com.bolibazz.auction

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/auction/AuctionBidRepository.java` | 72 |
| `app/src/main/java/com/bolibazz/auction/AuctionController.java` | 106 |
| `app/src/main/java/com/bolibazz/auction/AuctionDtos.java` | 73 |
| `app/src/main/java/com/bolibazz/auction/AuctionEventRepository.java` | 83 |
| `app/src/main/java/com/bolibazz/auction/AuctionLotRepository.java` | 94 |
| `app/src/main/java/com/bolibazz/auction/AuctionRepository.java` | 124 |
| `app/src/main/java/com/bolibazz/auction/AuctionService.java` | 585 |
| `app/src/main/java/com/bolibazz/auction/AuctionStateBuilder.java` | 113 |
| `app/src/main/java/com/bolibazz/auction/AuctionViewService.java` | 171 |
| `app/src/main/java/com/bolibazz/auction/AuctionViewerController.java` | 52 |
| `app/src/main/java/com/bolibazz/auction/PublicAuctionDtos.java` | 51 |
| `app/src/main/java/com/bolibazz/auction/PurseEntryRepository.java` | 58 |
| `app/src/main/java/com/bolibazz/auction/SquadController.java` | 56 |
| `app/src/main/java/com/bolibazz/auction/SquadDtos.java` | 44 |
| `app/src/main/java/com/bolibazz/auction/SquadMemberRepository.java` | 95 |
| `app/src/main/java/com/bolibazz/auction/SquadService.java` | 267 |
| `app/src/main/java/com/bolibazz/auction/TopUpService.java` | 89 |
| `app/src/main/java/com/bolibazz/auction/TopupActivationRepository.java` | 45 |
| `app/src/main/java/com/bolibazz/auction/rules/AllocationSolver.java` | 429 |
| `app/src/main/java/com/bolibazz/auction/rules/AuctionDraw.java` | 21 |
| `app/src/main/java/com/bolibazz/auction/rules/AuctionState.java` | 40 |
| `app/src/main/java/com/bolibazz/auction/rules/BidRules.java` | 55 |

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionBidRepository.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionBidRepository.java`
```java
package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Bids on one lot (LLD §B.2). The current highest bid is the highest-seq ACTIVE bid. */
@Repository
public class AuctionBidRepository {

    public record BidRow(UUID id, UUID tournamentId, UUID lotId, UUID teamId, int amount, int seq, String status,
                         UUID createdBy, Instant createdAt, Instant undoneAt, UUID undoneBy) {
    }

    private static final String COLS = """
            id, tournament_id, lot_id, team_id, amount, seq, status, created_by, created_at, undone_at, undone_by""";

    private final JdbcClient jdbc;

    public AuctionBidRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID lotId, UUID teamId, int amount, int seq, UUID createdBy) {
        jdbc.sql("""
                INSERT INTO auction_bid (id, tournament_id, lot_id, team_id, amount, seq, created_by)
                VALUES (:id, :tid, :lot, :team, :amount, :seq, :by)""")
                .param("id", id).param("tid", tid).param("lot", lotId).param("team", teamId).param("amount", amount)
                .param("seq", seq).param("by", createdBy).update();
    }

    public List<BidRow> listByLot(UUID tid, UUID lotId) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_bid WHERE tournament_id = :tid AND lot_id = :lot ORDER BY seq")
                .param("tid", tid).param("lot", lotId).query(AuctionBidRepository::map).list();
    }

    public Optional<BidRow> highestActive(UUID tid, UUID lotId) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_bid WHERE tournament_id = :tid AND lot_id = :lot"
                + " AND status = 'ACTIVE' ORDER BY seq DESC LIMIT 1")
                .param("tid", tid).param("lot", lotId).query(AuctionBidRepository::map).optional();
    }

    public int maxSeq(UUID tid, UUID lotId) {
        return jdbc.sql("SELECT COALESCE(max(seq), 0) FROM auction_bid WHERE tournament_id = :tid AND lot_id = :lot")
                .param("tid", tid).param("lot", lotId).query(Integer.class).single();
    }

    public void undo(UUID tid, UUID id, UUID undoneBy) {
        jdbc.sql("""
                UPDATE auction_bid SET status = 'UNDONE', undone_at = now(), undone_by = :by
                WHERE tournament_id = :tid AND id = :id""")
                .param("by", undoneBy).param("tid", tid).param("id", id).update();
    }

    static BidRow map(ResultSet rs, int n) throws SQLException {
        return new BidRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), (UUID) rs.getObject("lot_id"),
                (UUID) rs.getObject("team_id"), rs.getInt("amount"), rs.getInt("seq"), rs.getString("status"),
                (UUID) rs.getObject("created_by"), ts(rs, "created_at"), ts(rs, "undone_at"),
                (UUID) rs.getObject("undone_by"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionController.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionController.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.AuctionDtos.*;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.RequestHeaders;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Organizer API for module 3 (LLD §B.5). Ownership is checked in the service on every call. */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/auction")
public class AuctionController {

    private final AuctionService service;
    private final TopUpService topUps;

    public AuctionController(AuctionService service, TopUpService topUps) {
        this.service = service;
        this.topUps = topUps;
    }

    @GetMapping
    public AuctionStateView get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.get(user, tid);
    }

    @PostMapping("/start")
    public AuctionStateView start(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.start(user, tid);
    }

    @PostMapping("/next")
    public AuctionStateView next(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                 @RequestHeader("If-Match") String ifMatch,
                                 @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return service.next(user, tid, RequestHeaders.parseVersion(ifMatch), RequestHeaders.parseIdempotencyKey(idempotencyKey));
    }

    @PostMapping("/lots/{lotId}/bids")
    public ResponseEntity<AuctionStateView> bid(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch,
                                                @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                @RequestBody AuctionBidRequest body) {
        if (body == null || body.teamId() == null || body.amount() == null) {
            throw ApiException.unprocessable("BID_INVALID", "A team and an amount are required.");
        }
        AuctionBidResult r = service.bid(user, tid, lotId, body.teamId(), body.amount(),
                RequestHeaders.parseVersion(ifMatch), RequestHeaders.parseIdempotencyKey(idempotencyKey));
        if (r.blocked()) {
            // P-45: the block was already committed as an event; only the response is a failure.
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, r.violation().code(), r.violation().message(),
                    List.of(r.violation()), Map.of("state", r.state()));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(r.state());
    }

    @PostMapping("/lots/{lotId}/undo")
    public AuctionStateView undo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                 @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch) {
        return service.undoLastBid(user, tid, lotId, RequestHeaders.parseVersion(ifMatch));
    }

    @PostMapping("/lots/{lotId}/close")
    public AuctionCloseResult close(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                    @PathVariable UUID lotId, @RequestHeader("If-Match") String ifMatch,
                                    @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return service.close(user, tid, lotId, RequestHeaders.parseVersion(ifMatch), RequestHeaders.parseIdempotencyKey(idempotencyKey));
    }

    @PostMapping("/topups")
    public AuctionStateView topUp(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                  @RequestHeader("If-Match") String ifMatch,
                                  @RequestHeader("Idempotency-Key") String idempotencyKey,
                                  @RequestBody AuctionTopupRequest body) {
        if (body == null || body.teamId() == null) {
            throw ApiException.unprocessable("TEAM_REQUIRED", "A team is required.");
        }
        return topUps.activate(user, tid, body.teamId(), RequestHeaders.parseVersion(ifMatch), RequestHeaders.parseIdempotencyKey(idempotencyKey));
    }

    @PostMapping("/reset")
    public ResponseEntity<Void> reset(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                      @RequestHeader("If-Match") String ifMatch,
                                      @RequestBody(required = false) ResetAuctionRequest body) {
        service.resetAuction(user, tid, RequestHeaders.parseVersion(ifMatch), body);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/history")
    public List<AuctionEventView> history(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                          @RequestParam(defaultValue = "0") long afterSeq,
                                          @RequestParam(defaultValue = "200") int limit) {
        return service.history(user, tid, afterSeq, limit);
    }

    @GetMapping("/topups")
    public List<AuctionTopupActivationView> topups(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.topups(user, tid);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionDtos.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionDtos.java`
```java
package com.bolibazz.auction;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Organizer-facing API records for module 3 (LLD §B.5). Entities never leave the service layer. */
public final class AuctionDtos {

    private AuctionDtos() {
    }

    public record AuctionRoleLimit(int min, int max) {
    }

    public record AuctionSetProgress(String role, int left, int total) {
    }

    public record AuctionHighestBid(UUID teamId, String teamName, int amount) {
    }

    public record AuctionBidView(UUID bidId, UUID teamId, String teamName, int amount, String status, Instant createdAt) {
    }

    public record AuctionLotView(UUID lotId, UUID applicantId, String name, String photoUrl, String role,
                                 String priceGroup, int openingPrice, AuctionHighestBid highestBid,
                                 List<AuctionBidView> bids, int nextValidBid) {
    }

    /** {@code blockedCode} is null when the team can bid on the current lot's next valid amount; otherwise
     * one of {@code BidRules.teamFit}'s violation codes (TEAM_FULL, ROLE_MAXIMUM, PURSE_EXCEEDED), for the
     * "Tap a team" screen to show a short reason on the tile. Always null when there is no open lot. */
    public record AuctionTeamView(UUID teamId, String name, String logoUrl, int pointsLeft, int filled, int squadSize,
                                  Map<String, Integer> roleCounts, Map<String, AuctionRoleLimit> roleLimits,
                                  String blockedCode, String blockedMessage) {
    }

    public record AuctionTopupsView(int used, int max, int pointsPerTeam) {
    }

    public record AuctionStateView(String status, int round, String currentRole, AuctionSetProgress setProgress,
                                   AuctionLotView lot, List<AuctionTeamView> teams, AuctionTopupsView topups,
                                   int version) {
    }

    public record AuctionAutomaticSale(UUID applicantId, String applicantName, UUID teamId, String teamName, int price) {
    }

    public record AuctionCloseResult(AuctionStateView state, List<AuctionAutomaticSale> automaticSales) {
    }

    public record AuctionBidResult(boolean blocked, com.bolibazz.shared.Violation violation, AuctionStateView state) {
    }

    public record AuctionEventView(long seq, String type, Integer round, UUID lotId, UUID applicantId, String applicantName,
                                   UUID teamId, String teamName, Integer amount, String reasonCode, String message,
                                   String actorType, UUID actorId, Instant at) {
    }

    public record AuctionTopupActivationView(UUID teamId, String teamName, int seq, int round, int points, int feeInr,
                                             Instant activatedAt) {
    }

    public record AuctionBidRequest(UUID teamId, Integer amount) {
    }

    public record AuctionTopupRequest(UUID teamId) {
    }

    public record ResetAuctionRequest(String reason, String confirmText) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionEventRepository.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionEventRepository.java`
```java
package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Append-only auction history (LLD §B.2, BR-AUC-09). seq is allocated under the auction row's lock (P-43). */
@Repository
public class AuctionEventRepository {

    public record EventRow(UUID id, UUID tournamentId, long seq, String type, Integer round, UUID lotId,
                           UUID applicantId, UUID teamId, Integer amount, String reasonCode, String message,
                           boolean isPublic, String actorType, UUID actorId, UUID idempotencyKey, Instant at) {
    }

    private static final String COLS = """
            id, tournament_id, seq, type, round, lot_id, applicant_id, team_id, amount, reason_code, message,
            public, actor_type, actor_id, idempotency_key, at""";

    private final JdbcClient jdbc;

    public AuctionEventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long nextSeq(UUID tid) {
        return jdbc.sql("SELECT COALESCE(max(seq), 0) + 1 FROM auction_event WHERE tournament_id = :tid")
                .param("tid", tid).query(Long.class).single();
    }

    public void insert(UUID id, UUID tid, long seq, String type, Integer round, UUID lotId, UUID applicantId,
                       UUID teamId, Integer amount, String reasonCode, String message, boolean isPublic,
                       String actorType, UUID actorId, UUID idempotencyKey) {
        jdbc.sql("""
                INSERT INTO auction_event (id, tournament_id, seq, type, round, lot_id, applicant_id, team_id,
                                           amount, reason_code, message, public, actor_type, actor_id, idempotency_key)
                VALUES (:id, :tid, :seq, :type, :round, :lot, :applicant, :team, :amount, :reasonCode, :message,
                        :pub, :actorType, :actorId, :key)""")
                .param("id", id).param("tid", tid).param("seq", seq).param("type", type).param("round", round)
                .param("lot", lotId).param("applicant", applicantId).param("team", teamId).param("amount", amount)
                .param("reasonCode", reasonCode).param("message", message).param("pub", isPublic)
                .param("actorType", actorType).param("actorId", actorId).param("key", idempotencyKey).update();
    }

    public boolean existsByIdempotencyKey(UUID tid, UUID key) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM auction_event WHERE tournament_id = :tid AND idempotency_key = :key)")
                .param("tid", tid).param("key", key).query(Boolean.class).single();
    }

    /** Organizer history: every event, including blocks (BR-AUC-09). */
    public List<EventRow> listAfter(UUID tid, long afterSeq, int limit) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_event WHERE tournament_id = :tid AND seq > :after"
                + " ORDER BY seq LIMIT :limit")
                .param("tid", tid).param("after", afterSeq).param("limit", limit).query(AuctionEventRepository::map).list();
    }

    /** Public history: public events only (P-46: no blocked bids). */
    public List<EventRow> listPublicAfter(UUID tid, long afterSeq, int limit) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_event WHERE tournament_id = :tid AND seq > :after AND public"
                + " ORDER BY seq LIMIT :limit")
                .param("tid", tid).param("after", afterSeq).param("limit", limit).query(AuctionEventRepository::map).list();
    }

    public long maxSeq(UUID tid) {
        return jdbc.sql("SELECT COALESCE(max(seq), 0) FROM auction_event WHERE tournament_id = :tid")
                .param("tid", tid).query(Long.class).single();
    }

    static EventRow map(ResultSet rs, int n) throws SQLException {
        Object amount = rs.getObject("amount");
        Object round = rs.getObject("round");
        return new EventRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getLong("seq"),
                rs.getString("type"), round == null ? null : ((Number) round).intValue(), (UUID) rs.getObject("lot_id"),
                (UUID) rs.getObject("applicant_id"), (UUID) rs.getObject("team_id"),
                amount == null ? null : ((Number) amount).intValue(), rs.getString("reason_code"), rs.getString("message"),
                rs.getBoolean("public"), rs.getString("actor_type"), (UUID) rs.getObject("actor_id"),
                (UUID) rs.getObject("idempotency_key"), rs.getTimestamp("at").toInstant());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionLotRepository.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionLotRepository.java`
```java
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

/** One bidding opportunity for one player in one round (LLD §B.2). */
@Repository
public class AuctionLotRepository {

    public record LotRow(UUID id, UUID tournamentId, UUID applicantId, int round, String role, int openingPrice,
                         String priceGroupName, int drawSeq, String status, Instant closedAt) {
    }

    private static final String COLS = """
            id, tournament_id, applicant_id, round, role, opening_price, price_group_name, draw_seq, status, closed_at""";

    private final JdbcClient jdbc;

    public AuctionLotRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID applicantId, int round, String role, int openingPrice,
                       String priceGroupName, int drawSeq) {
        jdbc.sql("""
                INSERT INTO auction_lot (id, tournament_id, applicant_id, round, role, opening_price,
                                          price_group_name, draw_seq)
                VALUES (:id, :tid, :applicant, :round, :role, :price, :group, :seq)""")
                .param("id", id).param("tid", tid).param("applicant", applicantId).param("round", round)
                .param("role", role).param("price", openingPrice).param("group", priceGroupName).param("seq", drawSeq)
                .update();
    }

    public Optional<LotRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(AuctionLotRepository::map).optional();
    }

    public Optional<LotRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(AuctionLotRepository::map).optional();
    }

    public List<LotRow> listByRound(UUID tid, int round) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid AND round = :round ORDER BY draw_seq")
                .param("tid", tid).param("round", round).query(AuctionLotRepository::map).list();
    }

    public List<LotRow> listByStatus(UUID tid, String status) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid AND status = :s ORDER BY draw_seq")
                .param("tid", tid).param("s", status).query(AuctionLotRepository::map).list();
    }

    public List<LotRow> listByTournament(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid ORDER BY round, draw_seq")
                .param("tid", tid).query(AuctionLotRepository::map).list();
    }

    /** Applicants who already have a lot in this round (BR-RND-03: one opportunity per round). */
    public Set<UUID> applicantIdsDrawnInRound(UUID tid, int round) {
        return listByRound(tid, round).stream().map(LotRow::applicantId).collect(Collectors.toSet());
    }

    public int maxDrawSeq(UUID tid, int round) {
        return jdbc.sql("SELECT COALESCE(max(draw_seq), 0) FROM auction_lot WHERE tournament_id = :tid AND round = :round")
                .param("tid", tid).param("round", round).query(Integer.class).single();
    }

    public void close(UUID tid, UUID id, String status) {
        jdbc.sql("UPDATE auction_lot SET status = :s, closed_at = now() WHERE tournament_id = :tid AND id = :id")
                .param("s", status).param("tid", tid).param("id", id).update();
    }

    static LotRow map(ResultSet rs, int n) throws SQLException {
        return new LotRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("applicant_id"), rs.getInt("round"), rs.getString("role"),
                rs.getInt("opening_price"), rs.getString("price_group_name"), rs.getInt("draw_seq"),
                rs.getString("status"), ts(rs, "closed_at"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionRepository.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionRepository.java`
```java
package com.bolibazz.auction;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** One row per tournament, created at auction start (LLD §B.2). */
@Repository
public class AuctionRepository {

    public record AuctionRow(UUID tournamentId, String status, int round, List<String> setOrder, String currentRole,
                             UUID currentLotId, int topupsUsed, Instant startedAt, Instant finishedAt, int version) {
    }

    private static final String COLS = """
            tournament_id, status, round, set_order, current_role_name, current_lot_id, topups_used, started_at,
            finished_at, version""";

    private final JdbcClient jdbc;

    public AuctionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID tid) {
        jdbc.sql("INSERT INTO auction (tournament_id) VALUES (:tid)").param("tid", tid).update();
    }

    public Optional<AuctionRow> find(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM auction WHERE tournament_id = :tid")
                .param("tid", tid).query(AuctionRepository::map).optional();
    }

    /** Locks the row for the rest of the transaction: serializes every write for the tournament (P-43). */
    public Optional<AuctionRow> findForUpdate(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM auction WHERE tournament_id = :tid FOR UPDATE")
                .param("tid", tid).query(AuctionRepository::map).optional();
    }

    /** SET_DRAWN: records the newly drawn role in set_order and makes it current. */
    public void setOrder(UUID tid, List<String> setOrder, String currentRole) {
        jdbc.sql("""
                UPDATE auction SET set_order = CAST(:order AS text[]), current_role_name = :role, version = version + 1
                WHERE tournament_id = :tid""")
                .param("order", pgArray(setOrder)).param("role", currentRole).param("tid", tid).update();
    }

    public void openLot(UUID tid, UUID lotId) {
        jdbc.sql("UPDATE auction SET current_lot_id = :lot, version = version + 1 WHERE tournament_id = :tid")
                .param("lot", lotId).param("tid", tid).update();
    }

    public void closeLot(UUID tid) {
        jdbc.sql("UPDATE auction SET current_lot_id = NULL, version = version + 1 WHERE tournament_id = :tid")
                .param("tid", tid).update();
    }

    /** ROUND_2_STARTED: round 1 -> round 2, the set order and current role reset for the new round. */
    public void startRound2(UUID tid) {
        jdbc.sql("""
                UPDATE auction SET round = 2, set_order = '{}', current_role_name = NULL, version = version + 1
                WHERE tournament_id = :tid""").param("tid", tid).update();
    }

    public void finish(UUID tid) {
        jdbc.sql("""
                UPDATE auction SET status = 'FINISHED', finished_at = now(), version = version + 1
                WHERE tournament_id = :tid""").param("tid", tid).update();
    }

    /** Deletes all mutable auction/squad/purse state in FK order so a fresh auction can start. */
    public void resetAuctionData(UUID tid) {
        jdbc.sql("DELETE FROM purse_entry WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM topup_activation WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM squad_member WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM auction_bid WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("UPDATE auction SET current_lot_id = NULL WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM auction_lot WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM auction WHERE tournament_id = :tid").param("tid", tid).update();
    }

    /** Bumps the version only, for a write that changes no other auction column (a bid, an undo, an automatic sale). */
    public void touch(UUID tid) {
        jdbc.sql("UPDATE auction SET version = version + 1 WHERE tournament_id = :tid").param("tid", tid).update();
    }

    public void incrementTopupsUsed(UUID tid) {
        jdbc.sql("UPDATE auction SET topups_used = topups_used + 1, version = version + 1 WHERE tournament_id = :tid")
                .param("tid", tid).update();
    }

    private static String pgArray(List<String> values) {
        return values.stream().collect(Collectors.joining(",", "{", "}"));
    }

    static AuctionRow map(ResultSet rs, int n) throws SQLException {
        return new AuctionRow((UUID) rs.getObject("tournament_id"), rs.getString("status"), rs.getInt("round"),
                stringList(rs.getArray("set_order")), rs.getString("current_role_name"),
                (UUID) rs.getObject("current_lot_id"), rs.getInt("topups_used"),
                ts(rs, "started_at"), ts(rs, "finished_at"), rs.getInt("version"));
    }

    private static List<String> stringList(Array a) throws SQLException {
        if (a == null) {
            return List.of();
        }
        Object[] values = (Object[]) a.getArray();
        return Arrays.stream(values).map(String::valueOf).toList();
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionService.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionService.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.AuctionBidRepository.BidRow;
import com.bolibazz.auction.AuctionDtos.*;
import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.rules.AllocationSolver;
import com.bolibazz.auction.rules.AllocationSolver.Feasibility;
import com.bolibazz.auction.rules.AuctionDraw;
import com.bolibazz.auction.rules.AuctionState;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.auction.rules.BidRules;
import com.bolibazz.fixtures.MatchLineupRepository;
import com.bolibazz.fixtures.MatchRepository;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The auction itself: start, draw, bid, undo, close (LLD Â§B.4). Every write follows the fixed sequence
 * in the LLD: lock the tournament and the auction row, check the idempotency key, check If-Match, act,
 * write events, bump the version.
 */
@Service
public class AuctionService {

    private static final Logger log = LoggerFactory.getLogger(AuctionService.class);

    private final TournamentService tournamentService;
    private final TournamentRepository tournaments;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final AuctionRepository auctions;
    private final AuctionLotRepository lots;
    private final AuctionBidRepository bids;
    private final SquadMemberRepository squadMembers;
    private final PurseEntryRepository purseEntries;
    private final AuctionEventRepository events;
    private final TopupActivationRepository topupActivations;
    private final AuctionStateBuilder stateBuilder;
    private final MatchRepository matches;
    private final MatchLineupRepository lineups;
    private final Audit audit;
    private final TournamentEventService streamEvents;
    private final RandomGenerator rng = new Random();

    public AuctionService(TournamentService tournamentService, TournamentRepository tournaments, RulesRepository rulesRepo,
                          TeamRepository teams, ApplicantRepository applicants, AuctionRepository auctions,
                          AuctionLotRepository lots, AuctionBidRepository bids, SquadMemberRepository squadMembers,
                          PurseEntryRepository purseEntries, AuctionEventRepository events,
                          TopupActivationRepository topupActivations, AuctionStateBuilder stateBuilder,
                          MatchRepository matches, MatchLineupRepository lineups, Audit audit,
                          TournamentEventService streamEvents) {
        this.tournamentService = tournamentService;
        this.tournaments = tournaments;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.applicants = applicants;
        this.auctions = auctions;
        this.lots = lots;
        this.bids = bids;
        this.squadMembers = squadMembers;
        this.purseEntries = purseEntries;
        this.events = events;
        this.topupActivations = topupActivations;
        this.stateBuilder = stateBuilder;
        this.matches = matches;
        this.lineups = lineups;
        this.audit = audit;
        this.streamEvents = streamEvents;
    }

    // ================================================================== read

    @Transactional(readOnly = true)
    public AuctionStateView get(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        return view(auctions.find(tid).orElseThrow(AuctionService::notStarted));
    }

    @Transactional(readOnly = true)
    public List<AuctionEventView> history(SessionUser user, UUID tid, long afterSeq, int limit) {
        tournamentService.owned(user, tid);
        int safeLimit = Math.max(1, Math.min(limit, 500));
        Map<UUID, String> applicantNames = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, ApplicantRow::name, (a, b) -> a));
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, TeamRow::name));
        return events.listAfter(tid, afterSeq, safeLimit).stream()
                .map(e -> new AuctionEventView(e.seq(), e.type(), e.round(), e.lotId(), e.applicantId(),
                        e.applicantId() == null ? null : applicantNames.get(e.applicantId()), e.teamId(),
                        e.teamId() == null ? null : teamNames.get(e.teamId()), e.amount(), e.reasonCode(), e.message(),
                        e.actorType(), e.actorId(), e.at()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AuctionTopupActivationView> topups(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        Map<UUID, String> teamNames = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, TeamRow::name));
        return topupActivations.list(tid).stream()
                .map(a -> new AuctionTopupActivationView(a.teamId(), teamNames.get(a.teamId()), a.seq(), a.round(),
                        a.points(), a.feeInr(), a.activatedAt()))
                .toList();
    }

    // ================================================================== start

    @Transactional
    public AuctionStateView start(SessionUser user, UUID tid) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (t.auctionStartedAt() != null) {
            throw ApiException.unprocessable("AUCTION_ALREADY_STARTED", "The auction has already started.");
        }
        Rules rules = currentRules(tid);
        Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        PoolFeasibilityChecker.RoleCounts counts = applicants.approvedCounts(tid);
        if (counts.total() != limits.requiredPool()) {
            throw ApiException.unprocessable("POOL_NOT_FULL",
                    "The pool must be exactly " + limits.requiredPool() + " approved players to start (currently " + counts.total() + ").");
        }
        AuctionState initial = stateBuilder.build(tid, rules);
        Feasibility feasibility = AllocationSolver.check(initial);
        if (!feasibility.ok()) {
            Violation v = feasibility.violation();
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "AUCTION_INFEASIBLE", v.message(), List.of(v), Map.of());
        }
        tournaments.markAuctionStarted(tid); // C-38: locks the auction-settings fields (LockPolicy.AUCTION_FIELDS)
        auctions.insert(tid);
        for (TeamRow team : teams.list(tid)) {
            purseEntries.insert(Ids.newId(), tid, team.id(), "START", rules.purse(), null, null);
        }
        writeEvent(tid, "AUCTION_STARTED", 1, null, null, null, null, null, null, true, Audit.Actor.ORGANIZER, user.id(), null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "AUCTION_STARTED", "auction", tid, null, null);
        return view(auctions.find(tid).orElseThrow());
    }

    // ================================================================== reset

    @Transactional
    public void resetAuction(SessionUser user, UUID tid, int ifMatchVersion, ResetAuctionRequest body) {
        Gate g = gate(user, tid, null, ifMatchVersion);
        String reason = body == null || body.reason() == null ? "" : body.reason().trim();
        if (reason.length() < 5) {
            throw ApiException.unprocessable("REASON_REQUIRED",
                    "Give a reason of at least 5 characters for stopping and resetting the auction.");
        }
        String confirm = body.confirmText() == null ? "" : body.confirmText().trim();
        if (!"RESET AUCTION".equals(confirm)) {
            throw ApiException.unprocessable("CONFIRM_MISMATCH", "Type RESET AUCTION exactly to confirm.");
        }
        if (matches.anyNonScheduled(tid) || lineups.existsForTournament(tid)) {
            throw new ApiException(HttpStatus.CONFLICT, "AUCTION_RESET_BLOCKED",
                    "Cannot stop & reset the auction once lineups are set or matches have started.");
        }
        matches.deleteScheduled(tid);
        auctions.resetAuctionData(tid);
        tournaments.clearAuctionStarted(tid);
        writeEvent(tid, "AUCTION_RESET", g.auction().round(), null, null, null, null, null, reason, true,
                Audit.Actor.ORGANIZER, user.id(), null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "AUCTION_RESET", "auction", tid, null,
                Map.of("reason", reason));
    }

    // ================================================================== next

    @Transactional
    public AuctionStateView next(SessionUser user, UUID tid, int ifMatchVersion, UUID idempotencyKey) {
        Gate g = gate(user, tid, idempotencyKey, ifMatchVersion);
        if (g.alreadyDone()) {
            return view(g.auction());
        }
        if (g.auction().currentLotId() != null) {
            throw ApiException.unprocessable("LOT_OPEN", "Close or pass the current player before drawing the next one.");
        }
        if ("FINISHED".equals(g.auction().status())) {
            throw ApiException.unprocessable("AUCTION_FINISHED", "The auction has finished.");
        }
        Rules rules = currentRules(tid);
        int round = g.auction().round();
        List<Remaining> pool = stateBuilder.poolForRound(tid, round, rules);

        if (g.auction().currentRole() != null) {
            List<Remaining> inSet = pool.stream().filter(p -> p.role().name().equals(g.auction().currentRole())).toList();
            if (!inSet.isEmpty()) {
                drawPlayer(tid, round, inSet, idempotencyKey);
                return view(auctions.find(tid).orElseThrow());
            }
        }

        Set<Role> rolesWithPlayers = pool.stream().map(Remaining::role).collect(Collectors.toSet());
        if (!rolesWithPlayers.isEmpty()) {
            Role nextRole = AuctionDraw.nextSet(rolesWithPlayers.stream().sorted().toList(), rng);
            List<String> newOrder = new ArrayList<>(g.auction().setOrder());
            newOrder.add(nextRole.name());
            auctions.setOrder(tid, newOrder, nextRole.name());
            writeEvent(tid, "SET_DRAWN", round, null, null, null, null, null, nextRole.name() + " drawn.", true,
                    Audit.Actor.SYSTEM, null, idempotencyKey);
            return view(auctions.find(tid).orElseThrow());
        }

        // The round is exhausted (BR-RND-02 to 08).
        if (round == 1) {
            if (lots.listByStatus(tid, "UNSOLD").isEmpty()) {
                finishIfComplete(tid, rules, idempotencyKey);
            } else {
                auctions.startRound2(tid);
                writeEvent(tid, "ROUND_2_STARTED", 2, null, null, null, null, null, null, true, Audit.Actor.SYSTEM, null, idempotencyKey);
            }
            return view(auctions.find(tid).orElseThrow());
        }
        // Round 2 exhausted: the final random valid-allocation draw (BR-RND-05), then finish.
        List<LotRow> pending = lots.listByStatus(tid, "PENDING");
        if (pending.isEmpty()) {
            finishIfComplete(tid, rules, idempotencyKey);
            return view(auctions.find(tid).orElseThrow());
        }
        AuctionState state = stateBuilder.build(tid, rules);
        Map<UUID, UUID> allocation;
        try {
            allocation = AllocationSolver.randomAllocation(state, rng).orElseThrow(
                    () -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ALLOCATION_BUG",
                            "No valid final allocation was found; this should never happen (BR-RND-08)."));
        } catch (AllocationSolver.SolverBudgetExceeded e) {
            throw ApiException.unprocessable("SOLVER_BUDGET",
                    "Can't confirm the final draw within budget; try again.");
        }
        Map<UUID, LotRow> lotByApplicant = pending.stream().collect(Collectors.toMap(LotRow::applicantId, l -> l));
        boolean first = true;
        for (Map.Entry<UUID, UUID> e : allocation.entrySet()) {
            LotRow lot = lotByApplicant.get(e.getKey());
            if (lot == null) {
                continue; // not a PENDING applicant in this round (shouldn't happen - defensive)
            }
            automaticSale(tid, lot, e.getValue(), first ? idempotencyKey : null);
            first = false;
        }
        writeEvent(tid, "RANDOM_DRAW", 2, null, null, null, null, null, null, true, Audit.Actor.SYSTEM, null, null);
        finishIfComplete(tid, rules, null);
        return view(auctions.find(tid).orElseThrow());
    }

    private void drawPlayer(UUID tid, int round, List<Remaining> inSet, UUID idempotencyKey) {
        Remaining chosen = AuctionDraw.nextPlayer(inSet, rng);
        int seq = lots.maxDrawSeq(tid, round) + 1;
        UUID lotId = Ids.newId();
        lots.insert(lotId, tid, chosen.applicantId(), round, chosen.role().name(), chosen.price(), chosen.groupName(), seq);
        auctions.openLot(tid, lotId);
        writeEvent(tid, "PLAYER_DRAWN", round, lotId, chosen.applicantId(), null, chosen.price(), null, null, true,
                Audit.Actor.SYSTEM, null, idempotencyKey);
    }

    // ================================================================== bid

    @Transactional
    public AuctionBidResult bid(SessionUser user, UUID tid, UUID lotId, UUID teamId, int amount, int ifMatchVersion,
                                UUID idempotencyKey) {
        Gate g = gate(user, tid, idempotencyKey, ifMatchVersion);
        if (g.alreadyDone()) {
            return new AuctionBidResult(false, null, view(g.auction()));
        }
        LotRow lot = lots.findForUpdate(tid, lotId).orElseThrow(AuctionService::lotNotFound);
        if (!"OPEN".equals(lot.status()) || !lot.id().equals(g.auction().currentLotId())) {
            throw ApiException.unprocessable("LOT_CLOSED", "This player's lot is closed.");
        }
        Rules rules = currentRules(tid);
        AuctionState state = stateBuilder.build(tid, rules);
        TeamState teamState = state.teams().stream().filter(t -> t.id().equals(teamId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        Role role = Role.valueOf(lot.role());
        Integer highest = bids.highestActive(tid, lotId).map(BidRow::amount).orElse(null);

        Optional<Violation> violation = BidRules.minimum(amount, lot.openingPrice(), highest, rules.minIncrement())
                .or(() -> BidRules.teamFit(teamState, role, amount, state.limits()));
        if (violation.isEmpty()) {
            Feasibility f = AllocationSolver.checkAssignment(state, lot.applicantId(), teamId, amount);
            if (!f.ok()) {
                violation = Optional.of(f.violation());
            }
        }
        if (violation.isPresent()) {
            Violation v = violation.get();
            // P-45: commit the block, then return a result object; the controller throws (so the write isn't rolled back).
            writeEvent(tid, "BID_BLOCKED", lot.round(), lotId, lot.applicantId(), teamId, amount, v.code(), v.message(),
                    false, Audit.Actor.ORGANIZER, user.id(), idempotencyKey);
            return new AuctionBidResult(true, v, view(auctions.find(tid).orElseThrow()));
        }
        int seq = bids.maxSeq(tid, lotId) + 1;
        bids.insert(Ids.newId(), tid, lotId, teamId, amount, seq, user.id());
        writeEvent(tid, "BID", lot.round(), lotId, lot.applicantId(), teamId, amount, null, null, true,
                Audit.Actor.ORGANIZER, user.id(), idempotencyKey);
        auctions.touch(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "BID_PLACED", "auction_lot", lotId, null,
                Map.of("teamId", teamId, "amount", amount));
        return new AuctionBidResult(false, null, view(auctions.find(tid).orElseThrow()));
    }

    // ================================================================== undo

    @Transactional
    public AuctionStateView undoLastBid(SessionUser user, UUID tid, UUID lotId, int ifMatchVersion) {
        Gate g = gate(user, tid, null, ifMatchVersion);
        LotRow lot = lots.findForUpdate(tid, lotId).orElseThrow(AuctionService::lotNotFound);
        if (!"OPEN".equals(lot.status())) {
            throw ApiException.unprocessable("LOT_CLOSED", "This player's lot is closed.");
        }
        BidRow highest = bids.highestActive(tid, lotId).orElseThrow(
                () -> ApiException.unprocessable("NO_BID_TO_UNDO", "There's no bid to undo."));
        bids.undo(tid, highest.id(), user.id());
        writeEvent(tid, "BID_UNDONE", lot.round(), lotId, lot.applicantId(), highest.teamId(), highest.amount(), null,
                null, true, Audit.Actor.ORGANIZER, user.id(), null);
        auctions.touch(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "BID_UNDONE", "auction_bid", highest.id(), null, null);
        return view(auctions.find(tid).orElseThrow());
    }

    // ================================================================== close

    @Transactional
    public AuctionCloseResult close(SessionUser user, UUID tid, UUID lotId, int ifMatchVersion, UUID idempotencyKey) {
        Gate g = gate(user, tid, idempotencyKey, ifMatchVersion);
        if (g.alreadyDone()) {
            return new AuctionCloseResult(view(g.auction()), List.of());
        }
        LotRow lot = lots.findForUpdate(tid, lotId).orElseThrow(AuctionService::lotNotFound);
        if (!"OPEN".equals(lot.status()) || !lot.id().equals(g.auction().currentLotId())) {
            throw ApiException.unprocessable("LOT_CLOSED", "This player's lot is already closed.");
        }
        Optional<BidRow> highest = bids.highestActive(tid, lotId);
        if (highest.isPresent()) {
            BidRow b = highest.get();
            UUID memberId = Ids.newId();
            squadMembers.insert(memberId, tid, b.teamId(), lot.applicantId(), lot.role(), b.amount(), "BID", lot.round(), lot.id(), null);
            purseEntries.insert(Ids.newId(), tid, b.teamId(), "SALE", -b.amount(), memberId, null);
            lots.close(tid, lotId, "SOLD");
            writeEvent(tid, "SOLD", lot.round(), lotId, lot.applicantId(), b.teamId(), b.amount(), null, null, true,
                    Audit.Actor.ORGANIZER, user.id(), idempotencyKey);
        } else {
            String newStatus = lot.round() == 1 ? "UNSOLD" : "PENDING";
            lots.close(tid, lotId, newStatus);
            writeEvent(tid, newStatus, lot.round(), lotId, lot.applicantId(), null, null, null, null, true,
                    Audit.Actor.ORGANIZER, user.id(), idempotencyKey);
        }
        auctions.closeLot(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "AUCTION_LOT_CLOSED", "auction_lot", lotId, null,
                Map.of("sold", highest.isPresent()));

        List<AuctionAutomaticSale> autoSales = List.of();
        if (lot.round() == 2) {
            autoSales = autoAssignLoop(tid, currentRules(tid));
        }
        return new AuctionCloseResult(view(auctions.find(tid).orElseThrow()), autoSales);
    }

    /** BR-RND-04, 06, 07: repeatedly assign a PENDING player who only one team can still take. */
    private List<AuctionAutomaticSale> autoAssignLoop(UUID tid, Rules rules) {
        List<AuctionAutomaticSale> out = new ArrayList<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            AuctionState state = stateBuilder.build(tid, rules);
            for (LotRow pending : lots.listByStatus(tid, "PENDING")) {
                boolean stillRemaining = state.remaining().stream().anyMatch(r -> r.applicantId().equals(pending.applicantId()));
                if (!stillRemaining) {
                    continue;
                }
                List<UUID> canTake = AllocationSolver.teamsThatCanTake(state, pending.applicantId());
                if (canTake.size() == 1) {
                    out.add(automaticSale(tid, pending, canTake.get(0), null));
                    changed = true;
                    break; // purses/role counts changed: restart with a fresh state
                }
            }
        }
        return out;
    }

    private AuctionAutomaticSale automaticSale(UUID tid, LotRow lot, UUID teamId, UUID idempotencyKey) {
        UUID memberId = Ids.newId();
        int price = lot.openingPrice();
        squadMembers.insert(memberId, tid, teamId, lot.applicantId(), lot.role(), price, "AUTOMATIC", lot.round(), lot.id(), null);
        purseEntries.insert(Ids.newId(), tid, teamId, "AUTOMATIC_SALE", -price, memberId, null);
        lots.close(tid, lot.id(), "SOLD");
        writeEvent(tid, "AUTOMATIC_SALE", lot.round(), lot.id(), lot.applicantId(), teamId, price, null, null, true,
                Audit.Actor.SYSTEM, null, idempotencyKey);
        auctions.touch(tid);
        String applicantName = applicants.find(tid, lot.applicantId()).map(ApplicantRow::name).orElse("");
        String teamName = teams.find(tid, teamId).map(TeamRow::name).orElse("");
        return new AuctionAutomaticSale(lot.applicantId(), applicantName, teamId, teamName, price);
    }

    /** BR-RND-08: every approved player assigned once, every squad full, every role within limits, no negative purse. */
    private void finishIfComplete(UUID tid, Rules rules, UUID idempotencyKey) {
        AuctionState state = stateBuilder.build(tid, rules);
        Limits limits = state.limits();
        if (!state.remaining().isEmpty()) {
            throw bug(tid, "Finished with " + state.remaining().size() + " players still unassigned.");
        }
        for (TeamState t : state.teams()) {
            if (t.counts().total() != limits.squadSize()) {
                throw bug(tid, t.name() + " has " + t.counts().total() + " players, not " + limits.squadSize() + ".");
            }
            if (t.pointsLeft() < 0) {
                throw bug(tid, t.name() + " has a negative purse (" + t.pointsLeft() + ").");
            }
            for (Role r : Role.values()) {
                if (t.counts().of(r) < limits.of(r).min() || t.counts().of(r) > limits.of(r).max()) {
                    throw bug(tid, t.name() + " has " + t.counts().of(r) + " " + r + " (limits " + limits.of(r) + ").");
                }
            }
        }
        auctions.finish(tid);
        writeEvent(tid, "AUCTION_FINISHED", null, null, null, null, null, null, null, true, Audit.Actor.SYSTEM, null, idempotencyKey);
    }

    private ApiException bug(UUID tid, String detail) {
        log.error("BR-RND-08 assertion failed for tournament {}: {}", tid, detail);
        return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "AUCTION_INCOMPLETE",
                "Something is wrong with the auction's final state; support has been notified.");
    }

    // ================================================================== write sequence (LLD Â§B.4)

    private record Gate(TournamentRow tournament, AuctionRow auction, boolean alreadyDone) {
    }

    private Gate gate(SessionUser user, UUID tid, UUID idempotencyKey, Integer ifMatchVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        AuctionRow a = auctions.findForUpdate(tid).orElseThrow(AuctionService::notStarted);
        if (idempotencyKey != null && events.existsByIdempotencyKey(tid, idempotencyKey)) {
            return new Gate(t, a, true); // P-44: a retry does nothing, returns the current state
        }
        if (ifMatchVersion != null && ifMatchVersion != a.version()) {
            throw staleAuction(a);
        }
        return new Gate(t, a, false);
    }

    private ApiException staleAuction(AuctionRow a) {
        return new ApiException(HttpStatus.CONFLICT, "STALE_AUCTION",
                "Someone changed the auction in another session. Reload to see the latest state.", List.of(),
                Map.of("state", view(a)));
    }

    private void writeEvent(UUID tid, String type, Integer round, UUID lotId, UUID applicantId, UUID teamId,
                            Integer amount, String reasonCode, String message, boolean isPublic, Audit.Actor actorType,
                            UUID actorId, UUID idempotencyKey) {
        events.insert(Ids.newId(), tid, events.nextSeq(tid), type, round, lotId, applicantId, teamId, amount,
                reasonCode, message, isPublic, actorType.name(), actorId, idempotencyKey);
        if (isPublic) {
            streamEvents.publish(tid, "AUCTION", null, type, Map.of());
        }
    }

    // ================================================================== view

    AuctionStateView view(AuctionRow a) {
        UUID tid = a.tournamentId();
        Rules rules = currentRules(tid);
        AuctionState state = stateBuilder.build(tid, rules);
        Limits limits = state.limits();
        Map<UUID, TeamState> byTeamId = state.teams().stream().collect(Collectors.toMap(TeamState::id, x -> x));

        AuctionLotView lotView = null;
        Role openRole = null;
        Integer openNextValid = null;
        UUID openApplicantId = null;
        if (a.currentLotId() != null) {
            LotRow lot = lots.find(tid, a.currentLotId()).orElseThrow();
            ApplicantRow applicant = applicants.find(tid, lot.applicantId()).orElseThrow();
            List<BidRow> lotBids = bids.listByLot(tid, lot.id());
            Map<UUID, String> teamNames = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, TeamRow::name));
            List<AuctionBidView> bidViews = lotBids.stream()
                    .map(b -> new AuctionBidView(b.id(), b.teamId(), teamNames.get(b.teamId()), b.amount(), b.status(), b.createdAt()))
                    .toList();
            BidRow highest = lotBids.stream().filter(b -> "ACTIVE".equals(b.status()))
                    .max(Comparator.comparingInt(BidRow::seq)).orElse(null);
            AuctionHighestBid highestView = highest == null ? null
                    : new AuctionHighestBid(highest.teamId(), teamNames.get(highest.teamId()), highest.amount());
            int nextValid = highest == null ? lot.openingPrice() : highest.amount() + rules.minIncrement();
            String photoUrl = applicant.photoImageId() == null ? null
                    : "/api/v1/tournaments/" + tid + "/applicants/" + applicant.id() + "/photo?v="
                            + applicant.photoImageId().toString().substring(0, 12);
            lotView = new AuctionLotView(lot.id(), lot.applicantId(), applicant.name(), photoUrl, lot.role(),
                    lot.priceGroupName(), lot.openingPrice(), highestView, bidViews, nextValid);
            openRole = Role.valueOf(lot.role());
            openNextValid = nextValid;
            openApplicantId = lot.applicantId();
        }

        Role finalOpenRole = openRole;
        Integer finalOpenNextValid = openNextValid;
        UUID finalOpenApplicantId = openApplicantId;
        List<AuctionTeamView> teamViews = teams.list(tid).stream().map(t -> {
            TeamState ts = byTeamId.get(t.id());
            Map<String, Integer> counts = new LinkedHashMap<>();
            Map<String, AuctionRoleLimit> roleLimits = new LinkedHashMap<>();
            for (Role r : Role.values()) {
                counts.put(r.name(), ts == null ? 0 : ts.counts().of(r));
                roleLimits.put(r.name(), new AuctionRoleLimit(limits.of(r).min(), limits.of(r).max()));
            }
            int filled = ts == null ? 0 : ts.counts().total();
            // BR-AUC-04/AC-AUC-05: same rule and precedence the bid endpoint enforces, so the "Tap a team"
            // screen's disabled reasons never disagree with what an actual tap would do.
            Violation blocked = null;
            if (ts != null && finalOpenRole != null && finalOpenNextValid != null) {
                blocked = BidRules.teamFit(ts, finalOpenRole, finalOpenNextValid, limits).orElse(null);
                if (blocked == null && finalOpenApplicantId != null) {
                    Feasibility f = AllocationSolver.checkAssignment(state, finalOpenApplicantId, t.id(), finalOpenNextValid);
                    if (!f.ok()) {
                        blocked = f.violation();
                    }
                }
            }
            String blockedCode = blocked == null ? null : blocked.code();
            String blockedMessage = blocked == null ? null : blocked.message();
            String logoUrl = t.logoSha() == null ? null
                    : "/api/v1/tournaments/" + tid + "/teams/" + t.id() + "/logo?v=" + t.logoSha().substring(0, 12);
            return new AuctionTeamView(t.id(), t.name(), logoUrl, ts == null ? rules.purse() : ts.pointsLeft(), filled,
                    limits.squadSize(), counts, roleLimits, blockedCode, blockedMessage);
        }).toList();

        List<Remaining> pool = stateBuilder.poolForRound(tid, a.round(), rules);
        AuctionSetProgress setProgress = null;
        if (a.currentRole() != null) {
            Role role = Role.valueOf(a.currentRole());
            int left = (int) pool.stream().filter(p -> p.role() == role).count();
            int total = left + (int) applicantsAlreadyDrawnThisRoundOfRole(tid, a.round(), role);
            setProgress = new AuctionSetProgress(a.currentRole(), left, total);
        }

        AuctionTopupsView topupsView = new AuctionTopupsView(a.topupsUsed(), rules.topupMax(), rules.topupPoints());
        return new AuctionStateView(a.status(), a.round(), a.currentRole(), setProgress, lotView, teamViews, topupsView, a.version());
    }

    private long applicantsAlreadyDrawnThisRoundOfRole(UUID tid, int round, Role role) {
        return lots.listByRound(tid, round).stream().filter(l -> l.role().equals(role.name())).count();
    }

    private Rules currentRules(UUID tid) {
        return rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
    }

    static ApiException notStarted() {
        return ApiException.notFound("AUCTION_NOT_FOUND", "The auction hasn't started yet.");
    }

    static ApiException lotNotFound() {
        return ApiException.notFound("LOT_NOT_FOUND", "Lot not found.");
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionStateBuilder.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionStateBuilder.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.auction.rules.AuctionState;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.tournament.PriceGroupRepository;
import com.bolibazz.tournament.PriceGroupRepository.PriceGroup;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Builds the {@link AuctionState} snapshot (LLD Â§B.3) from the database. Shared by {@link AuctionService}
 * (every write re-checks feasibility against the live state) and {@link AuctionViewService} (read model),
 * so both always agree (AGENTS rule 4).
 */
@Component
class AuctionStateBuilder {

    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final PriceGroupRepository priceGroups;
    private final PurseEntryRepository purseEntries;
    private final SquadMemberRepository squadMembers;
    private final AuctionLotRepository lots;

    AuctionStateBuilder(TeamRepository teams, ApplicantRepository applicants, PriceGroupRepository priceGroups,
                        PurseEntryRepository purseEntries, SquadMemberRepository squadMembers, AuctionLotRepository lots) {
        this.teams = teams;
        this.applicants = applicants;
        this.priceGroups = priceGroups;
        this.purseEntries = purseEntries;
        this.squadMembers = squadMembers;
        this.lots = lots;
    }

    /** Every approved player not yet in squad_member, every team's live purse and role counts. */
    AuctionState build(UUID tid, Rules rules) {
        PoolFeasibilityChecker.Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        Map<UUID, PriceGroup> groupsById = priceGroups.list(tid).stream()
                .collect(Collectors.toMap(PriceGroup::id, g -> g));
        List<TeamRow> teamRows = teams.list(tid);
        Map<UUID, Integer> pointsLeft = purseEntries.pointsLeftByTeam(tid);
        List<MemberRow> active = squadMembers.listByTournament(tid).stream()
                .filter(m -> "ACTIVE".equals(m.status())).toList();
        Map<UUID, RoleCounts> countsByTeam = new LinkedHashMap<>();
        for (TeamRow t : teamRows) {
            countsByTeam.put(t.id(), RoleCounts.ZERO);
        }
        for (MemberRow m : active) {
            Role role = Role.valueOf(m.role());
            countsByTeam.computeIfPresent(m.teamId(), (k, rc) -> rc.plus(role));
        }
        List<TeamState> teamStates = teamRows.stream()
                .map(t -> new TeamState(t.id(), t.name(), pointsLeft.getOrDefault(t.id(), rules.purse()), countsByTeam.get(t.id())))
                .toList();

        Set<UUID> assigned = active.stream().map(MemberRow::applicantId).collect(Collectors.toSet());
        List<Remaining> remaining = applicants.list(tid, List.of("APPROVED")).stream()
                .filter(a -> !assigned.contains(a.id()))
                .map(a -> toRemaining(a, groupsById, rules)).toList();
        return new AuctionState(limits, teamStates, remaining);
    }

    private static Remaining toRemaining(ApplicantRow a, Map<UUID, PriceGroup> groupsById, Rules rules) {
        Role role = Role.valueOf(a.approvedRole());
        PriceGroup g = a.priceGroupId() == null ? null : groupsById.get(a.priceGroupId());
        int price = g != null ? g.price() : rules.basePrice();
        String groupName = g != null ? g.name() : null;
        return new Remaining(a.id(), a.name(), role, price, groupName);
    }

    /**
     * Candidates still eligible to be drawn this round (LLD Â§B.4). Round 1: approved players with no
     * round-1 lot yet. Round 2: round-1 UNSOLD lots with no round-2 lot yet (BR-RND-03: one opportunity
     * per round).
     */
    List<Remaining> poolForRound(UUID tid, int round, Rules rules) {
        Map<UUID, PriceGroup> groupsById = priceGroups.list(tid).stream()
                .collect(Collectors.toMap(PriceGroup::id, g -> g));
        if (round == 1) {
            Set<UUID> drawn = lots.applicantIdsDrawnInRound(tid, 1);
            return applicants.list(tid, List.of("APPROVED")).stream().filter(a -> !drawn.contains(a.id()))
                    .map(a -> toRemaining(a, groupsById, rules)).toList();
        }
        Set<UUID> drawnRound2 = lots.applicantIdsDrawnInRound(tid, 2);
        List<Remaining> out = new ArrayList<>();
        for (LotRow lot : lots.listByStatus(tid, "UNSOLD")) {
            if (drawnRound2.contains(lot.applicantId())) {
                continue;
            }
            ApplicantRow a = applicants.find(tid, lot.applicantId()).orElseThrow();
            out.add(new Remaining(a.id(), a.name(), Role.valueOf(lot.role()), lot.openingPrice(), lot.priceGroupName()));
        }
        return out;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionViewService.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionViewService.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.AuctionBidRepository.BidRow;
import com.bolibazz.auction.AuctionDtos.AuctionRoleLimit;
import com.bolibazz.auction.AuctionLotRepository.LotRow;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.auction.PublicAuctionDtos.*;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.ApplicantService;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.shared.ApiException;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.viewer.ViewerService;
import com.bolibazz.tournament.rules.Rules;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The public (viewer-code) auction and squads views (LLD Â§B.5, P-46): an explicit allow-list, built the
 * same way as {@link ViewerService} - no fee_inr, no applicant IDs, no contact details, no blocked bids.
 */
@Service
public class AuctionViewService {

    private final ViewerService viewer;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final AuctionRepository auctions;
    private final AuctionLotRepository lots;
    private final AuctionBidRepository bids;
    private final AuctionEventRepository events;
    private final PurseEntryRepository purseEntries;
    private final SquadMemberRepository squadMembers;
    private final AuctionStateBuilder stateBuilder;
    private final ApplicantService applicantService;

    public AuctionViewService(ViewerService viewer, RulesRepository rulesRepo, TeamRepository teams,
                              ApplicantRepository applicants, AuctionRepository auctions, AuctionLotRepository lots,
                              AuctionBidRepository bids, AuctionEventRepository events, PurseEntryRepository purseEntries,
                              SquadMemberRepository squadMembers, AuctionStateBuilder stateBuilder,
                              ApplicantService applicantService) {
        this.viewer = viewer;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.applicants = applicants;
        this.auctions = auctions;
        this.lots = lots;
        this.bids = bids;
        this.events = events;
        this.purseEntries = purseEntries;
        this.squadMembers = squadMembers;
        this.stateBuilder = stateBuilder;
        this.applicantService = applicantService;
    }

    @Transactional(readOnly = true)
    public PublicAuctionView auction(String code, long afterSeq) {
        UUID tid = viewer.resolve(code).tournamentId();
        AuctionRow a = auctions.find(tid)
                .orElseThrow(() -> ApiException.notFound("AUCTION_NOT_FOUND", "The auction hasn't started yet."));
        Rules rules = rulesRepo.find(tid).orElseThrow().rules();
        Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        Map<UUID, TeamRow> teamById = teams.list(tid).stream().collect(Collectors.toMap(TeamRow::id, t -> t));
        Map<UUID, Integer> pointsLeft = purseEntries.pointsLeftByTeam(tid);
        List<MemberRow> activeMembers = squadMembers.listByTournament(tid).stream()
                .filter(m -> "ACTIVE".equals(m.status())).toList();

        List<PublicAuctionTeamView> teamViews = teams.list(tid).stream().map(t -> {
            RoleCounts counts = RoleCounts.ZERO;
            for (MemberRow m : activeMembers) {
                if (m.teamId().equals(t.id())) {
                    counts = counts.plus(Role.valueOf(m.role()));
                }
            }
            Map<String, Integer> roleCounts = new LinkedHashMap<>();
            Map<String, AuctionRoleLimit> roleLimits = new LinkedHashMap<>();
            for (Role r : Role.values()) {
                roleCounts.put(r.name(), counts.of(r));
                roleLimits.put(r.name(), new AuctionRoleLimit(limits.of(r).min(), limits.of(r).max()));
            }
            return new PublicAuctionTeamView(t.name(), t.logoSha() == null ? null : "/api/v1/viewer/" + code + "/teams/"
                    + t.position() + "/logo?v=" + t.logoSha().substring(0, 12),
                    pointsLeft.getOrDefault(t.id(), rules.purse()), counts.total(), limits.squadSize(), roleCounts, roleLimits);
        }).toList();

        PublicAuctionLotView lotView = null;
        List<PublicAuctionBid> lastBids = List.of();
        if (a.currentLotId() != null) {
            LotRow lot = lots.find(tid, a.currentLotId()).orElseThrow();
            ApplicantRow applicant = applicants.find(tid, lot.applicantId()).orElseThrow();
            List<BidRow> lotBids = bids.listByLot(tid, lot.id());
            BidRow highest = lotBids.stream().filter(b -> "ACTIVE".equals(b.status()))
                    .max(Comparator.comparingInt(BidRow::seq)).orElse(null);
            PublicAuctionHighestBid highestView = highest == null ? null
                    : new PublicAuctionHighestBid(teamById.get(highest.teamId()).name(), highest.amount());
            // C-47: photo only for an approved player, via a lot-relative URL so no applicant ID is exposed (P-46).
            String photoUrl = "APPROVED".equals(applicant.status()) && applicant.photoImageId() != null
                    ? "/api/v1/viewer/" + code + "/auction/lot-photo?v=" + applicant.photoImageId().toString().substring(0, 12)
                    : null;
            lotView = new PublicAuctionLotView(applicant.name(), photoUrl, lot.role(), lot.priceGroupName(), lot.openingPrice(), highestView);
            lastBids = lotBids.stream().filter(b -> "ACTIVE".equals(b.status()))
                    .sorted(Comparator.comparingInt(BidRow::seq).reversed()).limit(5)
                    .map(b -> new PublicAuctionBid(teamById.get(b.teamId()).name(), b.amount())).toList();
        }

        List<Remaining> pool = stateBuilder.poolForRound(tid, a.round(), rules);
        PublicAuctionSetProgress setProgress = null;
        if (a.currentRole() != null) {
            Role role = Role.valueOf(a.currentRole());
            int left = (int) pool.stream().filter(p -> p.role() == role).count();
            int total = left + (int) lots.listByRound(tid, a.round()).stream().filter(l -> l.role().equals(role.name())).count();
            setProgress = new PublicAuctionSetProgress(a.currentRole(), left, total);
        }

        long latestSeq = events.maxSeq(tid);
        Map<UUID, String> applicantNames = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, ApplicantRow::name, (x, y) -> x));
        List<PublicAuctionEventView> eventViews = events.listPublicAfter(tid, afterSeq, 100).stream()
                .map(e -> new PublicAuctionEventView(e.seq(), e.type(), e.message(),
                        e.teamId() == null ? null : teamById.get(e.teamId()).name(),
                        e.applicantId() == null ? null : applicantNames.get(e.applicantId()), e.amount(), e.at()))
                .toList();

        return new PublicAuctionView(a.status(), a.round(), setProgress, lotView, lastBids, teamViews, eventViews, latestSeq);
    }

    @Transactional(readOnly = true)
    public List<PublicSquadView> squads(String code) {
        UUID tid = viewer.resolve(code).tournamentId();
        Map<UUID, String> applicantNames = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, ApplicantRow::name, (x, y) -> x));
        List<MemberRow> allMembers = squadMembers.listByTournament(tid);
        return teams.list(tid).stream().map(t -> {
            List<PublicSquadMemberView> members = allMembers.stream().filter(m -> m.teamId().equals(t.id()))
                    .map(m -> new PublicSquadMemberView(applicantNames.getOrDefault(m.applicantId(), ""), m.role(),
                            m.price(), m.acquiredVia(), m.status(),
                            "/api/v1/viewer/" + code + "/exports/cards/players/" + m.id() + ".png"))
                    .toList();
            return new PublicSquadView(t.name(), t.logoSha() == null ? null : "/api/v1/viewer/" + code + "/teams/"
                    + t.position() + "/logo?v=" + t.logoSha().substring(0, 12),
                    "/api/v1/viewer/" + code + "/exports/cards/teams/" + t.position() + ".png", members);
        }).toList();
    }

    /** The photo of the player on the block; 404 unless that applicant is approved (C-47, E-45). */
    @Transactional(readOnly = true)
    public ImageRepository.Image lotPhoto(String code) {
        UUID tid = viewer.resolve(code).tournamentId();
        AuctionRow a = auctions.find(tid).orElse(null);
        if (a == null || a.currentLotId() == null) {
            throw ApiException.notFound("PHOTO_NOT_FOUND", "There's no photo to show.");
        }
        return applicantService.approvedPhoto(tid, lots.find(tid, a.currentLotId()).orElseThrow().applicantId());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/AuctionViewerController.java -->
### `app/src/main/java/com/bolibazz/auction/AuctionViewerController.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.PublicAuctionDtos.PublicAuctionView;
import com.bolibazz.auction.PublicAuctionDtos.PublicSquadView;
import com.bolibazz.viewer.ViewerCodeGuard;
import jakarta.servlet.http.HttpServletRequest;
import com.bolibazz.shared.ImageResponses;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public viewer endpoints for the auction and squads (LLD §B.5), following {@code ViewerController}'s
 * rate-limiting pattern: no session, viewer code only, failed lookups rate-limited per client address.
 */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class AuctionViewerController {

    private final AuctionViewService service;
    private final ViewerCodeGuard guard;

    public AuctionViewerController(AuctionViewService service, ViewerCodeGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    @GetMapping("/auction")
    public ResponseEntity<PublicAuctionView> auction(@PathVariable String code,
                                                      @RequestParam(defaultValue = "0") long afterSeq,
                                                      HttpServletRequest request) {
        PublicAuctionView v = guard.run(request, () -> service.auction(code, afterSeq));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(v);
    }

    @GetMapping("/squads")
    public ResponseEntity<List<PublicSquadView>> squads(@PathVariable String code, HttpServletRequest request) {
        List<PublicSquadView> v = guard.run(request, () -> service.squads(code));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(v);
    }

    @GetMapping("/auction/lot-photo")
    public ResponseEntity<byte[]> lotPhoto(@PathVariable String code, HttpServletRequest request) {
        return ImageResponses.of(guard.run(request, () -> service.lotPhoto(code)), CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/PublicAuctionDtos.java -->
### `app/src/main/java/com/bolibazz/auction/PublicAuctionDtos.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.AuctionDtos.AuctionRoleLimit;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Viewer-facing API records for module 3 (LLD §B.5), an explicit allow-list (AGENTS rule 3, P-46): no
 * fee_inr, no applicant IDs, no contact details, no blocked bids.
 */
public final class PublicAuctionDtos {

    private PublicAuctionDtos() {
    }

    public record PublicAuctionSetProgress(String role, int left, int total) {
    }

    public record PublicAuctionHighestBid(String teamName, int amount) {
    }

    public record PublicAuctionBid(String teamName, int amount) {
    }

    public record PublicAuctionLotView(String name, String photoUrl, String role, String priceGroup, int openingPrice,
                                       PublicAuctionHighestBid highestBid) {
    }

    public record PublicAuctionTeamView(String name, String logoUrl, int pointsLeft, int filled, int squadSize,
                                        Map<String, Integer> roleCounts, Map<String, AuctionRoleLimit> roleLimits) {
    }

    public record PublicAuctionEventView(long seq, String type, String message, String teamName, String applicantName,
                                         Integer amount, Instant at) {
    }

    public record PublicAuctionView(String status, int round, PublicAuctionSetProgress setProgress,
                                    PublicAuctionLotView lot, List<PublicAuctionBid> lastBids,
                                    List<PublicAuctionTeamView> teams, List<PublicAuctionEventView> events,
                                    long latestSeq) {
    }

    public record PublicSquadMemberView(String name, String role, int price, String acquiredVia, String status,
                                        String shareCardPath) {
    }

    public record PublicSquadView(String teamName, String logoUrl, String teamCardPath,
                                  List<PublicSquadMemberView> members) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/PurseEntryRepository.java -->
### `app/src/main/java/com/bolibazz/auction/PurseEntryRepository.java`
```java
package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The purse ledger (LLD §B.2, P-48): points left for a team = SUM(points). Nothing stores a running balance. */
@Repository
public class PurseEntryRepository {

    public record EntryRow(UUID id, UUID tournamentId, UUID teamId, String kind, int points, UUID squadMemberId,
                           UUID topupId, Instant at) {
    }

    private static final String COLS = "id, tournament_id, team_id, kind, points, squad_member_id, topup_id, at";

    private final JdbcClient jdbc;

    public PurseEntryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID teamId, String kind, int points, UUID squadMemberId, UUID topupId) {
        jdbc.sql("""
                INSERT INTO purse_entry (id, tournament_id, team_id, kind, points, squad_member_id, topup_id)
                VALUES (:id, :tid, :team, :kind, :points, :member, :topup)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("kind", kind).param("points", points)
                .param("member", squadMemberId).param("topup", topupId).update();
    }

    public List<EntryRow> listByTeam(UUID tid, UUID teamId) {
        return jdbc.sql("SELECT " + COLS + " FROM purse_entry WHERE tournament_id = :tid AND team_id = :team ORDER BY at")
                .param("tid", tid).param("team", teamId).query(PurseEntryRepository::map).list();
    }

    public List<EntryRow> listByTournament(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM purse_entry WHERE tournament_id = :tid ORDER BY at")
                .param("tid", tid).query(PurseEntryRepository::map).list();
    }

    /** Points left per team = SUM(points), for every team that has at least a START entry. */
    public Map<UUID, Integer> pointsLeftByTeam(UUID tid) {
        return jdbc.sql("SELECT team_id, SUM(points) AS total FROM purse_entry WHERE tournament_id = :tid GROUP BY team_id")
                .param("tid", tid).query((rs, n) -> Map.entry((UUID) rs.getObject("team_id"), rs.getInt("total"))).list()
                .stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    static EntryRow map(ResultSet rs, int n) throws SQLException {
        return new EntryRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), (UUID) rs.getObject("team_id"),
                rs.getString("kind"), rs.getInt("points"), (UUID) rs.getObject("squad_member_id"),
                (UUID) rs.getObject("topup_id"), rs.getTimestamp("at").toInstant());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/SquadController.java -->
### `app/src/main/java/com/bolibazz/auction/SquadController.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.SquadDtos.*;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.RequestHeaders;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Organizer API for squads and post-auction withdrawal/replacement (LLD §B.5). */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/squads")
public class SquadController {

    private final SquadService service;

    public SquadController(SquadService service) {
        this.service = service;
    }

    @GetMapping
    public List<SquadView> squads(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.squads(user, tid);
    }

    @GetMapping("/teams/{teamId}/purse-history")
    public List<SquadPurseEntryView> purseHistory(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                  @PathVariable UUID teamId) {
        return service.purseHistory(user, tid, teamId);
    }

    @PostMapping("/members/{memberId}/withdraw")
    public SquadAlreadyRecorded withdraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                         @PathVariable UUID memberId, @RequestBody(required = false) SquadWithdrawRequest body) {
        return service.withdrawSold(user, tid, memberId, body == null ? null : body.reason(),
                body == null ? null : body.refundAmount());
    }

    @GetMapping("/members/{memberId}/replacement-candidates")
    public List<SquadReplacementCandidate> replacementCandidates(@AuthenticationPrincipal SessionUser user,
                                                                 @PathVariable UUID tid, @PathVariable UUID memberId) {
        return service.replacementCandidates(user, tid, memberId);
    }

    @PostMapping("/members/{memberId}/replace")
    public SquadReplaceResult replace(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                      @PathVariable UUID memberId, @RequestHeader("Idempotency-Key") String idempotencyKey,
                                      @RequestBody SquadReplaceRequest body) {
        if (body == null || body.applicantId() == null || body.role() == null) {
            throw ApiException.unprocessable("REPLACEMENT_INVALID", "An applicant and a role are required.");
        }
        return service.replace(user, tid, memberId, body.applicantId(), body.role(), RequestHeaders.parseIdempotencyKey(idempotencyKey));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/SquadDtos.java -->
### `app/src/main/java/com/bolibazz/auction/SquadDtos.java`
```java
package com.bolibazz.auction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Squad-view API records for module 3 (LLD §B.5). */
public final class SquadDtos {

    private SquadDtos() {
    }

    public record SquadMemberView(UUID memberId, UUID applicantId, String name, String role, int price,
                                  String acquiredVia, String status, Integer round, UUID replacesMemberId,
                                  String jerseySize) {
    }

    public record SquadView(UUID teamId, String teamName, int pointsStart, int topups, int spent, int refunded,
                            int pointsLeft, List<SquadMemberView> members) {
    }

    public record SquadPurseEntryView(String kind, int points, Instant at) {
    }

    public record SquadBlockedRole(String role, String reason) {
    }

    public record SquadReplacementCandidate(UUID applicantId, String name, boolean declaredBatting,
                                            boolean declaredBowling, List<String> allowedRoles,
                                            List<SquadBlockedRole> blockedRoles) {
    }

    public record SquadWithdrawRequest(String reason, Integer refundAmount) {
    }

    public record SquadReplaceRequest(UUID applicantId, String role) {
    }

    public record SquadAlreadyRecorded(boolean alreadyRecorded, SquadMemberView member) {
    }

    public record SquadReplaceResult(boolean alreadyRecorded, SquadView squad) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/SquadMemberRepository.java -->
### `app/src/main/java/com/bolibazz/auction/SquadMemberRepository.java`
```java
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
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM squad_member WHERE tournament_id = :tid AND replaces_member_id = :id)")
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
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/SquadService.java -->
### `app/src/main/java/com/bolibazz/auction/SquadService.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.PurseEntryRepository.EntryRow;
import com.bolibazz.auction.SquadDtos.*;
import com.bolibazz.auction.SquadMemberRepository.MemberRow;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleLimit;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Squads read model, post-auction withdrawal and replacement (LLD Â§B.4, BR-WDR-02 to 04). */
@Service
public class SquadService {

    private final TournamentService tournamentService;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final ApplicantRepository applicants;
    private final com.bolibazz.registration.RefundRepository refunds;
    private final AuctionRepository auctions;
    private final AuctionEventRepository events;
    private final SquadMemberRepository squadMembers;
    private final PurseEntryRepository purseEntries;
    private final Audit audit;
    private final TournamentEventService streamEvents;

    public SquadService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams,
                        ApplicantRepository applicants, com.bolibazz.registration.RefundRepository refunds,
                        AuctionRepository auctions, AuctionEventRepository events, SquadMemberRepository squadMembers,
                        PurseEntryRepository purseEntries, Audit audit, TournamentEventService streamEvents) {
        this.tournamentService = tournamentService;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.applicants = applicants;
        this.refunds = refunds;
        this.auctions = auctions;
        this.events = events;
        this.squadMembers = squadMembers;
        this.purseEntries = purseEntries;
        this.audit = audit;
        this.streamEvents = streamEvents;
    }

    // ================================================================== read

    @Transactional(readOnly = true)
    public List<SquadView> squads(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        List<EntryRow> allEntries = purseEntries.listByTournament(tid);
        List<MemberRow> allMembers = squadMembers.listByTournament(tid);
        Map<UUID, ApplicantRow> applicantById = applicants.list(tid, null).stream()
                .collect(java.util.stream.Collectors.toMap(ApplicantRow::id, a -> a, (a, b) -> a));
        return teams.list(tid).stream().map(t -> squadView(t, allEntries, allMembers, applicantById)).toList();
    }

    private SquadView squadView(TeamRow t, List<EntryRow> allEntries, List<MemberRow> allMembers,
                                Map<UUID, ApplicantRow> applicantById) {
        List<EntryRow> mine = allEntries.stream().filter(e -> e.teamId().equals(t.id())).toList();
        int start = sumByKind(mine, "START");
        int topups = sumByKind(mine, "TOPUP");
        int spent = -(sumByKind(mine, "SALE") + sumByKind(mine, "AUTOMATIC_SALE") + sumByKind(mine, "REPLACEMENT_CHARGE"));
        int refunded = sumByKind(mine, "REPLACEMENT_REFUND");
        int pointsLeft = mine.stream().mapToInt(EntryRow::points).sum();
        List<SquadMemberView> members = allMembers.stream().filter(m -> m.teamId().equals(t.id()))
                .map(m -> {
                    ApplicantRow a = applicantById.get(m.applicantId());
                    return new SquadMemberView(m.id(), m.applicantId(), a == null ? "" : a.name(),
                            m.role(), m.price(), m.acquiredVia(), m.status(), m.round(), m.replacesMemberId(),
                            a == null ? null : a.jerseySize());
                })
                .toList();
        return new SquadView(t.id(), t.name(), start, topups, spent, refunded, pointsLeft, members);
    }

    private SquadView squadViewFor(UUID tid, UUID teamId) {
        TeamRow t = teams.find(tid, teamId).orElseThrow();
        Map<UUID, ApplicantRow> applicantById = applicants.list(tid, null).stream()
                .collect(java.util.stream.Collectors.toMap(ApplicantRow::id, a -> a, (a, b) -> a));
        return squadView(t, purseEntries.listByTournament(tid), squadMembers.listByTournament(tid), applicantById);
    }

    private static int sumByKind(List<EntryRow> entries, String kind) {
        return entries.stream().filter(e -> e.kind().equals(kind)).mapToInt(EntryRow::points).sum();
    }

    @Transactional(readOnly = true)
    public List<SquadPurseEntryView> purseHistory(SessionUser user, UUID tid, UUID teamId) {
        tournamentService.owned(user, tid);
        teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        return purseEntries.listByTeam(tid, teamId).stream()
                .map(e -> new SquadPurseEntryView(e.kind(), e.points(), e.at())).toList();
    }

    // ================================================================== withdrawal

    @Transactional
    public SquadAlreadyRecorded withdrawSold(SessionUser user, UUID tid, UUID memberId, String reason, Integer refundAmount) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        AuctionRepository.AuctionRow auction = auctions.findForUpdate(tid).orElseThrow(AuctionService::notStarted);
        if (!"FINISHED".equals(auction.status())) {
            throw ApiException.unprocessable("WITHDRAW_BEFORE_AUCTION_END", "Withdrawals happen after the auction finishes.");
        }
        MemberRow m = squadMembers.findForUpdate(tid, memberId)
                .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Squad member not found."));
        if ("WITHDRAWN".equals(m.status())) {
            return new SquadAlreadyRecorded(true, memberView(m)); // P-36
        }
        Rules rules = currentRules(tid);
        int proposed = rules.refundAfterAuctionStart() == Rules.Refund.FULL ? rules.registrationFeeInr() : 0;
        int recorded = refundAmount != null ? refundAmount : proposed;
        if (recorded < 0) {
            throw ApiException.unprocessable("REFUND_INVALID", "The refund amount can't be negative.");
        }
        if (recorded != proposed && (reason == null || reason.isBlank())) {
            throw ApiException.unprocessable("REASON_REQUIRED", "Give a reason for a different refund amount.");
        }
        String cleanReason = reason == null || reason.isBlank() ? null : reason.trim();
        squadMembers.withdraw(tid, memberId, cleanReason);
        applicants.withdraw(tid, m.applicantId(), user.id(), cleanReason); // APPROVED -> WITHDRAWN (P-47: sold lives in squad_member)
        String reasonCode = recorded == proposed ? "WITHDRAWAL_AFTER_AUCTION" : "ORGANIZER_OVERRIDE";
        refunds.insert(Ids.newId(), tid, m.applicantId(), reasonCode, proposed, recorded, cleanReason, user.id());
        long seq = events.nextSeq(tid);
        events.insert(Ids.newId(), tid, seq, "PLAYER_WITHDRAWN", null, null, m.applicantId(), m.teamId(), null, null,
                null, true, "ORGANIZER", user.id(), null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PLAYER_WITHDRAWN", "squad_member", memberId,
                Map.of("status", "ACTIVE"), Map.of("status", "WITHDRAWN", "refund", recorded));
        streamEvents.publish(tid, "SQUADS", null, "PLAYER_WITHDRAWN", Map.of());
        return new SquadAlreadyRecorded(false, memberView(squadMembers.find(tid, memberId).orElseThrow()));
    }

    private SquadMemberView memberView(MemberRow m) {
        ApplicantRow a = applicants.find(m.tournamentId(), m.applicantId()).orElse(null);
        String name = a == null ? "" : a.name();
        String jerseySize = a == null ? null : a.jerseySize();
        return new SquadMemberView(m.id(), m.applicantId(), name, m.role(), m.price(), m.acquiredVia(), m.status(),
                m.round(), m.replacesMemberId(), jerseySize);
    }

    // ================================================================== replacement

    @Transactional(readOnly = true)
    public List<SquadReplacementCandidate> replacementCandidates(SessionUser user, UUID tid, UUID memberId) {
        tournamentService.owned(user, tid);
        MemberRow m = squadMembers.find(tid, memberId)
                .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Squad member not found."));
        if (!"WITHDRAWN".equals(m.status())) {
            throw ApiException.unprocessable("MEMBER_NOT_WITHDRAWN", "Only a withdrawn member can be replaced.");
        }
        Rules rules = currentRules(tid);
        Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        RoleCounts teamCounts = activeCountsForTeam(tid, m.teamId());
        return applicants.list(tid, List.of("PAYMENT_VERIFIED")).stream().map(a -> {
            List<Role> eligible = PoolFeasibilityChecker.eligibleRoles(a.declaredBatting(), a.declaredBowling());
            List<String> allowed = new ArrayList<>();
            List<SquadBlockedRole> blocked = new ArrayList<>();
            for (Role r : eligible) {
                RoleLimit rl = limits.of(r);
                if (teamCounts.of(r) + 1 > rl.max()) {
                    blocked.add(new SquadBlockedRole(r.name(), "Would exceed the role maximum (" + rl.max() + ")."));
                } else {
                    allowed.add(r.name());
                }
            }
            return new SquadReplacementCandidate(a.id(), a.name(), a.declaredBatting(), a.declaredBowling(), allowed, blocked);
        }).toList();
    }

    @Transactional
    public SquadReplaceResult replace(SessionUser user, UUID tid, UUID memberId, UUID applicantId, String roleRaw,
                                      UUID idempotencyKey) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        auctions.findForUpdate(tid).orElseThrow(AuctionService::notStarted); // locks the tournament's event-seq allocation
        MemberRow old = squadMembers.find(tid, memberId)
                .orElseThrow(() -> ApiException.notFound("SQUAD_MEMBER_NOT_FOUND", "Squad member not found."));
        if (idempotencyKey != null && events.existsByIdempotencyKey(tid, idempotencyKey)) {
            return new SquadReplaceResult(true, squadViewFor(tid, old.teamId())); // P-44
        }
        if (!"WITHDRAWN".equals(old.status())) {
            throw ApiException.unprocessable("MEMBER_NOT_WITHDRAWN", "Only a withdrawn member can be replaced.");
        }
        if (squadMembers.alreadyReplaced(tid, memberId)) {
            throw ApiException.unprocessable("ALREADY_REPLACED", "This member has already been replaced.");
        }
        ApplicantRow a = applicants.findForUpdate(tid, applicantId)
                .orElseThrow(() -> ApiException.notFound("APPLICANT_NOT_FOUND", "Application not found."));
        if (!"PAYMENT_VERIFIED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_PENDING", "This application isn't on the replacement list.");
        }
        Role role = parseRole(roleRaw);
        List<Role> eligible = PoolFeasibilityChecker.eligibleRoles(a.declaredBatting(), a.declaredBowling());
        if (!eligible.contains(role)) {
            throw ApiException.unprocessable("ROLE_NOT_ALLOWED", a.name() + " didn't declare that skill.");
        }
        Rules rules = currentRules(tid);
        Limits limits = PoolFeasibilityChecker.limitsOf(rules);
        RoleCounts poolCounts = applicants.approvedCounts(tid); // AC-WDR-08: Arjun (withdrawn, not APPROVED) no longer counts
        PoolFeasibilityChecker.Check check = PoolFeasibilityChecker.canApprove(role, poolCounts, limits);
        if (!check.allowed()) {
            Violation v = check.violation();
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        }
        RoleCounts teamCounts = activeCountsForTeam(tid, old.teamId());
        if (teamCounts.of(role) >= limits.of(role).max()) {
            throw ApiException.unprocessable("ROLE_NOT_ALLOWED",
                    "Would exceed " + limits.of(role).max() + " " + role.name().toLowerCase() + "s for this team.");
        }
        applicants.approve(tid, applicantId, role.name(), null, user.id());
        UUID newMemberId = Ids.newId();
        int basePrice = rules.basePrice();
        squadMembers.insert(newMemberId, tid, old.teamId(), applicantId, role.name(), basePrice, "REPLACEMENT", null, null, memberId);
        purseEntries.insert(Ids.newId(), tid, old.teamId(), "REPLACEMENT_REFUND", old.price(), memberId, null);
        purseEntries.insert(Ids.newId(), tid, old.teamId(), "REPLACEMENT_CHARGE", -basePrice, newMemberId, null);
        long seq = events.nextSeq(tid);
        events.insert(Ids.newId(), tid, seq, "REPLACEMENT", null, null, applicantId, old.teamId(), basePrice, null,
                null, true, "ORGANIZER", user.id(), idempotencyKey);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "REPLACEMENT", "squad_member", newMemberId,
                Map.of("replaces", memberId), Map.of("applicantId", applicantId, "role", role.name()));
        streamEvents.publish(tid, "SQUADS", null, "REPLACEMENT", Map.of());
        return new SquadReplaceResult(false, squadViewFor(tid, old.teamId()));
    }

    private RoleCounts activeCountsForTeam(UUID tid, UUID teamId) {
        RoleCounts counts = RoleCounts.ZERO;
        for (MemberRow m : squadMembers.listByTeam(tid, teamId)) {
            if ("ACTIVE".equals(m.status())) {
                counts = counts.plus(Role.valueOf(m.role()));
            }
        }
        return counts;
    }

    private static Role parseRole(String raw) {
        try {
            return Role.valueOf(raw == null ? "" : raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("ROLE_INVALID", "Choose Batsman, Bowler or All-rounder.");
        }
    }

    private Rules currentRules(UUID tid) {
        return rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/TopUpService.java -->
### `app/src/main/java/com/bolibazz/auction/TopUpService.java`
```java
package com.bolibazz.auction;

import com.bolibazz.auction.AuctionDtos.AuctionStateView;
import com.bolibazz.auction.AuctionRepository.AuctionRow;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.viewer.TournamentEventService;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Per-team top-up activation (LLD §B.4, BR-TOP-01 to 06, C-68). */
@Service
public class TopUpService {

    private final TournamentService tournamentService;
    private final RulesRepository rulesRepo;
    private final TeamRepository teams;
    private final AuctionRepository auctions;
    private final AuctionEventRepository events;
    private final TopupActivationRepository topupActivations;
    private final PurseEntryRepository purseEntries;
    private final AuctionService auctionService;
    private final Audit audit;
    private final TournamentEventService streamEvents;

    public TopUpService(TournamentService tournamentService, RulesRepository rulesRepo, TeamRepository teams,
                       AuctionRepository auctions, AuctionEventRepository events, TopupActivationRepository topupActivations,
                       PurseEntryRepository purseEntries, AuctionService auctionService, Audit audit,
                       TournamentEventService streamEvents) {
        this.tournamentService = tournamentService;
        this.rulesRepo = rulesRepo;
        this.teams = teams;
        this.auctions = auctions;
        this.events = events;
        this.topupActivations = topupActivations;
        this.purseEntries = purseEntries;
        this.auctionService = auctionService;
        this.audit = audit;
        this.streamEvents = streamEvents;
    }

    @Transactional
    public AuctionStateView activate(SessionUser user, UUID tid, UUID teamId, int ifMatchVersion, UUID idempotencyKey) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        AuctionRow a = auctions.findForUpdate(tid).orElseThrow(AuctionService::notStarted);
        if (events.existsByIdempotencyKey(tid, idempotencyKey)) {
            return auctionService.view(a); // P-44: a retry does nothing
        }
        if (ifMatchVersion != a.version()) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "STALE_AUCTION",
                    "Someone changed the auction in another session. Reload to see the latest state.",
                    java.util.List.of(), Map.of("state", auctionService.view(a)));
        }
        Rules rules = rulesRepo.find(tid).orElseThrow(TournamentService::notFound).rules();
        if (rules.topupMax() == 0) {
            throw ApiException.notFound("TOPUP_NOT_AVAILABLE", "Top-ups aren't offered for this tournament.");
        }
        if (a.currentLotId() != null) {
            throw ApiException.unprocessable("TOPUP_DURING_BIDDING", "Close or pass the current player first.");
        }
        if (a.topupsUsed() >= rules.topupMax()) {
            throw ApiException.unprocessable("TOPUP_LIMIT_REACHED", "The top-up limit has been reached.");
        }
        TeamRow team = teams.find(tid, teamId).orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        int seq = a.topupsUsed() + 1;
        UUID topupId = Ids.newId();
        topupActivations.insert(topupId, tid, teamId, seq, a.round(), rules.topupPoints(), rules.topupFeeInr(), user.id());
        purseEntries.insert(Ids.newId(), tid, teamId, "TOPUP", rules.topupPoints(), null, topupId);
        long eventSeq = events.nextSeq(tid);
        events.insert(Ids.newId(), tid, eventSeq, "TOPUP", a.round(), null, null, teamId, rules.topupPoints(), null,
                team.name() + " topped up " + rules.topupPoints() + " points.", true, "ORGANIZER", user.id(), idempotencyKey);
        auctions.incrementTopupsUsed(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TOPUP_ACTIVATED", "team", teamId, null,
                Map.of("points", rules.topupPoints(), "feeInr", rules.topupFeeInr()));
        streamEvents.publish(tid, "AUCTION", null, "TOPUP", Map.of());
        return auctionService.view(auctions.find(tid).orElseThrow());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/TopupActivationRepository.java -->
### `app/src/main/java/com/bolibazz/auction/TopupActivationRepository.java`
```java
package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The per-team top-up cash record (LLD §B.2, C-68), organizer-only (BR-TOP-04). */
@Repository
public class TopupActivationRepository {

    public record TopupRow(UUID id, UUID tournamentId, UUID teamId, int seq, int round, int points, int feeInr,
                           UUID activatedBy, Instant activatedAt) {
    }

    private static final String COLS = "id, tournament_id, team_id, seq, round, points, fee_inr, activated_by, activated_at";

    private final JdbcClient jdbc;

    public TopupActivationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID teamId, int seq, int round, int points, int feeInr, UUID activatedBy) {
        jdbc.sql("""
                INSERT INTO topup_activation (id, tournament_id, team_id, seq, round, points, fee_inr, activated_by)
                VALUES (:id, :tid, :team, :seq, :round, :points, :fee, :by)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("seq", seq).param("round", round)
                .param("points", points).param("fee", feeInr).param("by", activatedBy).update();
    }

    public List<TopupRow> list(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM topup_activation WHERE tournament_id = :tid ORDER BY seq")
                .param("tid", tid).query(TopupActivationRepository::map).list();
    }

    static TopupRow map(ResultSet rs, int n) throws SQLException {
        return new TopupRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), (UUID) rs.getObject("team_id"),
                rs.getInt("seq"), rs.getInt("round"), rs.getInt("points"), rs.getInt("fee_inr"),
                (UUID) rs.getObject("activated_by"), rs.getTimestamp("activated_at").toInstant());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/rules/AllocationSolver.java -->
### `app/src/main/java/com/bolibazz/auction/rules/AllocationSolver.java`
```java
package com.bolibazz.auction.rules;

import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.shared.Violation;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * BR-AUC-05 / BR-RND-04,05,07 / BR-APP-05: the exact (not heuristic) allocation-feasibility search (LLD
 * Â§B.3). Whether every remaining player can be assigned so every team ends with exactly squadSize
 * players, every role count lands within [min, max], and no team's cost exceeds its points left.
 */
public final class AllocationSolver {

    // shortcut: budget of 2,000,000 search nodes, then block with SOLVER_BUDGET rather than search
    // forever - blocking is the safe direction (BR-RND-08 relies on every accepted action keeping a
    // valid completion possible). Tune with the module-7 load test (P-40).
    private static final long NODE_BUDGET = 2_000_000;

    private AllocationSolver() {
    }

    public record Feasibility(boolean ok, Violation violation) {
        public static Feasibility feasible() {
            return new Feasibility(true, null);
        }

        public static Feasibility blocked(String code, String message) {
            return new Feasibility(false, Violation.of("allocation", code, message));
        }
    }

    private static final class BudgetExceeded extends RuntimeException {
        BudgetExceeded() {
            super(null, null, false, false);
        }
    }

    /** Thrown by {@link #randomAllocation} when every retry ran out of search budget (not when no allocation exists). */
    public static final class SolverBudgetExceeded extends RuntimeException {
        public SolverBudgetExceeded() {
            super(null, null, false, false);
        }
    }

    private static final class Budget {
        long nodes;

        void tick() {
            if (++nodes > NODE_BUDGET) {
                throw new BudgetExceeded();
            }
        }
    }

    /** One (role, price) class of interchangeable remaining players. */
    private record ClassInfo(Role role, int price, List<UUID> ids) {
    }

    public static Feasibility check(AuctionState s) {
        Limits limits = s.limits();
        List<TeamState> teams = s.teams();
        List<Remaining> remaining = s.remaining();

        // Guard: with() doesn't itself enforce limits (teamsThatCanTake and automatic assignment call
        // checkAssignment directly, without BidRules.teamFit), so a team already over its squad size or
        // a role maximum must be caught here.
        for (TeamState t : teams) {
            if (t.counts().total() > limits.squadSize()) {
                return Feasibility.blocked("ALLOCATION_INFEASIBLE",
                        t.name() + " would have more than " + limits.squadSize() + " players.");
            }
            for (Role r : Role.values()) {
                int max = limits.of(r).max();
                if (t.counts().of(r) > max) {
                    return Feasibility.blocked("ALLOCATION_INFEASIBLE",
                            t.name() + " would have " + t.counts().of(r) + " " + plural(r) + " (maximum " + max + ").");
                }
            }
        }

        // Step 1.1: total places must equal the number of remaining players (a guard; should always hold).
        int totalPlaces = teams.stream().mapToInt(t -> limits.squadSize() - t.counts().total()).sum();
        if (totalPlaces != remaining.size()) {
            return Feasibility.blocked("ALLOCATION_INFEASIBLE", "Pool size and remaining places don't match ("
                    + remaining.size() + " players, " + totalPlaces + " places).");
        }

        // Step 1.2: per team, points left must cover the k cheapest remaining prices (k = places left).
        // k = 0 still needs checking: a team that is already full must not have gone purse-negative.
        List<Integer> pricesAsc = remaining.stream().map(Remaining::price).sorted().toList();
        for (TeamState t : teams) {
            int k = limits.squadSize() - t.counts().total();
            int needed = k == 0 ? 0 : pricesAsc.subList(0, k).stream().mapToInt(Integer::intValue).sum();
            if (t.pointsLeft() < needed) {
                if (k == 0) {
                    return Feasibility.blocked("ALLOCATION_INFEASIBLE", t.name() + " would have " + fmt(t.pointsLeft()) + " left.");
                }
                int minEach = pricesAsc.get(0);
                return Feasibility.blocked("ALLOCATION_INFEASIBLE", t.name() + " would have " + fmt(t.pointsLeft())
                        + " left but need " + k + " more player" + (k == 1 ? "" : "s") + " at " + fmt(minEach)
                        + " minimum each (" + fmt(needed) + ").");
            }
        }

        // Step 1.3: per team and role, the minimum must still be reachable and the maximum must still
        // allow the team to fill all its places.
        Map<Role, Integer> remainingByRole = new EnumMap<>(Role.class);
        for (Role r : Role.values()) {
            remainingByRole.put(r, (int) remaining.stream().filter(p -> p.role() == r).count());
        }
        for (TeamState t : teams) {
            int placesLeft = limits.squadSize() - t.counts().total();
            int capacity = 0;
            for (Role r : Role.values()) {
                int have = t.counts().of(r);
                int min = limits.of(r).min();
                int max = limits.of(r).max();
                int need = min - have;
                if (need > remainingByRole.get(r)) {
                    return Feasibility.blocked("ALLOCATION_INFEASIBLE", t.name() + " can reach only "
                            + (have + remainingByRole.get(r)) + " " + plural(r) + " (minimum " + min + ").");
                }
                capacity += Math.max(0, max - have);
            }
            if (capacity < placesLeft) {
                return Feasibility.blocked("ALLOCATION_INFEASIBLE", t.name() + "'s role maximums allow only "
                        + capacity + " more players but " + placesLeft + " places remain.");
            }
        }

        // Step 1.4: every remaining player must have at least one team that could take them alone.
        for (Remaining p : remaining) {
            boolean placeable = teams.stream().anyMatch(t -> couldTakeAlone(t, p, limits));
            if (!placeable) {
                return Feasibility.blocked("ALLOCATION_INFEASIBLE", namedReason(p));
            }
        }

        // Step 2: exact search, depth-first team by team (sorted by points left descending), memoised on
        // (team index, remaining class-count vector).
        List<ClassInfo> classes = classesOf(remaining);
        int[] avail = new int[classes.size()];
        Arrays.setAll(avail, i -> classes.get(i).ids().size());
        List<TeamState> order = teams.stream().sorted(Comparator.comparingInt(TeamState::pointsLeft).reversed()).toList();
        Budget budget = new Budget();
        try {
            if (exists(order, 0, avail, classes, limits, budget, new HashMap<>())) {
                return Feasibility.feasible();
            }
        } catch (BudgetExceeded e) {
            return Feasibility.blocked("SOLVER_BUDGET", "Can't confirm this bid is safe; try a lower amount or contact support");
        }

        // Step 3: step 1 passed but the exhaustive search still found no witness - name the most
        // expensive remaining player (the same "could then go to no team" wording).
        return remaining.stream().max(Comparator.comparingInt(Remaining::price))
                .map(p -> Feasibility.blocked("ALLOCATION_INFEASIBLE", namedReason(p)))
                .orElseGet(() -> Feasibility.blocked("ALLOCATION_INFEASIBLE",
                        "No way remains to fill every squad within the purses and role limits."));
    }

    public static Feasibility checkAssignment(AuctionState s, UUID applicantId, UUID teamId, int price) {
        return check(s.with(applicantId, teamId, price));
    }

    /** BR-RND-04: every team for which {@code checkAssignment} at the player's own applicable price is ok. */
    public static List<UUID> teamsThatCanTake(AuctionState s, UUID applicantId) {
        Remaining p = s.remaining().stream().filter(r -> r.applicantId().equals(applicantId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Not in remaining: " + applicantId));
        List<UUID> out = new ArrayList<>();
        for (TeamState t : s.teams()) {
            if (checkAssignment(s, applicantId, t.id(), p.price()).ok()) {
                out.add(t.id());
            }
        }
        return out;
    }

    /**
     * BR-RND-05: the same search with the team order shuffled at each step, so any result is valid by
     * construction. Retries a few times on budget exhaustion (a different shuffle may finish within
     * budget) before giving up with {@link SolverBudgetExceeded} - that's a distinct outcome from "no
     * allocation exists" (empty), since callers rely on BR-RND-08's invariant that one always exists here.
     */
    public static Optional<Map<UUID, UUID>> randomAllocation(AuctionState s, RandomGenerator rng) {
        final int maxAttempts = 3;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            Limits limits = s.limits();
            List<ClassInfo> classes = classesOf(s.remaining());
            int[] avail = new int[classes.size()];
            Arrays.setAll(avail, i -> classes.get(i).ids().size());
            List<TeamState> pool = new ArrayList<>(s.teams());
            Map<UUID, int[]> perTeamTake = new LinkedHashMap<>();
            Budget budget = new Budget();
            boolean found;
            try {
                found = randomFill(pool, avail, classes, limits, rng, budget, perTeamTake);
            } catch (BudgetExceeded e) {
                if (attempt == maxAttempts) {
                    throw new SolverBudgetExceeded();
                }
                continue;
            }
            if (!found) {
                return Optional.empty();
            }
            return Optional.of(resultOf(classes, perTeamTake, rng));
        }
        throw new IllegalStateException("unreachable");
    }

    private static Map<UUID, UUID> resultOf(List<ClassInfo> classes, Map<UUID, int[]> perTeamTake, RandomGenerator rng) {
        // Specific player IDs within a class are interchangeable (same role and price): hand them out at random.
        Map<UUID, UUID> result = new LinkedHashMap<>();
        for (int c = 0; c < classes.size(); c++) {
            List<UUID> ids = new ArrayList<>(classes.get(c).ids());
            shuffle(ids, rng);
            int pos = 0;
            for (Map.Entry<UUID, int[]> e : perTeamTake.entrySet()) {
                int n = e.getValue()[c];
                for (int i = 0; i < n; i++) {
                    result.put(ids.get(pos++), e.getKey());
                }
            }
        }
        return result;
    }

    private static boolean couldTakeAlone(TeamState t, Remaining p, Limits limits) {
        int placesLeft = limits.squadSize() - t.counts().total();
        return placesLeft > 0 && t.counts().of(p.role()) < limits.of(p.role()).max() && t.pointsLeft() >= p.price();
    }

    private static String namedReason(Remaining p) {
        String group = p.groupName() != null ? p.groupName() + ", " : "";
        return p.name() + " (" + group + p.price() + ") could then go to no team.";
    }

    private static String fmt(long n) {
        return NumberFormat.getIntegerInstance(Locale.ENGLISH).format(n);
    }

    private static String plural(Role role) {
        return switch (role) {
            case BATSMAN -> "Batsmen";
            case BOWLER -> "Bowlers";
            case ALL_ROUNDER -> "All-rounders";
        };
    }

    private static List<ClassInfo> classesOf(List<Remaining> remaining) {
        Map<String, ClassInfo> byKey = new LinkedHashMap<>();
        for (Remaining r : remaining) {
            String key = r.role() + "#" + r.price();
            byKey.computeIfAbsent(key, k -> new ClassInfo(r.role(), r.price(), new ArrayList<>())).ids().add(r.applicantId());
        }
        return new ArrayList<>(byKey.values());
    }

    // --- exact (deterministic, memoised) search --------------------------------------------------

    private static boolean exists(List<TeamState> order, int idx, int[] avail, List<ClassInfo> classes, Limits limits,
                                   Budget budget, Map<String, Boolean> memo) {
        budget.tick();
        if (idx == order.size()) {
            return allZero(avail);
        }
        String key = idx + "|" + Arrays.toString(avail);
        Boolean cached = memo.get(key);
        if (cached != null) {
            return cached;
        }
        TeamState team = order.get(idx);
        int placesLeft = limits.squadSize() - team.counts().total();
        boolean result = fillTeam(team, limits, classes, avail, 0, placesLeft, 0, RoleCounts.ZERO,
                new int[classes.size()], order, idx, budget, memo);
        memo.put(key, result);
        return result;
    }

    private static boolean fillTeam(TeamState team, Limits limits, List<ClassInfo> classes, int[] avail, int classIdx,
                                     int placesLeft, int cost, RoleCounts added, int[] take, List<TeamState> order,
                                     int teamIdx, Budget budget, Map<String, Boolean> memo) {
        budget.tick();
        if (classIdx == classes.size()) {
            if (placesLeft != 0 || !withinRoleLimits(team, limits, added)) {
                return false;
            }
            int[] newAvail = avail.clone();
            for (int i = 0; i < take.length; i++) {
                newAvail[i] -= take[i];
            }
            return exists(order, teamIdx + 1, newAvail, classes, limits, budget, memo);
        }
        ClassInfo cls = classes.get(classIdx);
        int maxTake = Math.min(avail[classIdx], placesLeft);
        // Largest x first: greedily saturating each class before falling back to the next one finds a
        // witness fast whenever there's slack, and still tries every x (just in a different order) when
        // there isn't, so correctness is unaffected - only how quickly a witness (or the budget) is hit.
        for (int x = maxTake; x >= 0; x--) {
            int newCost = cost + x * cls.price();
            if (newCost > team.pointsLeft()) {
                continue; // this x costs too much; a smaller one might not
            }
            RoleCounts newAdded = plusN(added, cls.role(), x);
            if (newAdded.of(cls.role()) + team.counts().of(cls.role()) > limits.of(cls.role()).max()) {
                continue; // this x breaks the role maximum; a smaller one might not
            }
            take[classIdx] = x;
            if (fillTeam(team, limits, classes, avail, classIdx + 1, placesLeft - x, newCost, newAdded, take, order,
                    teamIdx, budget, memo)) {
                return true;
            }
        }
        take[classIdx] = 0;
        return false;
    }

    // --- random (shuffled, un-memoised) search ----------------------------------------------------

    private static boolean randomFill(List<TeamState> remainingTeams, int[] avail, List<ClassInfo> classes, Limits limits,
                                       RandomGenerator rng, Budget budget, Map<UUID, int[]> perTeamTake) {
        budget.tick();
        if (remainingTeams.isEmpty()) {
            return allZero(avail);
        }
        List<TeamState> order = new ArrayList<>(remainingTeams);
        shuffle(order, rng);
        TeamState team = order.get(0);
        List<TeamState> rest = order.subList(1, order.size());

        List<int[]> combos = new ArrayList<>();
        int placesLeft = limits.squadSize() - team.counts().total();
        collectCombos(team, limits, classes, avail, 0, placesLeft, 0, RoleCounts.ZERO, new int[classes.size()], combos, budget);
        shuffle(combos, rng);
        for (int[] take : combos) {
            int[] newAvail = avail.clone();
            for (int i = 0; i < take.length; i++) {
                newAvail[i] -= take[i];
            }
            perTeamTake.put(team.id(), take);
            if (randomFill(rest, newAvail, classes, limits, rng, budget, perTeamTake)) {
                return true;
            }
            perTeamTake.remove(team.id());
        }
        return false;
    }

    private static void collectCombos(TeamState team, Limits limits, List<ClassInfo> classes, int[] avail, int classIdx,
                                       int placesLeft, int cost, RoleCounts added, int[] take, List<int[]> out, Budget budget) {
        budget.tick();
        if (classIdx == classes.size()) {
            if (placesLeft == 0 && withinRoleLimits(team, limits, added)) {
                out.add(take.clone());
            }
            return;
        }
        ClassInfo cls = classes.get(classIdx);
        int maxTake = Math.min(avail[classIdx], placesLeft);
        for (int x = 0; x <= maxTake; x++) {
            int newCost = cost + x * cls.price();
            if (newCost > team.pointsLeft()) {
                break;
            }
            RoleCounts newAdded = plusN(added, cls.role(), x);
            if (newAdded.of(cls.role()) + team.counts().of(cls.role()) > limits.of(cls.role()).max()) {
                break;
            }
            take[classIdx] = x;
            collectCombos(team, limits, classes, avail, classIdx + 1, placesLeft - x, newCost, newAdded, take, out, budget);
        }
        take[classIdx] = 0;
    }

    // --- shared helpers ----------------------------------------------------------------------------

    private static boolean withinRoleLimits(TeamState team, Limits limits, RoleCounts added) {
        for (Role r : Role.values()) {
            int total = team.counts().of(r) + added.of(r);
            if (total < limits.of(r).min() || total > limits.of(r).max()) {
                return false;
            }
        }
        return true;
    }

    private static RoleCounts plusN(RoleCounts base, Role role, int n) {
        RoleCounts result = base;
        for (int i = 0; i < n; i++) {
            result = result.plus(role);
        }
        return result;
    }

    private static boolean allZero(int[] avail) {
        for (int a : avail) {
            if (a != 0) {
                return false;
            }
        }
        return true;
    }

    private static <T> void shuffle(List<T> list, RandomGenerator rng) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            T tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/rules/AuctionDraw.java -->
### `app/src/main/java/com/bolibazz/auction/rules/AuctionDraw.java`
```java
package com.bolibazz.auction.rules;

import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import java.util.List;
import java.util.random.RandomGenerator;

/** BR-RND-01: random set draw, then random player draw within the set. */
public final class AuctionDraw {

    private AuctionDraw() {
    }

    public static Role nextSet(List<Role> remainingRolesWithPlayers, RandomGenerator rng) {
        return remainingRolesWithPlayers.get(rng.nextInt(remainingRolesWithPlayers.size()));
    }

    public static Remaining nextPlayer(List<Remaining> playersInSet, RandomGenerator rng) {
        return playersInSet.get(rng.nextInt(playersInSet.size()));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/rules/AuctionState.java -->
### `app/src/main/java/com/bolibazz/auction/rules/AuctionState.java`
```java
package com.bolibazz.auction.rules;

import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A snapshot of the auction the service builds from the database (LLD Â§B.3). Pure data, reusing
 * {@code PoolFeasibilityChecker}'s {@code Role}, {@code RoleCounts} and {@code Limits} unchanged.
 */
public record AuctionState(Limits limits, List<TeamState> teams, List<Remaining> remaining) {

    /** Places left = {@code limits.squadSize() - counts.total()}. */
    public record TeamState(UUID id, String name, int pointsLeft, RoleCounts counts) {
    }

    /** An approved player not yet in squad_member, at their own applicable price (base or group). */
    public record Remaining(UUID applicantId, String name, Role role, int price, String groupName) {
    }

    /** The state after hypothetically assigning {@code applicantId} to {@code teamId} at {@code price}. */
    public AuctionState with(UUID applicantId, UUID teamId, int price) {
        Remaining assigned = remaining.stream().filter(r -> r.applicantId().equals(applicantId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Not in remaining: " + applicantId));
        List<Remaining> newRemaining = new ArrayList<>(remaining);
        newRemaining.remove(assigned);
        List<TeamState> newTeams = new ArrayList<>();
        for (TeamState t : teams) {
            if (t.id().equals(teamId)) {
                newTeams.add(new TeamState(t.id(), t.name(), t.pointsLeft() - price, t.counts().plus(assigned.role())));
            } else {
                newTeams.add(t);
            }
        }
        return new AuctionState(limits, newTeams, newRemaining);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/auction/rules/BidRules.java -->
### `app/src/main/java/com/bolibazz/auction/rules/BidRules.java`
```java
package com.bolibazz.auction.rules;

import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.shared.Violation;
import java.util.Map;
import java.util.Optional;

/** BR-AUC-02,03,04: per-bid local checks (LLD Â§B.3). Each returns the first violation, if any. */
public final class BidRules {

    private BidRules() {
    }

    /** BR-AUC-02/03 (AC-AUC-01/02/03): the opening price, then highest bid plus the minimum increment. */
    public static Optional<Violation> minimum(int amount, int openingPrice, Integer currentHighestOrNull, int increment) {
        int next = currentHighestOrNull == null ? openingPrice : currentHighestOrNull + increment;
        if (amount < next) {
            return Optional.of(new Violation("amount", "BID_BELOW_MINIMUM", "Next valid bid is " + next + ".",
                    Map.of("next", next)));
        }
        return Optional.empty();
    }

    /** BR-AUC-04 (AC-AUC-05): squad places, then role maximum, then purse, in that order. */
    public static Optional<Violation> teamFit(TeamState team, Role role, int amount, Limits limits) {
        int placesLeft = limits.squadSize() - team.counts().total();
        if (placesLeft == 0) {
            return Optional.of(new Violation("teamId", "TEAM_FULL",
                    team.name() + " squad is full (" + limits.squadSize() + " of " + limits.squadSize() + ").",
                    Map.of("squadSize", limits.squadSize())));
        }
        int roleCount = team.counts().of(role);
        int roleMax = limits.of(role).max();
        if (roleCount >= roleMax) {
            return Optional.of(new Violation("teamId", "ROLE_MAXIMUM",
                    team.name() + " already have " + roleCount + " " + plural(role) + " (maximum " + roleMax + ").",
                    Map.of("role", role.name(), "count", roleCount, "max", roleMax)));
        }
        if (amount > team.pointsLeft()) {
            return Optional.of(new Violation("amount", "PURSE_EXCEEDED",
                    team.name() + " have only " + team.pointsLeft() + " points.", Map.of("pointsLeft", team.pointsLeft())));
        }
        return Optional.empty();
    }

    private static String plural(Role role) {
        return switch (role) {
            case BATSMAN -> "Batsmen";
            case BOWLER -> "Bowlers";
            case ALL_ROUNDER -> "All-rounders";
        };
    }
}
```
