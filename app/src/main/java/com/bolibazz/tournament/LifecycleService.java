package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.identity.UserRepository;
import com.bolibazz.registration.ApplicantRepository;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.tournament.TournamentDtos.TournamentDetail;
import com.bolibazz.viewer.ViewerStreamHub;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Archive, unarchive and delete (C-64). */
@Service
public class LifecycleService {

    public record AdminTournament(UUID id, String name, UUID ownerId, String ownerUsername, String status, String stage,
                                  Instant createdAt) {
    }

    public record AdminDeleteRequest(String confirmName, String reason) {
    }

    public record AdminDeleteResult(String exportFile, String backupFile) {
    }

    private final TournamentService tournaments;
    private final TournamentRepository rows;
    private final RulesRepository rules;
    private final PriceGroupRepository groups;
    private final TeamRepository teams;
    private final ImageRepository images;
    private final ScorerRepository scorers;
    private final ApplicantRepository applicants;
    private final UserRepository users;
    private final DatabaseBackup backup;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Audit audit;
    private final ViewerStreamHub streamHub;
    private final TransactionTemplate tx;
    private final Path exportDir;

    public LifecycleService(TournamentService tournaments, TournamentRepository rows, RulesRepository rules,
                            PriceGroupRepository groups, TeamRepository teams, ImageRepository images,
                            ScorerRepository scorers, ApplicantRepository applicants, UserRepository users,
                            DatabaseBackup backup, JdbcClient jdbc, JsonMapper json, Audit audit,
                            ViewerStreamHub streamHub, TransactionTemplate tx,
                            @Value("${bolibazz.export-dir:exports}") String exportDir) {
        this.tournaments = tournaments;
        this.rows = rows;
        this.rules = rules;
        this.groups = groups;
        this.teams = teams;
        this.images = images;
        this.scorers = scorers;
        this.applicants = applicants;
        this.users = users;
        this.backup = backup;
        this.jdbc = jdbc;
        this.json = json;
        this.audit = audit;
        this.streamHub = streamHub;
        this.tx = tx;
        this.exportDir = Path.of(exportDir);
    }

