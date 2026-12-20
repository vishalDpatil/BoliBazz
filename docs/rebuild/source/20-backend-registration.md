# Backend source: package com.bolibazz.registration

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/registration/ApplicantController.java` | 120 |
| `app/src/main/java/com/bolibazz/registration/ApplicantDtos.java` | 58 |
| `app/src/main/java/com/bolibazz/registration/ApplicantRepository.java` | 160 |
| `app/src/main/java/com/bolibazz/registration/ApplicantService.java` | 530 |
| `app/src/main/java/com/bolibazz/registration/RefundRepository.java` | 56 |
| `app/src/main/java/com/bolibazz/registration/RegistrationController.java` | 78 |
| `app/src/main/java/com/bolibazz/registration/rules/PoolFeasibilityChecker.java` | 138 |

<!-- FILE: app/src/main/java/com/bolibazz/registration/ApplicantController.java -->
### `app/src/main/java/com/bolibazz/registration/ApplicantController.java`
```java
package com.bolibazz.registration;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantDtos.*;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.shared.ImageResponses;
import com.bolibazz.shared.RequestHeaders;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Organizer API for module 2 (LLD 07 §6). Ownership is checked in the service on every call. */
@RestController
@RequestMapping("/api/v1/tournaments/{tid}/applicants")
public class ApplicantController {

    private final ApplicantService service;

    public ApplicantController(ApplicantService service) {
        this.service = service;
    }

    @GetMapping
    public List<ApplicantView> list(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                    @RequestParam(required = false) List<String> status) {
        return service.list(user, tid, status);
    }

    @GetMapping("/{id}")
    public ApplicantView get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id) {
        return service.get(user, tid, id);
    }

    @PatchMapping("/{id}")
    public ApplicantView update(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                @RequestHeader("If-Match") String ifMatch, @RequestBody UpdateApplicantRequest body) {
        return service.update(user, tid, id, body, RequestHeaders.parseVersion(ifMatch));
    }

    @PutMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApplicantView setPhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                  @RequestParam("file") MultipartFile file) throws IOException {
        return service.setPhoto(user, tid, id, file.getBytes());
    }

    @DeleteMapping("/{id}/photo")
    public ApplicantView removePhoto(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id) {
        return service.removePhoto(user, tid, id);
    }

    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> photo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id) {
        return ImageResponses.privateCached(service.photo(user, tid, id));
    }

    @PostMapping("/{id}/verify-payment")
    public AlreadyRecorded verifyPayment(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id) {
        return service.verifyPayment(user, tid, id);
    }

    @PostMapping("/{id}/approve")
    public ApplicantView approve(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                 @RequestBody ApproveRequest body) {
        return service.approve(user, tid, id, body);
    }

    @PatchMapping("/{id}/price-group")
    public ApplicantView priceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                    @RequestHeader("If-Match") String ifMatch, @RequestBody SetPriceGroupRequest body) {
        return service.setPriceGroup(user, tid, id, body, RequestHeaders.parseVersion(ifMatch));
    }

    @PostMapping("/{id}/reject")
    public AlreadyRecorded reject(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                  @RequestBody(required = false) CloseRequest body) {
        return service.reject(user, tid, id, body == null ? null : body.reason());
    }

    @PostMapping("/{id}/release")
    public AlreadyRecorded release(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                   @RequestBody(required = false) RefundRequest body) {
        return service.release(user, tid, id, body);
    }

    @PostMapping("/{id}/withdraw")
    public AlreadyRecorded withdraw(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID id,
                                    @RequestBody(required = false) RefundRequest body) {
        return service.withdraw(user, tid, id, body);
    }

    // Literal segments ("pool", "replacement-list", "refunds") rank above the "/{id}" pattern above,
    // so these are matched correctly and never treated as an applicant ID.

    @GetMapping("/pool")
    public PoolFeasibilityChecker.PoolStatus pool(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.pool(user, tid);
    }

    @GetMapping("/replacement-list")
    public List<ReplacementCandidate> replacementList(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.replacementList(user, tid);
    }

    @GetMapping("/refunds")
    public List<RefundView> refunds(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.refunds(user, tid);
    }

    @PostMapping("/bulk-approve")
    public BulkApproveResult bulkApprove(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.bulkApprove(user, tid);
    }

}
```

<!-- FILE: app/src/main/java/com/bolibazz/registration/ApplicantDtos.java -->
### `app/src/main/java/com/bolibazz/registration/ApplicantDtos.java`
```java
package com.bolibazz.registration;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** API records for module 2 (LLD 07 §5, §6). Entities never leave the service layer. */
public final class ApplicantDtos {

    private ApplicantDtos() {
    }

    public record RegistrationInfo(String tournamentName, int registrationFeeInr, boolean photoRequired) {
    }

    public record RegisterResult(UUID applicantId, String message) {
    }

    /** Organizer list/detail view. Phone is private: never served by any viewer-reachable endpoint (BR-ACC-02 pattern). */
    public record ApplicantView(UUID id, String name, String phone, boolean declaredBatting, boolean declaredBowling,
                                String submittedBy, String status, String photoUrl, String approvedRole,
                                UUID priceGroupId, String closedReason, Instant createdAt, int version,
                                String jerseySize) {
    }

    public record BulkApproveResult(int verifiedCount, int approvedCount, int skippedCount) {
    }

    public record UpdateApplicantRequest(String name, String phone, Boolean declaredBatting, Boolean declaredBowling,
                                         String jerseySize) {
    }

    public record ApproveRequest(String role, UUID priceGroupId) {
    }