    /** Archived tournaments are read-only; viewers can still look. */
    @Transactional
    public TournamentDetail setArchived(SessionUser user, UUID tid, boolean archived) {
        TournamentRow t = tournaments.ownedForUpdate(user, tid);
        String status = archived ? "ARCHIVED" : "ACTIVE";
        if (!status.equals(t.status())) {
            rows.setStatus(tid, user.id(), status);
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), archived ? "TOURNAMENT_ARCHIVED" : "TOURNAMENT_UNARCHIVED",
                    "tournament", tid, null, null);
        }
        return TournamentService.detail(tournaments.owned(user, tid));
    }

    /**
     * Organizer delete: only while no player has registered (C-64).
     */
    @Transactional
    public void deleteByOrganizer(SessionUser user, UUID tid) {
        TournamentRow t = tournaments.ownedForUpdate(user, tid);
        if (!applicants.list(tid, null).isEmpty()) {
            throw ApiException.unprocessable("TOURNAMENT_HAS_APPLICANTS",
                    "This tournament has registered players and can't be deleted. Archive it instead.");
        }
        rows.delete(tid);
        streamHub.disconnectAll(tid);
        tombstone(t, user.id(), null, null, null);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TOURNAMENT_DELETED", "tournament", tid,
                Map.of("name", t.name()), null);
    }

    @Transactional(readOnly = true)
    public List<AdminTournament> listAll(UUID ownerId) {
        Map<UUID, String> owners = users.usernamesById();
        return rows.listAll(ownerId).stream()
                .map(t -> new AdminTournament(t.id(), t.name(), t.ownerId(), owners.get(t.ownerId()), t.status(), t.stage(), t.createdAt()))
                .toList();
    }

    /**
     * Platform admin delete at any stage (C-64): export and backup first and stop if either fails; then delete
     * everything in one transaction and write a tombstone. The scorer login goes with it, so its session ends.
     */
    public AdminDeleteResult deleteByAdmin(UUID adminId, UUID tid, AdminDeleteRequest body) {
        TournamentRow t = rows.findAny(tid).orElseThrow(TournamentService::notFound);
        if (body == null || body.confirmName() == null || !body.confirmName().trim().equals(t.name())) {
            throw ApiException.unprocessable("CONFIRM_NAME_MISMATCH", "Type the tournament name exactly to confirm: " + t.name());
        }
        if (body.reason() == null || body.reason().isBlank()) {
            throw ApiException.unprocessable("REASON_REQUIRED", "Give a reason for the permanent delete.");
        }
        String exportFile = export(t);
        String backupFile;
        try {
            backupFile = backup.run();
        } catch (RuntimeException e) {
            deleteQuietly(exportFile); // nothing was deleted, so don't leave a copy of the data lying around
            throw e;
        }
        tx.executeWithoutResult(status -> {
            TournamentRow locked = rows.findAnyForUpdate(tid).orElseThrow(TournamentService::notFound);
            rows.delete(tid);
            streamHub.disconnectAll(tid);
            tombstone(locked, adminId, body.reason().trim(), exportFile, backupFile);
            audit.record(tid, Audit.Actor.ADMIN, adminId, "TOURNAMENT_DELETED_BY_ADMIN", "tournament", tid,
                    Map.of("name", locked.name(), "reason", body.reason().trim()), Map.of("exportFile", exportFile, "backupFile", backupFile));
        });
        return new AdminDeleteResult(exportFile, backupFile);
    }

    /** Everything this tournament holds today, as JSON. Never password hashes. */
    String export(TournamentRow t) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("schemaVersion", 1);
        out.put("exportedAt", Instant.now().toString());
        out.put("tournament", t);
        out.put("rules", rules.find(t.id()).map(RulesRepository.Versioned::rules).orElse(null));
        out.put("priceGroups", groups.list(t.id()));
        out.put("teams", teams.list(t.id()).stream().map(team -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("position", team.position());
            m.put("name", team.name());
            m.put("shortCode", team.shortCode());
            m.put("logoPngBase64", team.logoImageId() == null ? null
                    : images.find(t.id(), team.logoImageId()).map(i -> Base64.getEncoder().encodeToString(i.content())).orElse(null));
            return m;
        }).toList());
        out.put("scorer", scorers.find(t.id()).map(s -> Map.of("username", s.username(), "status", s.status())).orElse(null));
        out.put("auditLog", jdbc.sql("SELECT at, actor_type, action, entity, entity_id, before::text, after::text FROM audit_log"
                        + " WHERE tournament_id = :tid ORDER BY at")
                .param("tid", t.id()).query().listOfRows());
        try {
            Files.createDirectories(exportDir);
            Path file = exportDir.resolve("tournament-" + t.id() + "-" + Instant.now().toString().replace(':', '-') + ".json")
                    .toAbsolutePath();
            Files.writeString(file, json.writeValueAsString(out));
            return file.toString();
        } catch (Exception e) {
            throw ApiException.unprocessable("EXPORT_FAILED", "The export failed, so nothing was deleted. Try again or check the server.");
        }
    }

    private static void deleteQuietly(String file) {
        try {
            Files.deleteIfExists(Path.of(file));
        } catch (Exception ignored) {
            // best effort
        }
    }

    private void tombstone(TournamentRow t, UUID by, String reason, String exportFile, String backupFile) {
        jdbc.sql("""
                INSERT INTO tournament_tombstone (tournament_id, name, owner_id, deleted_by, reason, export_file, backup_file)
                VALUES (:id, :n, :o, :by, :r, :e, :b)""")
                .param("id", t.id()).param("n", t.name()).param("o", t.ownerId()).param("by", by).param("r", reason)
                .param("e", exportFile).param("b", backupFile).update();
    }
}