    // Named distinctly from tournament.SetupExtrasService.PriceGroupRequest: two Java types sharing a simple
    // name collapse into one OpenAPI schema (springdoc keys schemas by simple name), silently corrupting
    // whichever one loses - this field (priceGroupId) is not name/price.
    public record SetPriceGroupRequest(UUID priceGroupId) {
    }

    public record CloseRequest(String reason) {
    }

    public record RefundRequest(Integer refundAmount, String reason) {
    }

    public record AlreadyRecorded(boolean alreadyRecorded, ApplicantView applicant) {
    }

    public record ReplacementCandidate(UUID id, String name, boolean declaredBatting, boolean declaredBowling,
                                       List<String> eligibleRoles) {
    }

    public record RefundView(UUID id, UUID applicantId, String applicantName, String reasonCode, int proposedAmount,
                             int recordedAmount, String reasonText, Instant recordedAt) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/registration/ApplicantRepository.java -->
### `app/src/main/java/com/bolibazz/registration/ApplicantRepository.java`
```java
package com.bolibazz.registration;

import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Applications, one row per lifecycle (LLD 07 §3.1). Every method takes the tournament ID (BR-ACC-02). */
@Repository
public class ApplicantRepository {

    public record ApplicantRow(UUID id, UUID tournamentId, String name, String phone, boolean declaredBatting,
                               boolean declaredBowling, String submittedBy, UUID photoImageId, String status,
                               Instant paymentVerifiedAt, UUID paymentVerifiedBy, String approvedRole,
                               Instant approvedAt, UUID approvedBy, UUID priceGroupId, Instant closedAt,
                               UUID closedBy, String closedReason, Instant createdAt, int version, String jerseySize) {
    }

    private static final String COLS = """
            id, tournament_id, name, phone, declared_batting, declared_bowling, submitted_by, photo_image_id,
            status, payment_verified_at, payment_verified_by, approved_role, approved_at, approved_by,
            price_group_id, closed_at, closed_by, closed_reason, created_at, version, jersey_size""";

    private final JdbcClient jdbc;

    public ApplicantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, String name, String phone, boolean declaredBatting, boolean declaredBowling,
                       String submittedBy, String jerseySize) {
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling, submitted_by, jersey_size)
                VALUES (:id, :tid, :name, :phone, :bat, :bowl, :by, :jersey)""")
                .param("id", id).param("tid", tid).param("name", name).param("phone", phone)
                .param("bat", declaredBatting).param("bowl", declaredBowling).param("by", submittedBy)
                .param("jersey", jerseySize).update();
    }

    public Optional<ApplicantRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM applicant WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(ApplicantRepository::map).optional();
    }

    /** Locks the row for the rest of the transaction, so two concurrent actions on the same applicant serialize. */
    public Optional<ApplicantRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM applicant WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(ApplicantRepository::map).optional();
    }

    public List<ApplicantRow> list(UUID tid, List<String> statuses) {
        String arr = statuses == null || statuses.isEmpty() ? null
                : statuses.stream().collect(java.util.stream.Collectors.joining(",", "{", "}"));
        return jdbc.sql("SELECT " + COLS + " FROM applicant WHERE tournament_id = :tid"
                        + " AND (CAST(:statuses AS text[]) IS NULL OR status = ANY(CAST(:statuses AS text[])))"
                        + " ORDER BY created_at")
                .param("tid", tid).param("statuses", arr)
                .query(ApplicantRepository::map).list();
    }

    /** Current approved counts by role, for the pool-feasibility check and the pool banner (BR-APP-04). */
    public PoolFeasibilityChecker.RoleCounts approvedCounts(UUID tid) {
        return jdbc.sql("""
                SELECT approved_role, count(*) AS n FROM applicant
                WHERE tournament_id = :tid AND status = 'APPROVED' GROUP BY approved_role""")
                .param("tid", tid).query((rs, n) -> new Object[] {rs.getString("approved_role"), rs.getInt("n")}).list()
                .stream().reduce(PoolFeasibilityChecker.RoleCounts.ZERO, (acc, row) -> switch ((String) row[0]) {
                    case "BATSMAN" -> new PoolFeasibilityChecker.RoleCounts(acc.batsman() + (int) row[1], acc.bowler(), acc.allRounder());
                    case "BOWLER" -> new PoolFeasibilityChecker.RoleCounts(acc.batsman(), acc.bowler() + (int) row[1], acc.allRounder());
                    default -> new PoolFeasibilityChecker.RoleCounts(acc.batsman(), acc.bowler(), acc.allRounder() + (int) row[1]);
                }, (a, b) -> a);
    }

    public boolean updateDetails(UUID tid, UUID id, String name, String phone, boolean declaredBatting,
                                 boolean declaredBowling, String jerseySize, int expectedVersion) {
        return jdbc.sql("""
                UPDATE applicant SET name = :name, phone = :phone, declared_batting = :bat, declared_bowling = :bowl,
                       jersey_size = :jersey, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("name", name).param("phone", phone).param("bat", declaredBatting).param("bowl", declaredBowling)
                .param("jersey", jerseySize).param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    public void setPhoto(UUID tid, UUID id, UUID photoImageId) {
        jdbc.sql("UPDATE applicant SET photo_image_id = :img, updated_at = now(), version = version + 1"
                + " WHERE tournament_id = :tid AND id = :id")
                .param("img", photoImageId).param("tid", tid).param("id", id).update();
    }

    /** SUBMITTED -> PAYMENT_VERIFIED. Returns false if it was already past SUBMITTED (P-36: caller treats that as "already recorded"). */
    public boolean verifyPayment(UUID tid, UUID id, UUID verifiedBy) {
        return jdbc.sql("""
                UPDATE applicant SET status = 'PAYMENT_VERIFIED', payment_verified_at = now(), payment_verified_by = :by,
                       updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND status = 'SUBMITTED'""")
                .param("by", verifiedBy).param("tid", tid).param("id", id).update() == 1;
    }

    /** PAYMENT_VERIFIED -> APPROVED. */
    public void approve(UUID tid, UUID id, String role, UUID priceGroupId, UUID approvedBy) {
        jdbc.sql("""
                UPDATE applicant SET status = 'APPROVED', approved_role = :role, price_group_id = :grp,
                       approved_at = now(), approved_by = :by, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("role", role).param("grp", priceGroupId).param("by", approvedBy).param("tid", tid).param("id", id).update();
    }

    /** APPROVED only, and only before the auction starts (checked by the caller, BR-APP-08). */
    public boolean setPriceGroup(UUID tid, UUID id, UUID priceGroupId, int expectedVersion) {
        return jdbc.sql("""
                UPDATE applicant SET price_group_id = :grp, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("grp", priceGroupId).param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    /** SUBMITTED -> REJECTED. Returns false if it was already closed (P-36). */
    public boolean reject(UUID tid, UUID id, UUID closedBy, String reason) {
        return close(tid, id, "REJECTED", closedBy, reason, "SUBMITTED");
    }

    /** PAYMENT_VERIFIED -> RELEASED. Returns false if it was already closed (P-36). */
    public boolean release(UUID tid, UUID id, UUID closedBy, String reason) {
        return close(tid, id, "RELEASED", closedBy, reason, "PAYMENT_VERIFIED");
    }

    /** APPROVED -> WITHDRAWN. Returns false if it was already closed (P-36). */
    public boolean withdraw(UUID tid, UUID id, UUID closedBy, String reason) {
        return close(tid, id, "WITHDRAWN", closedBy, reason, "APPROVED");
    }

    private boolean close(UUID tid, UUID id, String newStatus, UUID closedBy, String reason, String fromStatus) {
        return jdbc.sql("""
                UPDATE applicant SET status = :s, closed_at = now(), closed_by = :by, closed_reason = :reason,
                       updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND status = :from""")
                .param("s", newStatus).param("by", closedBy).param("reason", reason)
                .param("tid", tid).param("id", id).param("from", fromStatus).update() == 1;
    }

    static ApplicantRow map(ResultSet rs, int n) throws SQLException {
        return new ApplicantRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getString("name"),
                rs.getString("phone"), rs.getBoolean("declared_batting"), rs.getBoolean("declared_bowling"),
                rs.getString("submitted_by"), (UUID) rs.getObject("photo_image_id"), rs.getString("status"),
                ts(rs, "payment_verified_at"), (UUID) rs.getObject("payment_verified_by"), rs.getString("approved_role"),
                ts(rs, "approved_at"), (UUID) rs.getObject("approved_by"), (UUID) rs.getObject("price_group_id"),
                ts(rs, "closed_at"), (UUID) rs.getObject("closed_by"), rs.getString("closed_reason"),
                ts(rs, "created_at"), rs.getInt("version"), rs.getString("jersey_size"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/registration/ApplicantService.java -->
### `app/src/main/java/com/bolibazz/registration/ApplicantService.java`
```java
package com.bolibazz.registration;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.registration.ApplicantDtos.*;
import com.bolibazz.registration.ApplicantRepository.ApplicantRow;
import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.RefundRepository.RefundRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.LogoImages;
import com.bolibazz.tournament.PriceGroupRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.TournamentService;
import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration, cash payment, approval, price groups, withdrawal and refunds (LLD 07). Public registration
 * methods take a token or viewer code, never a session; organizer methods resolve ownership through
 * {@link TournamentService#owned} exactly as module 1 does, so isolation (BR-ACC-02) is identical everywhere.
 */
@Service
public class ApplicantService {

    private final TournamentService tournamentService;
    private final TournamentRepository tournaments;
    private final RulesRepository rules;
    private final PriceGroupRepository priceGroups;
    private final ApplicantRepository applicants;
    private final RefundRepository refunds;
    private final ImageRepository images;
    private final Audit audit;

    public ApplicantService(TournamentService tournamentService, TournamentRepository tournaments, RulesRepository rules,
                            PriceGroupRepository priceGroups, ApplicantRepository applicants, RefundRepository refunds,
                            ImageRepository images, Audit audit) {
        this.tournamentService = tournamentService;
        this.tournaments = tournaments;
        this.rules = rules;
        this.priceGroups = priceGroups;
        this.applicants = applicants;
        this.refunds = refunds;
        this.images = images;
        this.audit = audit;
    }

    // ================================================================== public registration

    @Transactional(readOnly = true)
    public RegistrationInfo registrationInfo(String token) {
        TournamentRow t = byToken(token);
        Rules r = currentRules(t.id());
        return new RegistrationInfo(t.name(), r.registrationFeeInr(), r.photoRequired());
    }

    @Transactional
    public RegisterResult register(String token, String rawName, String rawPhone, boolean declaredBatting,
                                   boolean declaredBowling, String rawSubmittedBy, String rawJerseySize, byte[] photo) {
        TournamentRow t = byToken(token);
        Rules r = currentRules(t.id());
        String name = cleanName(rawName);
        String phone = cleanPhone(rawPhone);
        requireSkill(declaredBatting, declaredBowling);
        String submittedBy = "HELPER".equalsIgnoreCase(rawSubmittedBy) ? "HELPER" : "SELF";
        String jerseySize = cleanJerseySize(rawJerseySize);
        if (r.photoRequired() && (photo == null || photo.length == 0)) {
            throw ApiException.unprocessable("PHOTO_REQUIRED", "Add a photo to submit your application.");
        }
        UUID id = Ids.newId();
        applicants.insert(id, t.id(), name, phone, declaredBatting, declaredBowling, submittedBy, jerseySize);
        if (photo != null && photo.length > 0) {
            ImageRepository.Image img = LogoImages.process(photo); // same crop-square + strip-metadata pipeline (BR-REG-06)
            UUID imageId = Ids.newId();
            images.insert(imageId, t.id(), "PHOTO", img);
            applicants.setPhoto(t.id(), id, imageId);
        }
        audit.record(t.id(), Audit.Actor.SYSTEM, null, "APPLICANT_SUBMITTED", "applicant", id, null,
                Map.of("name", name, "submittedBy", submittedBy));
        return new RegisterResult(id, "Submitted \u2013 pay the organizer \u20B9" + fmt(r.registrationFeeInr()) + " in cash");
    }

    /** Gated on APPROVED (E-45): a pending, rejected, released or withdrawn applicant's photo is never public. */
    @Transactional(readOnly = true)
    public ImageRepository.Image approvedPhoto(UUID tournamentId, UUID applicantId) {
        ApplicantRow a = applicants.find(tournamentId, applicantId).orElseThrow(ApplicantService::photoNotFound);
        if (!"APPROVED".equals(a.status()) || a.photoImageId() == null) {
            throw photoNotFound();
        }
        return images.find(tournamentId, a.photoImageId()).orElseThrow(ApplicantService::photoNotFound);
    }

    // ================================================================== organizer: list, detail, edit

    private static final java.util.Set<String> VALID_STATUSES = java.util.Set.of(
            "SUBMITTED", "PAYMENT_VERIFIED", "APPROVED", "REJECTED", "RELEASED", "WITHDRAWN");

    @Transactional(readOnly = true)
    public List<ApplicantView> list(SessionUser user, UUID tid, List<String> statuses) {
        tournamentService.owned(user, tid);
        List<String> cleanStatuses = null;
        if (statuses != null && !statuses.isEmpty()) {
            cleanStatuses = new ArrayList<>(statuses.size());
            for (String s : statuses) {
                String upper = s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
                if (!VALID_STATUSES.contains(upper)) {
                    throw ApiException.unprocessable("STATUS_INVALID", "Unknown applicant status: " + s);
                }
                cleanStatuses.add(upper);
            }
        }
        return applicants.list(tid, cleanStatuses).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public ApplicantView get(SessionUser user, UUID tid, UUID id) {
        tournamentService.owned(user, tid);
        return view(applicants.find(tid, id).orElseThrow(ApplicantService::notFound));
    }

    @Transactional
    public ApplicantView update(SessionUser user, UUID tid, UUID id, UpdateApplicantRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        String name = cleanName(body.name() != null ? body.name() : a.name());
        String phone = cleanPhone(body.phone() != null ? body.phone() : a.phone());
        boolean bat = body.declaredBatting() != null ? body.declaredBatting() : a.declaredBatting();
        boolean bowl = body.declaredBowling() != null ? body.declaredBowling() : a.declaredBowling();
        String jerseySize = body.jerseySize() != null ? cleanJerseySize(body.jerseySize()) : a.jerseySize();
        requireSkill(bat, bowl);
        if (!applicants.updateDetails(tid, id, name, phone, bat, bowl, jerseySize, expectedVersion)) {
            throw stale();
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_UPDATED", "applicant", id,
                Map.of("name", a.name(), "phone", a.phone()), Map.of("name", name, "phone", phone));
        return view(applicants.find(tid, id).orElseThrow());
    }

    @Transactional
    public ApplicantView setPhoto(SessionUser user, UUID tid, UUID id, byte[] bytes) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        ImageRepository.Image img = LogoImages.process(bytes);
        UUID imageId = Ids.newId();
        images.insert(imageId, tid, "PHOTO", img);
        applicants.setPhoto(tid, id, imageId);
        if (a.photoImageId() != null) {
            images.delete(tid, a.photoImageId());
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_PHOTO_SET", "applicant", id, null,
                Map.of("sha256", img.sha256()));
        return view(applicants.find(tid, id).orElseThrow());
    }

    @Transactional
    public ApplicantView removePhoto(SessionUser user, UUID tid, UUID id) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if (a.photoImageId() != null) {
            applicants.setPhoto(tid, id, null);
            images.delete(tid, a.photoImageId());
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_PHOTO_REMOVED", "applicant", id, null, null);
        }
        return view(applicants.find(tid, id).orElseThrow());
    }

    /** Organizer view: always available, whatever the status (approval screens need to see it before approval). */
    @Transactional(readOnly = true)
    public ImageRepository.Image photo(SessionUser user, UUID tid, UUID id) {
        tournamentService.owned(user, tid);
        ApplicantRow a = applicants.find(tid, id).orElseThrow(ApplicantService::notFound);
        if (a.photoImageId() == null) {
            throw photoNotFound();
        }
        return images.find(tid, a.photoImageId()).orElseThrow(ApplicantService::photoNotFound);
    }

    // ================================================================== organizer: payment, approval, price group

    @Transactional
    public AlreadyRecorded verifyPayment(SessionUser user, UUID tid, UUID id) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if (List.of("PAYMENT_VERIFIED", "APPROVED", "WITHDRAWN", "RELEASED").contains(a.status())) {
            return new AlreadyRecorded(true, view(a)); // BR-REG-04, E-02: a repeated tap records nothing new
        }
        if (!"SUBMITTED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_REJECTED", "This application was rejected; there's no payment to verify.");
        }
        applicants.verifyPayment(tid, id, user.id());
        tournaments.markFirstPaymentVerified(tid); // C-62, set once
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PAYMENT_VERIFIED", "applicant", id, null, null);
        return new AlreadyRecorded(false, view(applicants.find(tid, id).orElseThrow()));
    }

    @Transactional
    public ApplicantView approve(SessionUser user, UUID tid, UUID id, ApproveRequest body) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if ("SUBMITTED".equals(a.status())) {
            throw ApiException.unprocessable("PAYMENT_NOT_VERIFIED", "Verify payment first."); // C-67, AC-REG-02
        }
        if (!"PAYMENT_VERIFIED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_PENDING", "This application isn't waiting for approval.");
        }
        Role role = parseRole(body == null ? null : body.role());
        List<Role> eligible = PoolFeasibilityChecker.eligibleRoles(a.declaredBatting(), a.declaredBowling());
        if (!eligible.contains(role)) {
            throw ApiException.unprocessable("ROLE_NOT_DECLARED", a.name() + " only declared "
                    + (a.declaredBatting() ? "batting" : "bowling") + "; approve as " + label(eligible.get(0)) + ".");
        }
        UUID priceGroupId = body == null ? null : body.priceGroupId();
        if (priceGroupId != null && priceGroups.list(tid).stream().noneMatch(g -> g.id().equals(priceGroupId))) {
            throw ApiException.notFound("PRICE_GROUP_NOT_FOUND", "Price group not found.");
        }
        Rules r = currentRules(tid);
        PoolFeasibilityChecker.Limits limits = PoolFeasibilityChecker.limitsOf(r);
        PoolFeasibilityChecker.RoleCounts counts = applicants.approvedCounts(tid);
        PoolFeasibilityChecker.Check check = PoolFeasibilityChecker.canApprove(role, counts, limits);
        if (!check.allowed()) {
            Violation v = check.violation();
            String detail = v.message();
            if (eligible.size() > 1) {
                for (Role alt : eligible) {
                    if (alt != role && PoolFeasibilityChecker.canApprove(alt, counts, limits).allowed()) {
                        detail += " Try approving as " + label(alt) + " instead.";
                        break;
                    }
                }
            }
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), detail, List.of(v), Map.of());
        }
        applicants.approve(tid, id, role.name(), priceGroupId, user.id());
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_APPROVED", "applicant", id, null,
                Map.of("role", role.name()));
        return view(applicants.find(tid, id).orElseThrow());
    }

    @Transactional
    public BulkApproveResult bulkApprove(SessionUser user, UUID tid) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        List<ApplicantRow> pending = applicants.list(tid, List.of("SUBMITTED", "PAYMENT_VERIFIED"));
        PoolFeasibilityChecker.Limits limits = PoolFeasibilityChecker.limitsOf(currentRules(tid));
        PoolFeasibilityChecker.RoleCounts counts = applicants.approvedCounts(tid);
        int verifiedCount = 0;
        int approvedCount = 0;
        int skippedCount = 0;
        for (ApplicantRow a : pending) {
            if ("SUBMITTED".equals(a.status()) && applicants.verifyPayment(tid, a.id(), user.id())) {
                tournaments.markFirstPaymentVerified(tid);
                audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PAYMENT_VERIFIED", "applicant", a.id(), null, null);
                verifiedCount++;
            }
            Role role = a.declaredBatting() && a.declaredBowling() ? Role.ALL_ROUNDER
                    : a.declaredBatting() ? Role.BATSMAN : Role.BOWLER;
            if (PoolFeasibilityChecker.canApprove(role, counts, limits).allowed()) {
                applicants.approve(tid, a.id(), role.name(), null, user.id());
                audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_APPROVED", "applicant", a.id(), null,
                        Map.of("role", role.name()));
                counts = switch (role) {
                    case BATSMAN -> new PoolFeasibilityChecker.RoleCounts(counts.batsman() + 1, counts.bowler(), counts.allRounder());
                    case BOWLER -> new PoolFeasibilityChecker.RoleCounts(counts.batsman(), counts.bowler() + 1, counts.allRounder());
                    case ALL_ROUNDER -> new PoolFeasibilityChecker.RoleCounts(counts.batsman(), counts.bowler(), counts.allRounder() + 1);
                };
                approvedCount++;
            } else {
                skippedCount++;
            }
        }
        return new BulkApproveResult(verifiedCount, approvedCount, skippedCount);
    }

    @Transactional
    public ApplicantView setPriceGroup(SessionUser user, UUID tid, UUID id, SetPriceGroupRequest body, int expectedVersion) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (t.auctionStartedAt() != null) { // BR-APP-08, BR-SET-11b
            throw ApiException.unprocessable("FIELD_LOCKED", "Locked because the auction started.");
        }
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if (!"APPROVED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_APPROVED", "Only an approved player can have a price group.");
        }
        UUID priceGroupId = body == null ? null : body.priceGroupId();
        if (priceGroupId != null && priceGroups.list(tid).stream().noneMatch(g -> g.id().equals(priceGroupId))) {
            throw ApiException.notFound("PRICE_GROUP_NOT_FOUND", "Price group not found.");
        }
        if (!applicants.setPriceGroup(tid, id, priceGroupId, expectedVersion)) {
            throw stale();
        }
        // Map.of rejects null values, and clearing the group is exactly that (priceGroupId null).
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PRICE_GROUP_ASSIGNED", "applicant", id,
                java.util.Collections.singletonMap("priceGroupId", a.priceGroupId()),
                java.util.Collections.singletonMap("priceGroupId", priceGroupId));
        return view(applicants.find(tid, id).orElseThrow());
    }

    // ================================================================== organizer: close an application

    @Transactional
    public AlreadyRecorded reject(SessionUser user, UUID tid, UUID id, String reason) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if ("REJECTED".equals(a.status())) {
            return new AlreadyRecorded(true, view(a));
        }
        if (!"SUBMITTED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_SUBMITTED",
                    "Only an application that hasn't been paid yet can be rejected.");
        }
        applicants.reject(tid, id, user.id(), blankToNull(reason));
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "APPLICANT_REJECTED", "applicant", id, null,
                java.util.Collections.singletonMap("reason", reason)); // Map.of rejects a null (optional) reason
        return new AlreadyRecorded(false, view(applicants.find(tid, id).orElseThrow()));
    }

    @Transactional
    public AlreadyRecorded release(SessionUser user, UUID tid, UUID id, RefundRequest body) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if ("RELEASED".equals(a.status())) {
            return new AlreadyRecorded(true, view(a)); // BR-FEE-03, P-36
        }
        if (!"PAYMENT_VERIFIED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_RELEASABLE",
                    "Only a paid applicant who hasn't been approved can be released.");
        }
        Rules r = currentRules(tid);
        int proposed = r.refundReleasedUnapproved() == Rules.Refund.FULL ? r.registrationFeeInr() : 0;
        closeWithRefund(user, tid, id, a, "RELEASED", "RELEASED_UNAPPROVED", proposed, body);
        return new AlreadyRecorded(false, view(applicants.find(tid, id).orElseThrow()));
    }

    @Transactional
    public AlreadyRecorded withdraw(SessionUser user, UUID tid, UUID id, RefundRequest body) {
        TournamentRow t = tournamentService.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        ApplicantRow a = applicants.findForUpdate(tid, id).orElseThrow(ApplicantService::notFound);
        if ("WITHDRAWN".equals(a.status())) {
            return new AlreadyRecorded(true, view(a)); // BR-FEE-03, P-36
        }
        if (!"APPROVED".equals(a.status())) {
            throw ApiException.unprocessable("APPLICANT_NOT_APPROVED", "Only an approved player can withdraw here.");
        }
        if (t.auctionStartedAt() != null) { // BR-WDR-02: a sold player withdraws through the auction screens (module 3)
            throw ApiException.unprocessable("WITHDRAW_AFTER_AUCTION_START",
                    "Withdrawals after the auction starts happen in the auction screens.");
        }
        Rules r = currentRules(tid);
        int proposed = r.refundBeforeAuction() == Rules.Refund.FULL ? r.registrationFeeInr() : 0;
        closeWithRefund(user, tid, id, a, "WITHDRAWN", "WITHDRAWAL_BEFORE_AUCTION", proposed, body);
        return new AlreadyRecorded(false, view(applicants.find(tid, id).orElseThrow()));
    }

    private void closeWithRefund(SessionUser user, UUID tid, UUID id, ApplicantRow a, String newStatus,
                                 String defaultReasonCode, int proposed, RefundRequest body) {
        Integer requested = body == null ? null : body.refundAmount();
        int recorded = requested != null ? requested : proposed;
        if (recorded < 0) {
            throw ApiException.unprocessable("REFUND_INVALID", "The refund amount can't be negative.");
        }
        String reasonText = body == null ? null : body.reason();
        String reasonCode = recorded == proposed ? defaultReasonCode : "ORGANIZER_OVERRIDE";
        if (recorded != proposed && (reasonText == null || reasonText.isBlank())) {
            throw ApiException.unprocessable("REASON_REQUIRED", "Give a reason for a different refund amount.");
        }
        boolean closed = "RELEASED".equals(newStatus) ? applicants.release(tid, id, user.id(), blankToNull(reasonText))
                : applicants.withdraw(tid, id, user.id(), blankToNull(reasonText));
        if (!closed) {
            return; // raced with another close; the caller already re-reads the current row
        }
        refunds.insert(Ids.newId(), tid, id, reasonCode, proposed, recorded, blankToNull(reasonText), user.id());
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "applicant_" + newStatus.toLowerCase(Locale.ROOT), "applicant", id,
                Map.of("status", a.status()), Map.of("status", newStatus, "refund", recorded));
    }

    // ================================================================== organizer: pool, replacement list, refunds

    @Transactional(readOnly = true)
    public PoolFeasibilityChecker.PoolStatus pool(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        return PoolFeasibilityChecker.status(applicants.approvedCounts(tid), PoolFeasibilityChecker.limitsOf(currentRules(tid)));
    }

    @Transactional(readOnly = true)
    public List<ReplacementCandidate> replacementList(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        PoolFeasibilityChecker.Limits limits = PoolFeasibilityChecker.limitsOf(currentRules(tid));
        PoolFeasibilityChecker.RoleCounts counts = applicants.approvedCounts(tid);
        return applicants.list(tid, List.of("PAYMENT_VERIFIED")).stream().map(a -> {
            List<Role> eligible = PoolFeasibilityChecker.eligibleRoles(a.declaredBatting(), a.declaredBowling());
            List<String> feasible = eligible.stream().filter(role -> PoolFeasibilityChecker.canApprove(role, counts, limits).allowed())
                    .map(Enum::name).toList();
            return new ReplacementCandidate(a.id(), a.name(), a.declaredBatting(), a.declaredBowling(), feasible);
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<RefundView> refunds(SessionUser user, UUID tid) {
        tournamentService.owned(user, tid);
        Map<UUID, String> names = applicants.list(tid, null).stream()
                .collect(Collectors.toMap(ApplicantRow::id, ApplicantRow::name, (x, y) -> x));
        List<RefundRow> rows = refunds.list(tid);
        List<RefundView> out = new ArrayList<>();
        for (RefundRow r : rows) {
            out.add(new RefundView(r.id(), r.applicantId(), names.getOrDefault(r.applicantId(), ""), r.reasonCode(),
                    r.proposedAmount(), r.recordedAmount(), r.reasonText(), r.recordedAt()));
        }
        return out;
    }

    // ================================================================== helpers

    private TournamentRow byToken(String token) {
        String t = token == null ? "" : token.trim();
        return tournaments.findByRegistrationToken(t).orElseThrow(ApplicantService::invalidToken);
    }

    private Rules currentRules(UUID tid) {
        return rules.find(tid).orElseThrow(TournamentService::notFound).rules();
    }

    private ApplicantView view(ApplicantRow a) {
        String photoUrl = a.photoImageId() == null ? null
                : "/api/v1/tournaments/" + a.tournamentId() + "/applicants/" + a.id() + "/photo?v="
                        + a.photoImageId().toString().substring(0, 12);
        return new ApplicantView(a.id(), a.name(), a.phone(), a.declaredBatting(), a.declaredBowling(), a.submittedBy(),
                a.status(), photoUrl, a.approvedRole(), a.priceGroupId(), a.closedReason(), a.createdAt(), a.version(),
                a.jerseySize());
    }

    static String cleanJerseySize(String raw) {
        if (raw == null || raw.isBlank()) {
            return "M";
        }
        String s = raw.trim().toUpperCase(Locale.ROOT);
        if (s.length() > 8) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "JERSEY_SIZE_INVALID",
                    "Jersey size must be at most 8 characters.",
                    List.of(Violation.of("jerseySize", "JERSEY_SIZE_INVALID", "Jersey size must be at most 8 characters.")),
                    Map.of());
        }
        return s;
    }

    static Role parseRole(String raw) {
        try {
            return Role.valueOf(raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.unprocessable("ROLE_INVALID", "Choose Batsman, Bowler or All-rounder.");
        }
    }

    static String label(Role role) {
        return switch (role) {
            case BATSMAN -> "Batsman";
            case BOWLER -> "Bowler";
            case ALL_ROUNDER -> "All-rounder";
        };
    }

    static void requireSkill(boolean declaredBatting, boolean declaredBowling) {
        if (!declaredBatting && !declaredBowling) {
            throw ApiException.unprocessable("NO_SKILL_DECLARED", "Declare batting, bowling, or both.");
        }
    }

    static String cleanName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 60) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "NAME_INVALID", "Names must be 2 to 60 characters.",
                    List.of(Violation.of("name", "NAME_INVALID", "Names must be 2 to 60 characters.")), Map.of());
        }
        return name;
    }

    static String cleanPhone(String raw) {
        String phone = raw == null ? "" : raw.replaceAll("[^0-9]", "");
        if (phone.length() < 6 || phone.length() > 15) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PHONE_INVALID", "Enter a valid phone number.",
                    List.of(Violation.of("phone", "PHONE_INVALID", "Enter a valid phone number.")), Map.of());
        }
        return phone;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String fmt(long n) {
        return java.text.NumberFormat.getIntegerInstance(Locale.ENGLISH).format(n);
    }

    static ApiException notFound() {
        return ApiException.notFound("APPLICANT_NOT_FOUND", "Application not found.");
    }

    static ApiException photoNotFound() {
        return ApiException.notFound("PHOTO_NOT_FOUND", "This applicant has no photo.");
    }

    static ApiException invalidToken() {
        return ApiException.notFound("REGISTRATION_LINK_INVALID", "This registration link isn't active.");
    }

    private static ApiException stale() {
        return new ApiException(HttpStatus.CONFLICT, "STALE_VERSION", "Someone saved changes in another tab. Reload to see them.");
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/registration/RefundRepository.java -->
### `app/src/main/java/com/bolibazz/registration/RefundRepository.java`
```java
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
```

<!-- FILE: app/src/main/java/com/bolibazz/registration/RegistrationController.java -->
### `app/src/main/java/com/bolibazz/registration/RegistrationController.java`
```java
package com.bolibazz.registration;

import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.ClientAddress;
import com.bolibazz.shared.FailureRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Public registration endpoints (LLD 07 §5). No session, no account: the registration token is the only
 * key, same pattern as the viewer code. Every submission is rate-limited per client address so one phone
 * can't flood the form.
 */
@RestController
@RequestMapping("/api/v1/register")
public class RegistrationController {

    private final ApplicantService applicants;
    private final FailureRateLimiter limiter;
    private final FailureRateLimiter lookupLimiter;

    public RegistrationController(ApplicantService applicants,
                                  @Qualifier("registrationLimiter") FailureRateLimiter limiter,
                                  @Qualifier("viewerCodeLimiter") FailureRateLimiter lookupLimiter) {
        this.applicants = applicants;
        this.limiter = limiter;
        this.lookupLimiter = lookupLimiter;
    }

    @GetMapping("/{token}")
    public ApplicantDtos.RegistrationInfo info(@PathVariable String token, HttpServletRequest request) {
        String client = ClientAddress.of(request);
        if (lookupLimiter.isBlocked(client)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many invalid registration links from this device. Wait a minute and try again.");
        }
        try {
            return applicants.registrationInfo(token);
        } catch (ApiException e) {
            if ("REGISTRATION_LINK_INVALID".equals(e.code())) {
                lookupLimiter.recordAttempt(client);
            }
            throw e;
        }
    }

    @PostMapping(value = "/{token}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApplicantDtos.RegisterResult> submit(@PathVariable String token, @RequestParam String name,
                                                               @RequestParam String phone,
                                                               @RequestParam(defaultValue = "false") boolean declaredBatting,
                                                               @RequestParam(defaultValue = "false") boolean declaredBowling,
                                                               @RequestParam(defaultValue = "SELF") String submittedBy,
                                                               @RequestParam(defaultValue = "M") String jerseySize,
                                                               @RequestParam(value = "photo", required = false) MultipartFile photo,
                                                               HttpServletRequest request) throws IOException {
        String client = ClientAddress.of(request);
        if (limiter.isBlocked(client)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "Too many submissions from this device. Wait a minute and try again.");
        }
        limiter.recordAttempt(client);
        byte[] bytes = photo == null || photo.isEmpty() ? null : photo.getBytes();
        ApplicantDtos.RegisterResult result = applicants.register(token, name, phone, declaredBatting, declaredBowling,
                submittedBy, jerseySize, bytes);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/registration/rules/PoolFeasibilityChecker.java -->
### `app/src/main/java/com/bolibazz/registration/rules/PoolFeasibilityChecker.java`
```java
package com.bolibazz.registration.rules;

import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Rules;
import java.util.Map;

/**
 * BR-APP-02, 03, 04: pool capacity and role feasibility. Pure Java, no Spring or database code, so
 * {@code ApplicantService} (approval) and the pool-banner endpoint always agree, and module 3 reuses this
 * unchanged for the full recheck at auction start and before every bid (LLD 07 Â§4).
 */
public final class PoolFeasibilityChecker {

    public enum Role {
        BATSMAN("Batsmen"), BOWLER("Bowlers"), ALL_ROUNDER("All-rounders");

        private final String plural;

        Role(String plural) {
            this.plural = plural;
        }
    }

    public record RoleCounts(int batsman, int bowler, int allRounder) {
        public static final RoleCounts ZERO = new RoleCounts(0, 0, 0);

        public int of(Role role) {
            return switch (role) {
                case BATSMAN -> batsman;
                case BOWLER -> bowler;
                case ALL_ROUNDER -> allRounder;
            };
        }

        public int total() {
            return batsman + bowler + allRounder;
        }

        public RoleCounts plus(Role role) {
            return switch (role) {
                case BATSMAN -> new RoleCounts(batsman + 1, bowler, allRounder);
                case BOWLER -> new RoleCounts(batsman, bowler + 1, allRounder);
                case ALL_ROUNDER -> new RoleCounts(batsman, bowler, allRounder + 1);
            };
        }
    }

    public record RoleLimit(int min, int max) {
    }

    public record Limits(int teamCount, int squadSize, RoleLimit bat, RoleLimit bowl, RoleLimit ar) {
        public int requiredPool() {
            return teamCount * squadSize;
        }

        public RoleLimit of(Role role) {
            return switch (role) {
                case BATSMAN -> bat;
                case BOWLER -> bowl;
                case ALL_ROUNDER -> ar;
            };
        }
    }

    public record Check(boolean allowed, Violation violation) {
        static Check ok() {
            return new Check(true, null);
        }

        private static Check blocked(String code, String message, Map<String, Object> params) {
            return new Check(false, new Violation("role", code, message, params));
        }
    }

    private PoolFeasibilityChecker() {
    }

    public static Limits limitsOf(Rules r) {
        return new Limits(r.teamCount(), r.squadSize(), new RoleLimit(r.batMin(), r.batMax()),
                new RoleLimit(r.bowlMin(), r.bowlMax()), new RoleLimit(r.arMin(), r.arMax()));
    }

    /**
     * Would approving one more player into {@code role} still leave every team's squad completable
     * (BR-APP-02: the pool itself; BR-APP-03: this role's own maximum, and every role's minimum)?
     */
    public static Check canApprove(Role role, RoleCounts current, Limits limits) {
        int pool = limits.requiredPool();
        if (current.total() >= pool) {
            return Check.blocked("POOL_FULL", "Pool is full (" + pool + " of " + pool + ").", Map.of("pool", pool));
        }
        int roleMax = limits.teamCount() * limits.of(role).max();
        if (current.of(role) + 1 > roleMax) {
            return Check.blocked("ROLE_MAXIMUM_REACHED", "Pool maximum for " + role.plural + " is " + roleMax
                    + " (" + limits.teamCount() + " × " + limits.of(role).max() + ").",
                    Map.of("role", role.name(), "max", roleMax));
        }
        RoleCounts after = current.plus(role);
        int remaining = pool - after.total();
        for (Role r : Role.values()) {
            int required = limits.teamCount() * limits.of(r).min();
            int need = required - after.of(r);
            if (need > remaining) {
                return Check.blocked("ROLE_MINIMUM_AT_RISK", "The last " + need + " place" + (need == 1 ? "" : "s")
                        + " must be " + r.plural + " (" + required + " needed, " + after.of(r) + " approved).",
                        Map.of("role", r.name(), "needed", required, "approved", after.of(r)));
            }
        }
        return Check.ok();
    }

    /** The roles a declared batting-only / bowling-only / dual-skill applicant may be approved as (BR-APP-01). */
    public static java.util.List<Role> eligibleRoles(boolean declaredBatting, boolean declaredBowling) {
        if (declaredBatting && declaredBowling) {
            return java.util.List.of(Role.BATSMAN, Role.BOWLER, Role.ALL_ROUNDER);
        }
        if (declaredBatting) {
            return java.util.List.of(Role.BATSMAN);
        }
        return java.util.List.of(Role.BOWLER);
    }

    /** Remaining places per role, for the pool banner shown on every approval screen (BR-APP-04). */
    public record RoleStatus(int approved, int min, int max) {
    }

    public record PoolStatus(int requiredPool, int approvedCount, Map<Role, RoleStatus> byRole) {
    }

    public static PoolStatus status(RoleCounts current, Limits limits) {
        Map<Role, RoleStatus> byRole = new java.util.EnumMap<>(Role.class);
        for (Role r : Role.values()) {
            byRole.put(r, new RoleStatus(current.of(r), limits.teamCount() * limits.of(r).min(),
                    limits.teamCount() * limits.of(r).max()));
        }
        return new PoolStatus(limits.requiredPool(), current.total(), byRole);
    }
}
```
