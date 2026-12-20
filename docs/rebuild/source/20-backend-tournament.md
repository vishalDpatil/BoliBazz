# Backend source: package com.bolibazz.tournament

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/tournament/AdminTournamentController.java` | 36 |
| `app/src/main/java/com/bolibazz/tournament/Codes.java` | 52 |
| `app/src/main/java/com/bolibazz/tournament/DatabaseBackup.java` | 60 |
| `app/src/main/java/com/bolibazz/tournament/IdempotencyRepository.java` | 46 |
| `app/src/main/java/com/bolibazz/tournament/ImageRepository.java` | 41 |
| `app/src/main/java/com/bolibazz/tournament/LifecycleService.java` | 196 |
| `app/src/main/java/com/bolibazz/tournament/LogoImages.java` | 172 |
| `app/src/main/java/com/bolibazz/tournament/PriceGroupRepository.java` | 45 |
| `app/src/main/java/com/bolibazz/tournament/RulesRepository.java` | 135 |
| `app/src/main/java/com/bolibazz/tournament/ScorerController.java` | 39 |
| `app/src/main/java/com/bolibazz/tournament/ScorerRepository.java` | 70 |
| `app/src/main/java/com/bolibazz/tournament/ScorerService.java` | 154 |
| `app/src/main/java/com/bolibazz/tournament/SetupExtrasService.java` | 214 |
| `app/src/main/java/com/bolibazz/tournament/Snapshots.java` | 128 |
| `app/src/main/java/com/bolibazz/tournament/TeamRepository.java` | 80 |
| `app/src/main/java/com/bolibazz/tournament/TemplateController.java` | 51 |
| `app/src/main/java/com/bolibazz/tournament/TemplateRepository.java` | 66 |
| `app/src/main/java/com/bolibazz/tournament/TemplateService.java` | 107 |
| `app/src/main/java/com/bolibazz/tournament/TournamentController.java` | 221 |
| `app/src/main/java/com/bolibazz/tournament/TournamentDtos.java` | 62 |
| `app/src/main/java/com/bolibazz/tournament/TournamentRepository.java` | 178 |
| `app/src/main/java/com/bolibazz/tournament/TournamentRow.java` | 24 |
| `app/src/main/java/com/bolibazz/tournament/TournamentService.java` | 526 |
| `app/src/main/java/com/bolibazz/tournament/rules/Impact.java` | 26 |
| `app/src/main/java/com/bolibazz/tournament/rules/ImpactCalculator.java` | 116 |
| `app/src/main/java/com/bolibazz/tournament/rules/LockPolicy.java` | 89 |
| `app/src/main/java/com/bolibazz/tournament/rules/Rules.java` | 55 |
| `app/src/main/java/com/bolibazz/tournament/rules/RulesValidator.java` | 315 |

<!-- FILE: app/src/main/java/com/bolibazz/tournament/AdminTournamentController.java -->
### `app/src/main/java/com/bolibazz/tournament/AdminTournamentController.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Platform admin only (SecurityConfig): every tournament, no private data; permanent delete (C-64). */
@RestController
@RequestMapping("/api/v1/admin/tournaments")
public class AdminTournamentController {

    private final LifecycleService lifecycle;

    public AdminTournamentController(LifecycleService lifecycle) {
        this.lifecycle = lifecycle;
    }

    @GetMapping
    public List<LifecycleService.AdminTournament> list(@RequestParam(required = false) UUID ownerId) {
        return lifecycle.listAll(ownerId);
    }

    @PostMapping("/{tid}/delete")
    public LifecycleService.AdminDeleteResult delete(@AuthenticationPrincipal SessionUser admin, @PathVariable UUID tid,
                                                     @RequestBody LifecycleService.AdminDeleteRequest body) {
        return lifecycle.deleteByAdmin(admin.id(), tid, body);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/Codes.java -->
### `app/src/main/java/com/bolibazz/tournament/Codes.java`
```java
package com.bolibazz.tournament;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;

/** Viewer codes and registration tokens. Viewer codes avoid look-alike characters (no 0/O/1/I/L). */
public final class Codes {

    public static final String VIEWER_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    public static final int VIEWER_CODE_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Codes() {
    }

    public static String newViewerCode() {
        StringBuilder sb = new StringBuilder(VIEWER_CODE_LENGTH);
        for (int i = 0; i < VIEWER_CODE_LENGTH; i++) {
            sb.append(VIEWER_ALPHABET.charAt(RANDOM.nextInt(VIEWER_ALPHABET.length())));
        }
        return sb.toString();
    }

    /** 16 random bytes, URL-safe, 22 characters. */
    public static String newRegistrationToken() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Accepts what people actually type or paste: lower case, spaces and hyphens ("k7mq-x3pa").
     * Returns empty when it can't possibly be a viewer code.
     */
    public static Optional<String> normalizeViewerCode(String input) {
        if (input == null || input.length() > 40) {
            return Optional.empty();
        }
        String code = input.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (code.length() != VIEWER_CODE_LENGTH) {
            return Optional.empty();
        }
        for (int i = 0; i < code.length(); i++) {
            if (VIEWER_ALPHABET.indexOf(code.charAt(i)) < 0) {
                return Optional.empty();
            }
        }
        return Optional.of(code);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/DatabaseBackup.java -->
### `app/src/main/java/com/bolibazz/tournament/DatabaseBackup.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.shared.ApiException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Full database backup before a permanent delete (C-64). Runs the command in BOLIBAZZ_BACKUP_COMMAND, where
 * {file} is replaced by the target file, e.g. {@code pg_dump --format=custom --file={file} postgresql://...}.
 * With no command set, permanent delete is refused: nothing is deleted without a backup.
 * shortcut: the command is split on spaces (no quoting); fine for pg_dump with a URL, revisit if paths need spaces.
 */
@Component
public class DatabaseBackup {

    private final String command;
    private final Path dir;

    public DatabaseBackup(@Value("${BOLIBAZZ_BACKUP_COMMAND:}") String command,
                          @Value("${bolibazz.backup-dir:backups}") String dir) {
        this.command = command.trim();
        this.dir = Path.of(dir);
    }

    /** Returns the backup file, or throws if the backup failed. */
    public String run() {
        if (command.isEmpty()) {
            throw ApiException.unprocessable("BACKUP_NOT_CONFIGURED",
                    "Backups aren't set up on this server, so permanent delete is off. Nothing was deleted.");
        }
        try {
            Files.createDirectories(dir);
            Path file = dir.resolve("bolibazz-" + Instant.now().toString().replace(':', '-') + ".dump").toAbsolutePath();
            List<String> args = new ArrayList<>();
            for (String part : command.split("\\s+")) {
                args.add(part.replace("{file}", file.toString()));
            }
            Process p = new ProcessBuilder(args).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(10, TimeUnit.MINUTES) || p.exitValue() != 0 || !Files.exists(file)) {
                p.destroyForcibly();
                throw failed();
            }
            return file.toString();
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw failed();
        }
    }

    private static ApiException failed() {
        return ApiException.unprocessable("BACKUP_FAILED", "The backup failed, so nothing was deleted. Try again or check the server.");
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/IdempotencyRepository.java -->
### `app/src/main/java/com/bolibazz/tournament/IdempotencyRepository.java`
```java
package com.bolibazz.tournament;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Idempotency keys for create requests: a retried or double-tapped "Create" returns the first result. */
@Repository
public class IdempotencyRepository {

    public record Entry(String requestHash, UUID tournamentId) {
    }

    private final JdbcClient jdbc;

    public IdempotencyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims the key. If another request holds the same key, PostgreSQL waits for it to finish, so two parallel
     * identical requests can never both create a tournament.
     */
    public boolean claim(UUID actorId, UUID key, String requestHash) {
        return jdbc.sql("""
                INSERT INTO idempotency_key (actor_id, key, request_hash) VALUES (:a, :k, :h)
                ON CONFLICT (actor_id, key) DO NOTHING""")
                .param("a", actorId).param("k", key).param("h", requestHash).update() == 1;
    }

    public Optional<Entry> find(UUID actorId, UUID key) {
        return jdbc.sql("SELECT request_hash, tournament_id FROM idempotency_key WHERE actor_id = :a AND key = :k")
                .param("a", actorId).param("k", key)
                .query((rs, n) -> new Entry(rs.getString("request_hash"), (UUID) rs.getObject("tournament_id")))
                .optional();
    }

    public void complete(UUID actorId, UUID key, UUID tournamentId, int status) {
        jdbc.sql("""
                UPDATE idempotency_key SET tournament_id = :t, response_status = :s,
                       response_body = jsonb_build_object('tournamentId', CAST(:t AS text))
                WHERE actor_id = :a AND key = :k""")
                .param("t", tournamentId).param("s", status).param("a", actorId).param("k", key).update();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/ImageRepository.java -->
### `app/src/main/java/com/bolibazz/tournament/ImageRepository.java`
```java
package com.bolibazz.tournament;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Images stored in PostgreSQL (C-56). Every method takes the tournament ID (BR-ACC-02). */
@Repository
public class ImageRepository {

    public record Image(UUID id, String mime, int width, int height, String sha256, byte[] content) {
    }

    private final JdbcClient jdbc;

    public ImageRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tournamentId, String kind, Image img) {
        jdbc.sql("""
                INSERT INTO image (id, tournament_id, kind, content, mime, width, height, sha256)
                VALUES (:id, :tid, :kind, :content, :mime, :w, :h, :sha)""")
                .param("id", id).param("tid", tournamentId).param("kind", kind).param("content", img.content())
                .param("mime", img.mime()).param("w", img.width()).param("h", img.height()).param("sha", img.sha256())
                .update();
    }

    public Optional<Image> find(UUID tournamentId, UUID id) {
        return jdbc.sql("SELECT id, mime, width, height, sha256, content FROM image WHERE tournament_id = :tid AND id = :id")
                .param("tid", tournamentId).param("id", id)
                .query((rs, n) -> new Image((UUID) rs.getObject("id"), rs.getString("mime"), rs.getInt("width"),
                        rs.getInt("height"), rs.getString("sha256"), rs.getBytes("content")))
                .optional();
    }

    public void delete(UUID tournamentId, UUID id) {
        jdbc.sql("DELETE FROM image WHERE tournament_id = :tid AND id = :id").param("tid", tournamentId).param("id", id).update();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/LifecycleService.java -->
### `app/src/main/java/com/bolibazz/tournament/LifecycleService.java`
```java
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
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/LogoImages.java -->
### `app/src/main/java/com/bolibazz/tournament/LogoImages.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.shared.ApiException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import com.twelvemonkeys.imageio.metadata.Entry;
import com.twelvemonkeys.imageio.metadata.jpeg.JPEG;
import com.twelvemonkeys.imageio.metadata.jpeg.JPEGSegment;
import com.twelvemonkeys.imageio.metadata.jpeg.JPEGSegmentUtil;
import com.twelvemonkeys.imageio.metadata.tiff.TIFF;
import com.twelvemonkeys.imageio.metadata.tiff.TIFFReader;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Turns an uploaded logo into a clean 256 x 256 image (LLD 4.5): type checked from the bytes, not the file name;
 * centre-cropped; re-encoded, which drops all metadata (camera, location).
 * shortcut: output is PNG, not WebP (Java has no built-in WebP encoder); ~20-60 KB per logo, fine for 32 teams.
 */
public final class LogoImages {

    public static final int MAX_BYTES = 5 * 1024 * 1024;
    public static final int SIZE = 256;
    /** Refuse images whose pixel size could exhaust memory when decoded (a 5 MB PNG can be 30,000 px wide). */
    static final int MAX_SIDE = 8000;

    private LogoImages() {
    }

    public static ImageRepository.Image process(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw invalid("LOGO_EMPTY", "Choose an image file.");
        }
        if (bytes.length > MAX_BYTES) {
            throw invalid("LOGO_TOO_BIG", "The image is bigger than 5 MB. Choose a smaller one.");
        }
        if (!isJpeg(bytes) && !isPng(bytes) && !isWebp(bytes)) {
            throw invalid("LOGO_WRONG_TYPE", "Use a JPEG, PNG or WebP image.");
        }
        BufferedImage source = rotate(decode(bytes), exifOrientation(bytes));
        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        int side = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - side) / 2;
        int y = (source.getHeight() - side) / 2;
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, SIZE, SIZE, x, y, x + side, y + side, null);
        g.dispose();
        try {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(out, "png", png);
            byte[] content = png.toByteArray();
            return new ImageRepository.Image(null, "image/png", SIZE, SIZE, sha256(content), content);
        } catch (IOException e) {
            throw new IllegalStateException("PNG encoding failed", e);
        }
    }

    private static BufferedImage decode(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw invalid("LOGO_UNREADABLE", "That image couldn't be read. Try saving it again as JPEG or PNG.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w < 1 || h < 1 || w > MAX_SIDE || h > MAX_SIDE) {
                    throw invalid("LOGO_DIMENSIONS", "The image must be at most " + MAX_SIDE + " × " + MAX_SIDE + " pixels.");
                }
                ImageReadParam param = reader.getDefaultReadParam();
                int step = Math.max(1, Math.min(w, h) / (SIZE * 2)); // decode big photos at reduced size
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof ApiException api) {
                throw api;
            }
            throw invalid("LOGO_UNREADABLE", "That image couldn't be read. Try saving it again as JPEG or PNG.");
        }
    }

    /**
     * Phone cameras store the picture sideways and record "rotate me" in EXIF; re-encoding drops EXIF,
     * so apply the rotation first. shortcut: mirrored orientations (2, 4, 5, 7) are left as they are; phones don't write them.
     */
    static int exifOrientation(byte[] bytes) {
        if (!isJpeg(bytes)) {
            return 1;
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            List<JPEGSegment> exif = JPEGSegmentUtil.readSegments(in, JPEG.APP1, "Exif");
            if (exif.isEmpty()) {
                return 1;
            }
            InputStream data = exif.get(0).data();
            data.read(); // skip the 0 pad byte after "Exif"
            try (ImageInputStream exifStream = ImageIO.createImageInputStream(data)) {
                Entry e = new TIFFReader().read(exifStream).getEntryById(TIFF.TAG_ORIENTATION);
                return e == null ? 1 : ((Number) e.getValue()).intValue();
            }
        } catch (IOException | RuntimeException e) {
            return 1; // unreadable EXIF: keep the picture as stored
        }
    }

    static BufferedImage rotate(BufferedImage src, int orientation) {
        int quarterTurns = switch (orientation) {
            case 6 -> 1;
            case 3 -> 2;
            case 8 -> 3;
            default -> 0;
        };
        if (quarterTurns == 0) {
            return src;
        }
        int w = src.getWidth();
        int h = src.getHeight();
        boolean swap = quarterTurns % 2 == 1;
        BufferedImage out = new BufferedImage(swap ? h : w, swap ? w : h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.translate(out.getWidth() / 2.0, out.getHeight() / 2.0);
        g.rotate(Math.PI / 2 * quarterTurns);
        g.translate(-w / 2.0, -h / 2.0);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private static boolean isWebp(byte[] b) {
        return b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException invalid(String code, String message) {
        return ApiException.unprocessable(code, message);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/PriceGroupRepository.java -->
### `app/src/main/java/com/bolibazz/tournament/PriceGroupRepository.java`
```java
package com.bolibazz.tournament;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PriceGroupRepository {

    public record PriceGroup(UUID id, String name, int price, int version) {
    }

    private final JdbcClient jdbc;

    public PriceGroupRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<PriceGroup> list(UUID tournamentId) {
        return jdbc.sql("SELECT id, name, price, version FROM price_group WHERE tournament_id = :tid ORDER BY price DESC, lower(name)")
                .param("tid", tournamentId)
                .query((rs, n) -> new PriceGroup((UUID) rs.getObject("id"), rs.getString("name"), rs.getInt("price"),
                        rs.getInt("version")))
                .list();
    }

    public void insert(UUID id, UUID tournamentId, String name, int price) {
        jdbc.sql("INSERT INTO price_group (id, tournament_id, name, price) VALUES (:id, :tid, :n, :p)")
                .param("id", id).param("tid", tournamentId).param("n", name).param("p", price).update();
    }

    public boolean update(UUID tournamentId, UUID id, String name, int price, int expectedVersion) {
        return jdbc.sql("""
                UPDATE price_group SET name = :n, price = :p, version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("n", name).param("p", price).param("tid", tournamentId).param("id", id).param("v", expectedVersion)
                .update() == 1;
    }

    public boolean delete(UUID tournamentId, UUID id) {
        return jdbc.sql("DELETE FROM price_group WHERE tournament_id = :tid AND id = :id")
                .param("tid", tournamentId).param("id", id).update() == 1;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/RulesRepository.java -->
### `app/src/main/java/com/bolibazz/tournament/RulesRepository.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.tournament.rules.Rules;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class RulesRepository {

    public record Versioned(Rules rules, int version) {
    }

    private static final String COLS = """
            format, team_count, squad_size, playing_side, bat_min, bat_max, bowl_min, bowl_max, ar_min, ar_max,
            purse, base_price, min_increment, topup_fee_inr, topup_points, topup_max, overs_per_side,
            bowling_pattern_type, bowling_pattern, last_batter_plays_alone, solo_run_counting, free_hit, tie_policy,
            points_win, points_tie, points_no_result, points_loss, tie_breakers, round_robin, playoff_format,
            registration_fee_inr, refund_before_auction, refund_after_auction_start, refund_released_unapproved,
            photo_required, mvp_points_run, mvp_points_wicket, mvp_points_dot, outlook_threshold_pct""";

    private static final String VALUES = """
            :format, :teamCount, :squadSize, :playingSide, :batMin, :batMax, :bowlMin, :bowlMax, :arMin, :arMax,
            :purse, :basePrice, :minIncrement, :topupFeeInr, :topupPoints, :topupMax, :oversPerSide,
            :bowlingPatternType, CAST(:bowlingPattern AS int[]), :lastBatterPlaysAlone, :soloRunCounting, :freeHit,
            :tiePolicy, :pointsWin, :pointsTie, :pointsNoResult, :pointsLoss, CAST(:tieBreakers AS text[]),
            :roundRobin, :playoffFormat, :registrationFeeInr, :refundBeforeAuction, :refundAfterAuctionStart,
            :refundReleasedUnapproved, :photoRequired, :mvpPointsRun, :mvpPointsWicket, :mvpPointsDot,
            :outlookThresholdPct""";

    private final JdbcClient jdbc;

    public RulesRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID tournamentId, Rules r) {
        bind(jdbc.sql("INSERT INTO tournament_rules (tournament_id, " + COLS + ") VALUES (:tid, " + VALUES + ")"), r)
                .param("tid", tournamentId).update();
    }

    public Optional<Versioned> find(UUID tournamentId) {
        return jdbc.sql("SELECT " + COLS + ", version FROM tournament_rules WHERE tournament_id = :tid")
                .param("tid", tournamentId)
                .query((rs, n) -> new Versioned(map(rs), rs.getInt("version"))).optional();
    }

    /** Optimistic update: returns false if someone else saved first. */
    public boolean update(UUID tournamentId, Rules r, int expectedVersion) {
        return bind(jdbc.sql("UPDATE tournament_rules SET (" + COLS + ") = (" + VALUES + "), version = version + 1"
                        + " WHERE tournament_id = :tid AND version = :v"), r)
                .param("tid", tournamentId).param("v", expectedVersion).update() == 1;
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec s, Rules r) {
        return s.param("format", name(r.format()))
                .param("teamCount", r.teamCount()).param("squadSize", r.squadSize()).param("playingSide", r.playingSide())
                .param("batMin", r.batMin()).param("batMax", r.batMax())
                .param("bowlMin", r.bowlMin()).param("bowlMax", r.bowlMax())
                .param("arMin", r.arMin()).param("arMax", r.arMax())
                .param("purse", r.purse()).param("basePrice", r.basePrice()).param("minIncrement", r.minIncrement())
                .param("topupFeeInr", r.topupFeeInr()).param("topupPoints", r.topupPoints()).param("topupMax", r.topupMax())
                .param("oversPerSide", r.oversPerSide()).param("bowlingPatternType", name(r.bowlingPatternType()))
                .param("bowlingPattern", r.bowlingPatternType() == Rules.BowlingPatternType.CUSTOM
                        ? pgArray(r.bowlingPattern()) : null)
                .param("lastBatterPlaysAlone", r.lastBatterPlaysAlone())
                .param("soloRunCounting", name(r.soloRunCounting())).param("freeHit", r.freeHit())
                .param("tiePolicy", name(r.tiePolicy()))
                .param("pointsWin", r.pointsWin()).param("pointsTie", r.pointsTie())
                .param("pointsNoResult", r.pointsNoResult()).param("pointsLoss", r.pointsLoss())
                .param("tieBreakers", pgArray(r.tieBreakers()))
                .param("roundRobin", name(r.roundRobin())).param("playoffFormat", name(r.playoffFormat()))
                .param("registrationFeeInr", r.registrationFeeInr())
                .param("refundBeforeAuction", name(r.refundBeforeAuction()))
                .param("refundAfterAuctionStart", name(r.refundAfterAuctionStart()))
                .param("refundReleasedUnapproved", name(r.refundReleasedUnapproved()))
                .param("photoRequired", r.photoRequired())
                .param("mvpPointsRun", r.mvpPointsRun()).param("mvpPointsWicket", r.mvpPointsWicket())
                .param("mvpPointsDot", r.mvpPointsDot()).param("outlookThresholdPct", r.outlookThresholdPct());
    }

    private static String name(Enum<?> e) {
        return e == null ? null : e.name();
    }

    /** Values are validated ints or fixed enum-like words, so a simple literal is safe here. */
    private static String pgArray(List<?> values) {
        if (values == null) {
            return null;
        }
        return values.stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}"));
    }

    static Rules map(ResultSet rs) throws SQLException {
        return new Rules(
                Rules.Format.valueOf(rs.getString("format")),
                rs.getInt("team_count"), rs.getInt("squad_size"), rs.getInt("playing_side"),
                rs.getInt("bat_min"), rs.getInt("bat_max"), rs.getInt("bowl_min"), rs.getInt("bowl_max"),
                rs.getInt("ar_min"), rs.getInt("ar_max"),
                rs.getInt("purse"), rs.getInt("base_price"), rs.getInt("min_increment"),
                rs.getInt("topup_fee_inr"), rs.getInt("topup_points"), rs.getInt("topup_max"),
                rs.getInt("overs_per_side"), Rules.BowlingPatternType.valueOf(rs.getString("bowling_pattern_type")),
                intList(rs.getArray("bowling_pattern")),
                rs.getBoolean("last_batter_plays_alone"), Rules.SoloRunCounting.valueOf(rs.getString("solo_run_counting")),
                rs.getBoolean("free_hit"), Rules.TiePolicy.valueOf(rs.getString("tie_policy")),
                rs.getInt("points_win"), rs.getInt("points_tie"), rs.getInt("points_no_result"), rs.getInt("points_loss"),
                stringList(rs.getArray("tie_breakers")),
                Rules.RoundRobin.valueOf(rs.getString("round_robin")), Rules.PlayoffFormat.valueOf(rs.getString("playoff_format")),
                rs.getInt("registration_fee_inr"), Rules.Refund.valueOf(rs.getString("refund_before_auction")),
                Rules.Refund.valueOf(rs.getString("refund_after_auction_start")),
                Rules.Refund.valueOf(rs.getString("refund_released_unapproved")), rs.getBoolean("photo_required"),
                rs.getInt("mvp_points_run"), rs.getInt("mvp_points_wicket"), rs.getInt("mvp_points_dot"),
                rs.getInt("outlook_threshold_pct"));
    }

    private static List<Integer> intList(Array a) throws SQLException {
        if (a == null) {
            return null;
        }
        Object[] values = (Object[]) a.getArray();
        return Arrays.stream(values).map(v -> ((Number) v).intValue()).toList();
    }

    private static List<String> stringList(Array a) throws SQLException {
        Object[] values = (Object[]) a.getArray();
        return Arrays.stream(values).map(String::valueOf).toList();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/ScorerController.java -->
### `app/src/main/java/com/bolibazz/tournament/ScorerController.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.fixtures.FixtureDtos.MatchView;
import com.bolibazz.fixtures.FixtureService;
import com.bolibazz.identity.ScorerUser;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Scorer API (role SCORER only). Strictly scoped to {@link ScorerUser#tournamentId()} (BR-ACC-03). */
@RestController
@RequestMapping("/api/v1/scorer")
public class ScorerController {

    public record ScorerHome(UUID tournamentId, String tournamentName, String username, String viewerCode) {
    }

    private final ScorerService scorers;
    private final FixtureService fixtures;

    public ScorerController(ScorerService scorers, FixtureService fixtures) {
        this.scorers = scorers;
        this.fixtures = fixtures;
    }

    @GetMapping("/me")
    public ScorerHome me(@AuthenticationPrincipal ScorerUser scorer) {
        UUID tid = scorer.tournamentId();
        return new ScorerHome(tid, scorers.tournamentName(tid), scorer.username(), scorers.viewerCode(tid));
    }

    @GetMapping("/fixtures")
    public List<MatchView> fixtures(@AuthenticationPrincipal ScorerUser scorer) {
        return fixtures.listForTournament(scorer.tournamentId());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/ScorerRepository.java -->
### `app/src/main/java/com/bolibazz/tournament/ScorerRepository.java`
```java
package com.bolibazz.tournament;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The single scorer login of a tournament (BR-ACC-03, C-39). */
@Repository
public class ScorerRepository {

    public record ScorerRow(UUID id, UUID tournamentId, String username, String passwordHash, boolean mustChangePassword,
                            String status, int credentialVersion) {
    }

    private static final String COLS = "id, tournament_id, username, password_hash, must_change_password, status,"
            + " credential_version";

    private final JdbcClient jdbc;

    public ScorerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ScorerRow> find(UUID tournamentId) {
        return jdbc.sql("SELECT " + COLS + " FROM scorer_login WHERE tournament_id = :tid")
                .param("tid", tournamentId).query(ScorerRepository::map).optional();
    }

    public Optional<ScorerRow> findById(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM scorer_login WHERE id = :id").param("id", id)
                .query(ScorerRepository::map).optional();
    }

    public Optional<ScorerRow> findByUsername(String username) {
        return jdbc.sql("SELECT " + COLS + " FROM scorer_login WHERE lower(username) = lower(:u)")
                .param("u", username).query(ScorerRepository::map).optional();
    }

    public boolean usernameTaken(String username) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM scorer_login WHERE lower(username) = lower(:u))")
                .param("u", username).query(Boolean.class).single();
    }

    public void insert(UUID id, UUID tournamentId, String username, String hash) {
        jdbc.sql("INSERT INTO scorer_login (id, tournament_id, username, password_hash) VALUES (:id, :tid, :u, :h)")
                .param("id", id).param("tid", tournamentId).param("u", username).param("h", hash).update();
    }

    /** New password; bumps credential_version so the old session's next action is refused (AC-ACC-10). */
    public int setPassword(UUID id, String hash, boolean mustChange) {
        return jdbc.sql("""
                UPDATE scorer_login SET password_hash = :h, must_change_password = :m,
                       credential_version = credential_version + 1, version = version + 1
                WHERE id = :id RETURNING credential_version""")
                .param("h", hash).param("m", mustChange).param("id", id).query(Integer.class).single();
    }

    public void setStatus(UUID id, String status) {
        jdbc.sql("""
                UPDATE scorer_login SET status = :s, credential_version = credential_version + 1, version = version + 1
                WHERE id = :id""").param("s", status).param("id", id).update();
    }

    private static ScorerRow map(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new ScorerRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getString("username"),
                rs.getString("password_hash"), rs.getBoolean("must_change_password"), rs.getString("status"),
                rs.getInt("credential_version"));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/ScorerService.java -->
### `app/src/main/java/com/bolibazz/tournament/ScorerService.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.identity.PasswordCheck;
import com.bolibazz.identity.Passwords;
import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.ScorerRepository.ScorerRow;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** One scorer login per tournament, created and managed by the organizer (BR-ACC-03, BR-ACC-06, C-39). */
@Service
public class ScorerService {

    public record Credentials(String username, String temporaryPassword) {
    }

    public record ScorerSignIn(ScorerRow scorer, String tournamentName) {
    }

    private final TournamentService tournaments;
    private final TournamentRepository tournamentRows;
    private final ScorerRepository scorers;
    private final PasswordEncoder encoder;
    private final PasswordCheck passwords;
    private final Audit audit;

    public ScorerService(TournamentService tournaments, TournamentRepository tournamentRows, ScorerRepository scorers,
                         PasswordEncoder encoder, PasswordCheck passwords, Audit audit) {
        this.tournaments = tournaments;
        this.tournamentRows = tournamentRows;
        this.scorers = scorers;
        this.encoder = encoder;
        this.passwords = passwords;
        this.audit = audit;
    }

    @Transactional
    public Credentials create(SessionUser user, UUID tid, String requestedUsername) {
        TournamentRow t = tournaments.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (scorers.find(tid).isPresent()) {
            throw ApiException.unprocessable("SCORER_EXISTS", "This tournament already has a scorer login. Reset its password instead.");
        }
        String username;
        if (requestedUsername == null || requestedUsername.isBlank()) {
            username = suggest(t.name());
        } else {
            username = requestedUsername.trim().toLowerCase(Locale.ROOT);
            if (!username.matches("^[a-z0-9._-]{3,30}$")) {
                throw invalid("SCORER_USERNAME_INVALID", "Use 3 to 30 characters: lower-case letters, digits, dot, underscore or hyphen.");
            }
            if (scorers.usernameTaken(username)) {
                throw invalid("SCORER_USERNAME_TAKEN", "The username " + username + " is already taken.");
            }
        }
        String temp = Passwords.temporary();
        UUID id = Ids.newId();
        scorers.insert(id, tid, username, encoder.encode(temp));
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "SCORER_CREATED", "scorer_login", id, null,
                Map.of("username", username));
        return new Credentials(username, temp);
    }

    @Transactional
    public Credentials resetPassword(SessionUser user, UUID tid) {
        ScorerRow s = existing(user, tid);
        String temp = Passwords.temporary();
        scorers.setPassword(s.id(), encoder.encode(temp), true);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "SCORER_PASSWORD_RESET", "scorer_login", s.id(), null, null);
        return new Credentials(s.username(), temp);
    }

    @Transactional
    public void setActive(SessionUser user, UUID tid, boolean active) {
        ScorerRow s = existing(user, tid);
        scorers.setStatus(s.id(), active ? "ACTIVE" : "DISABLED");
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), active ? "SCORER_ENABLED" : "SCORER_DISABLED",
                "scorer_login", s.id(), null, null);
    }

    @Transactional(readOnly = true)
    public ScorerSignIn authenticate(String username, String password, String client) {
        String u = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        java.util.Optional<ScorerRow> found = u.isEmpty() ? java.util.Optional.empty() : scorers.findByUsername(u);
        passwords.verify("scorer:" + u + "@" + client, password, found.map(ScorerRow::passwordHash).orElse(null));
        ScorerRow s = found.orElseThrow();
        if (!"ACTIVE".equals(s.status())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED",
                    "This scorer login is disabled. Ask the organizer to turn it back on.");
        }
        return new ScorerSignIn(s, tournamentName(s.tournamentId()));
    }

    /** Returns the new credential version. */
    @Transactional
    public int changePassword(UUID scorerId, String currentPassword, String newPassword) {
        ScorerRow s = scorers.findById(scorerId).orElseThrow(() -> ApiException.notFound("NOT_FOUND", "Not found."));
        if (currentPassword == null || !encoder.matches(currentPassword, s.passwordHash())) {
            throw invalid("CURRENT_PASSWORD_WRONG", "Your current password is wrong.");
        }
        Passwords.check(newPassword, s.username()).ifPresent(v -> {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        });
        if (encoder.matches(newPassword, s.passwordHash())) {
            Violation v = Violation.of("newPassword", "PASSWORD_UNCHANGED", "Choose a password different from the current one.");
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        }
        int version = scorers.setPassword(s.id(), encoder.encode(newPassword), false);
        audit.record(s.tournamentId(), Audit.Actor.SCORER, s.id(), "PASSWORD_CHANGED", "scorer_login", s.id(), null, null);
        return version;
    }

    public String tournamentName(UUID tid) {
        return tournamentRows.findName(tid).orElse("");
    }

    public String viewerCode(UUID tid) {
        return tournamentRows.findAny(tid).map(TournamentRow::viewerCode).orElse(null);
    }

    private ScorerRow existing(SessionUser user, UUID tid) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        return scorers.find(tid).orElseThrow(() -> ApiException.notFound("SCORER_NOT_FOUND", "No scorer login yet."));
    }

    /** "Diwali Cup" -> "diwalicup-scorer", then "diwalicup-scorer2" if taken. */
    private String suggest(String tournamentName) {
        String slug = tournamentName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (slug.length() < 2) {
            slug = "bb";
        }
        String base = slug.substring(0, Math.min(slug.length(), 20)) + "-scorer";
        String candidate = base;
        for (int i = 2; scorers.usernameTaken(candidate); i++) {
            candidate = base + i;
        }
        return candidate;
    }

    private static ApiException invalid(String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message,
                List.of(Violation.of("username", code, message)), Map.of());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/SetupExtrasService.java -->
### `app/src/main/java/com/bolibazz/tournament/SetupExtrasService.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.PriceGroupRepository.PriceGroup;
import com.bolibazz.tournament.TournamentDtos.TeamView;
import com.bolibazz.tournament.rules.RulesValidator;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Price groups (BR-SET-04) and team logos (LLD 4.5). */
@Service
public class SetupExtrasService {

    public record PriceGroupRequest(String name, Integer price) {
    }

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("d MMM yyyy 'at' HH:mm", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    private final TournamentService tournaments;
    private final PriceGroupRepository groups;
    private final RulesRepository rules;
    private final TeamRepository teams;
    private final ImageRepository images;
    private final Audit audit;

    public SetupExtrasService(TournamentService tournaments, PriceGroupRepository groups, RulesRepository rules,
                              TeamRepository teams, ImageRepository images, Audit audit) {
        this.tournaments = tournaments;
        this.groups = groups;
        this.rules = rules;
        this.teams = teams;
        this.images = images;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- price groups

    @Transactional(readOnly = true)
    public List<PriceGroup> listGroups(SessionUser user, UUID tid) {
        tournaments.owned(user, tid);
        return groups.list(tid);
    }

    @Transactional
    public PriceGroup addGroup(SessionUser user, UUID tid, PriceGroupRequest body) {
        TournamentRow t = editableGroups(user, tid);
        String name = groupName(body);
        int price = groupPrice(body);
        List<PriceGroup> current = groups.list(tid);
        requireUniqueName(current, name, null);
        Map<String, Integer> after = prices(current);
        after.put(name, price);
        requireValidRules(tid, after);
        UUID id = Ids.newId();
        groups.insert(id, t.id(), name, price);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PRICE_GROUP_ADDED", "price_group", id, null,
                Map.of("name", name, "price", price));
        return find(tid, id);
    }

    @Transactional
    public PriceGroup updateGroup(SessionUser user, UUID tid, UUID groupId, PriceGroupRequest body, int expectedVersion) {
        editableGroups(user, tid);
        List<PriceGroup> current = groups.list(tid);
        PriceGroup old = current.stream().filter(g -> g.id().equals(groupId)).findFirst().orElseThrow(SetupExtrasService::groupNotFound);
        String name = groupName(body);
        int price = groupPrice(body);
        requireUniqueName(current, name, groupId);
        Map<String, Integer> after = prices(current);
        after.remove(old.name());
        after.put(name, price);
        requireValidRules(tid, after);
        if (!groups.update(tid, groupId, name, price, expectedVersion)) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION", "Someone saved changes in another tab. Reload to see them.");
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PRICE_GROUP_UPDATED", "price_group", groupId,
                Map.of("name", old.name(), "price", old.price()), Map.of("name", name, "price", price));
        return find(tid, groupId);
    }

    /** Module 2 adds: refuse while players are assigned to the group. */
    @Transactional
    public void deleteGroup(SessionUser user, UUID tid, UUID groupId) {
        editableGroups(user, tid);
        List<PriceGroup> current = groups.list(tid);
        PriceGroup old = current.stream().filter(g -> g.id().equals(groupId)).findFirst().orElseThrow(SetupExtrasService::groupNotFound);
        Map<String, Integer> after = prices(current);
        after.remove(old.name());
        requireValidRules(tid, after);
        groups.delete(tid, groupId);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "PRICE_GROUP_DELETED", "price_group", groupId,
                Map.of("name", old.name(), "price", old.price()), null);
    }

    private TournamentRow editableGroups(SessionUser user, UUID tid) {
        TournamentRow t = tournaments.ownedForUpdate(user, tid);
        TournamentService.requireNotArchived(t);
        if (t.auctionStartedAt() != null) { // C-38
            throw ApiException.unprocessable("FIELD_LOCKED",
                    "Locked because the auction started on " + WHEN.format(t.auctionStartedAt()) + ".");
        }
        return t;
    }

    /** A group change may make the purse too small for the cheapest squad (V-04). */
    private void requireValidRules(UUID tid, Map<String, Integer> prices) {
        RulesValidator.Result r = RulesValidator.validate(rules.find(tid).orElseThrow().rules(), prices);
        if (!r.valid()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "RULES_INVALID", r.violations().get(0).message(),
                    r.violations(), Map.of());
        }
    }

    private PriceGroup find(UUID tid, UUID id) {
        return groups.list(tid).stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
    }

    private static Map<String, Integer> prices(List<PriceGroup> list) {
        Map<String, Integer> m = new LinkedHashMap<>();
        list.forEach(g -> m.put(g.name(), g.price()));
        return m;
    }

    private static void requireUniqueName(List<PriceGroup> current, String name, UUID except) {
        if (current.stream().anyMatch(g -> !g.id().equals(except) && g.name().equalsIgnoreCase(name))) {
            throw groupInvalid("name", "PRICE_GROUP_NAME_TAKEN", "There's already a price group called " + name + ".");
        }
    }

    private static String groupName(PriceGroupRequest body) {
        String name = body == null || body.name() == null ? "" : body.name().trim().replaceAll("\\s+", " ");
        if (name.isEmpty() || name.length() > 30) {
            throw groupInvalid("name", "PRICE_GROUP_NAME_INVALID", "Price group names must be 1 to 30 characters.");
        }
        return name;
    }

    private static int groupPrice(PriceGroupRequest body) {
        Integer p = body == null ? null : body.price();
        if (p == null || p <= 0 || p > RulesValidator.MAX_AMOUNT) {
            throw groupInvalid("price", "MUST_BE_POSITIVE", "The price must be more than 0.");
        }
        return p;
    }

    private static ApiException groupInvalid(String field, String code, String message) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, message, List.of(Violation.of(field, code, message)), Map.of());
    }

    private static ApiException groupNotFound() {
        return ApiException.notFound("PRICE_GROUP_NOT_FOUND", "Price group not found.");
    }

    // ---------------------------------------------------------------- logos

    @Transactional
    public TeamView setLogo(SessionUser user, UUID tid, UUID teamId, byte[] upload) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        TeamRepository.TeamRow team = teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound);
        ImageRepository.Image img = LogoImages.process(upload);
        UUID imageId = Ids.newId();
        images.insert(imageId, tid, "LOGO", img);
        teams.setLogo(tid, teamId, imageId);
        if (team.logoImageId() != null) {
            images.delete(tid, team.logoImageId());
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEAM_LOGO_SET", "team", teamId, null, Map.of("sha256", img.sha256()));
        return TournamentService.teamView(teams.find(tid, teamId).orElseThrow());
    }

    @Transactional
    public TeamView removeLogo(SessionUser user, UUID tid, UUID teamId) {
        TournamentService.requireNotArchived(tournaments.ownedForUpdate(user, tid));
        TeamRepository.TeamRow team = teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound);
        if (team.logoImageId() != null) {
            teams.setLogo(tid, teamId, null);
            images.delete(tid, team.logoImageId());
            audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEAM_LOGO_REMOVED", "team", teamId, null, null);
        }
        return TournamentService.teamView(teams.find(tid, teamId).orElseThrow());
    }

    @Transactional(readOnly = true)
    public ImageRepository.Image logo(SessionUser user, UUID tid, UUID teamId) {
        tournaments.owned(user, tid);
        return logoOf(tid, teams.find(tid, teamId).orElseThrow(SetupExtrasService::teamNotFound));
    }

    public ImageRepository.Image logoOf(UUID tid, TeamRepository.TeamRow team) {
        if (team.logoImageId() == null) {
            throw ApiException.notFound("LOGO_NOT_FOUND", "This team has no logo.");
        }
        return images.find(tid, team.logoImageId()).orElseThrow(() -> ApiException.notFound("LOGO_NOT_FOUND", "This team has no logo."));
    }

    private static ApiException teamNotFound() {
        return ApiException.notFound("TEAM_NOT_FOUND", "Team not found.");
    }

}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/Snapshots.java -->
### `app/src/main/java/com/bolibazz/tournament/Snapshots.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.tournament.rules.Rules;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reusable settings (C-59, BR-SET-10): rules, price groups and optionally team names, codes and logos.
 * Never players, payments, scores or access credentials (AC-SET-03).
 */
@Component
public class Snapshots {

    public static final int TEMPLATE_SCHEMA_VERSION = 1;

    public record Logo(String mime, int width, int height, String sha256, byte[] content) {
    }

    public record TeamSpec(int position, String name, String shortCode, Logo logo) {
    }

    public record GroupSpec(String name, int price) {
    }

    /** {@code teams} is null when teams are not part of the snapshot. */
    public record Snapshot(Rules rules, List<GroupSpec> priceGroups, List<TeamSpec> teams) {

        public Map<String, Integer> groupPrices() {
            Map<String, Integer> m = new LinkedHashMap<>();
            priceGroups.forEach(g -> m.put(g.name(), g.price()));
            return m;
        }
    }

    private final RulesRepository rules;
    private final PriceGroupRepository groups;
    private final TeamRepository teams;
    private final ImageRepository images;
    private final JsonMapper json;

    public Snapshots(RulesRepository rules, PriceGroupRepository groups, TeamRepository teams, ImageRepository images,
                     JsonMapper json) {
        this.rules = rules;
        this.groups = groups;
        this.teams = teams;
        this.images = images;
        this.json = json;
    }

    public static Snapshot defaults() {
        return new Snapshot(Rules.defaults(), List.of(), null);
    }

    /** The caller must already have checked that the organizer owns this tournament. */
    public Snapshot ofTournament(UUID tid, boolean includeTeams) {
        Rules r = rules.find(tid).orElseThrow().rules();
        List<GroupSpec> g = groups.list(tid).stream().map(x -> new GroupSpec(x.name(), x.price())).toList();
        List<TeamSpec> t = null;
        if (includeTeams) {
            t = new ArrayList<>();
            for (TeamRepository.TeamRow row : teams.list(tid)) {
                Logo logo = row.logoImageId() == null ? null : images.find(tid, row.logoImageId())
                        .map(i -> new Logo(i.mime(), i.width(), i.height(), i.sha256(), i.content())).orElse(null);
                t.add(new TeamSpec(row.position(), row.name(), row.shortCode(), logo));
            }
        }
        return new Snapshot(r, g, t);
    }

    // ---- template JSON (stored in settings_template) ----

    public String rulesJson(Rules r) {
        return json.writeValueAsString(Map.of("schemaVersion", TEMPLATE_SCHEMA_VERSION, "rules", r));
    }

    public String groupsJson(List<GroupSpec> g) {
        return json.writeValueAsString(g);
    }

    public String teamsJson(List<TeamSpec> t) {
        if (t == null) {
            return null;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (TeamSpec s : t) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("position", s.position());
            m.put("name", s.name());
            m.put("shortCode", s.shortCode());
            if (s.logo() != null) {
                m.put("logo", Map.of("mime", s.logo().mime(), "width", s.logo().width(), "height", s.logo().height(),
                        "sha256", s.logo().sha256(), "base64", Base64.getEncoder().encodeToString(s.logo().content())));
            }
            out.add(m);
        }
        return json.writeValueAsString(out);
    }

    /**
     * Reads a stored template. Fields added to the rules after the template was saved come back empty
     * and are reported by the validator, so an old template can never create an invalid tournament.
     */
    public Snapshot fromTemplate(String rulesJson, String groupsJson, String teamsJson, boolean includeTeams) {
        Rules r = json.treeToValue(json.readTree(rulesJson).get("rules"), Rules.class);
        List<GroupSpec> g = new ArrayList<>();
        for (JsonNode n : json.readTree(groupsJson)) {
            g.add(new GroupSpec(n.get("name").asString(), n.get("price").asInt()));
        }
        List<TeamSpec> t = null;
        if (includeTeams && teamsJson != null) {
            t = new ArrayList<>();
            for (JsonNode n : json.readTree(teamsJson)) {
                JsonNode l = n.get("logo");
                Logo logo = l == null || l.isNull() ? null : new Logo(l.get("mime").asString(), l.get("width").asInt(),
                        l.get("height").asInt(), l.get("sha256").asString(), Base64.getDecoder().decode(l.get("base64").asString()));
                t.add(new TeamSpec(n.get("position").asInt(), n.get("name").asString(), n.get("shortCode").asString(), logo));
            }
        }
        return new Snapshot(r, g, t);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TeamRepository.java -->
### `app/src/main/java/com/bolibazz/tournament/TeamRepository.java`
```java
package com.bolibazz.tournament;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Team rows. Every method takes the tournament ID (BR-ACC-02). */
@Repository
public class TeamRepository {

    public record TeamRow(UUID id, UUID tournamentId, int position, String name, String shortCode, int version,
                          UUID logoImageId, String logoSha) {

        /** True while the team still has its automatic name, e.g. "Team 5" (W-04). */
        public boolean hasDefaultName() {
            return name.equals("Team " + position);
        }
    }

    private final JdbcClient jdbc;

    public TeamRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<TeamRow> list(UUID tournamentId) {
        return jdbc.sql("""
                        SELECT t.id, t.tournament_id, t.position, t.name, t.short_code, t.version, t.logo_image_id, i.sha256
                        FROM team t LEFT JOIN image i ON i.id = t.logo_image_id AND i.tournament_id = t.tournament_id
                        WHERE t.tournament_id = :tid ORDER BY t.position""")
                .param("tid", tournamentId)
                .query((rs, n) -> new TeamRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                        rs.getInt("position"), rs.getString("name"), rs.getString("short_code"), rs.getInt("version"),
                        (UUID) rs.getObject("logo_image_id"), rs.getString("sha256")))
                .list();
    }

    public Optional<TeamRow> find(UUID tournamentId, UUID teamId) {
        return list(tournamentId).stream().filter(t -> t.id().equals(teamId)).findFirst();
    }

    public void insert(UUID id, UUID tournamentId, int position, String name, String shortCode) {
        insert(id, tournamentId, position, name, shortCode, null);
    }

    public void insert(UUID id, UUID tournamentId, int position, String name, String shortCode, UUID logoImageId) {
        jdbc.sql("""
                INSERT INTO team (id, tournament_id, position, name, short_code, logo_image_id)
                VALUES (:id, :tid, :p, :n, :c, :logo)""")
                .param("id", id).param("tid", tournamentId).param("p", position).param("n", name).param("c", shortCode)
                .param("logo", logoImageId).update();
    }

    /** Removes the highest-numbered teams and their logos (C-60). */
    public void deleteAbove(UUID tournamentId, int position) {
        List<UUID> logos = jdbc.sql("DELETE FROM team WHERE tournament_id = :tid AND position > :p RETURNING logo_image_id")
                .param("tid", tournamentId).param("p", position).query((rs, n) -> (UUID) rs.getObject(1)).list();
        for (UUID logo : logos) {
            if (logo != null) {
                jdbc.sql("DELETE FROM image WHERE tournament_id = :tid AND id = :id")
                        .param("tid", tournamentId).param("id", logo).update();
            }
        }
    }

    public void setLogo(UUID tournamentId, UUID teamId, UUID imageId) {
        jdbc.sql("UPDATE team SET logo_image_id = :img, version = version + 1 WHERE tournament_id = :tid AND id = :id")
                .param("img", imageId).param("tid", tournamentId).param("id", teamId).update();
    }

    public boolean rename(UUID tournamentId, UUID teamId, String name, String shortCode, int expectedVersion) {
        return jdbc.sql("""
                UPDATE team SET name = :n, short_code = :c, version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("n", name).param("c", shortCode).param("tid", tournamentId).param("id", teamId)
                .param("v", expectedVersion).update() == 1;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TemplateController.java -->
### `app/src/main/java/com/bolibazz/tournament/TemplateController.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** My settings templates (LLD 4.3a). Another organizer's template is "not found". */
@RestController
@RequestMapping("/api/v1/templates")
public class TemplateController {

    public record RenameRequest(String name) {
    }

    private final TemplateService templates;

    public TemplateController(TemplateService templates) {
        this.templates = templates;
    }

    @GetMapping
    public List<TemplateService.TemplateSummary> list(@AuthenticationPrincipal SessionUser user) {
        return templates.list(user);
    }

    @GetMapping("/{id}")
    public TemplateService.TemplateSummary get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id) {
        return templates.get(user, id);
    }

    @PatchMapping("/{id}")
    public TemplateService.TemplateSummary rename(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id,
                                                  @RequestBody RenameRequest body) {
        return templates.rename(user, id, body == null ? null : body.name());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal SessionUser user, @PathVariable UUID id) {
        templates.delete(user, id);
        return ResponseEntity.noContent().build();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TemplateRepository.java -->
### `app/src/main/java/com/bolibazz/tournament/TemplateRepository.java`
```java
package com.bolibazz.tournament;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Settings templates, owned by an organizer. Every method takes the owner ID. */
@Repository
public class TemplateRepository {

    public record TemplateRow(UUID id, String name, String rules, String priceGroups, String teams, Instant updatedAt,
                              int version) {
    }

    private final JdbcClient jdbc;

    public TemplateRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID ownerId, String name, String rules, String groups, String teams) {
        jdbc.sql("""
                INSERT INTO settings_template (id, owner_id, name, rules, price_groups, teams)
                VALUES (:id, :o, :n, CAST(:r AS jsonb), CAST(:g AS jsonb), CAST(:t AS jsonb))""")
                .param("id", id).param("o", ownerId).param("n", name).param("r", rules).param("g", groups)
                .param("t", teams).update();
    }

    public List<TemplateRow> list(UUID ownerId) {
        return jdbc.sql("SELECT id, name, rules::text, price_groups::text, teams::text, updated_at, version"
                        + " FROM settings_template WHERE owner_id = :o ORDER BY lower(name)")
                .param("o", ownerId).query(TemplateRepository::map).list();
    }

    public Optional<TemplateRow> find(UUID ownerId, UUID id) {
        return jdbc.sql("SELECT id, name, rules::text, price_groups::text, teams::text, updated_at, version"
                        + " FROM settings_template WHERE owner_id = :o AND id = :id")
                .param("o", ownerId).param("id", id).query(TemplateRepository::map).optional();
    }

    public boolean nameTaken(UUID ownerId, String name, UUID excluding) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM settings_template WHERE owner_id = :o AND lower(name) = lower(:n)
                               AND (CAST(:x AS uuid) IS NULL OR id <> :x))""")
                .param("o", ownerId).param("n", name).param("x", excluding).query(Boolean.class).single();
    }

    public boolean rename(UUID ownerId, UUID id, String name) {
        return jdbc.sql("UPDATE settings_template SET name = :n, updated_at = now(), version = version + 1"
                        + " WHERE owner_id = :o AND id = :id")
                .param("n", name).param("o", ownerId).param("id", id).update() == 1;
    }

    public boolean delete(UUID ownerId, UUID id) {
        return jdbc.sql("DELETE FROM settings_template WHERE owner_id = :o AND id = :id")
                .param("o", ownerId).param("id", id).update() == 1;
    }

    private static TemplateRow map(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new TemplateRow((UUID) rs.getObject("id"), rs.getString("name"), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getTimestamp("updated_at").toInstant(), rs.getInt("version"));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TemplateService.java -->
### `app/src/main/java/com/bolibazz/tournament/TemplateService.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Rules;
import java.text.NumberFormat;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Named settings templates (C-59). Deleting a template never affects tournaments created from it. */
@Service
public class TemplateService {

    public record TemplateSummary(UUID id, String name, String summary, boolean includesTeams, Instant updatedAt) {
    }

    public record SaveRequest(String name, Boolean includeTeams) {
    }

    private final TournamentService tournaments;
    private final TemplateRepository templates;
    private final Snapshots snapshots;
    private final Audit audit;

    public TemplateService(TournamentService tournaments, TemplateRepository templates, Snapshots snapshots, Audit audit) {
        this.tournaments = tournaments;
        this.templates = templates;
        this.snapshots = snapshots;
        this.audit = audit;
    }

    @Transactional
    public TemplateSummary saveFromTournament(SessionUser user, UUID tid, SaveRequest body) {
        tournaments.owned(user, tid);
        String name = TournamentService.cleanName(body == null ? null : body.name());
        if (templates.nameTaken(user.id(), name, null)) {
            throw taken(name);
        }
        Snapshots.Snapshot s = snapshots.ofTournament(tid, body != null && Boolean.TRUE.equals(body.includeTeams()));
        UUID id = Ids.newId();
        templates.insert(id, user.id(), name, snapshots.rulesJson(s.rules()), snapshots.groupsJson(s.priceGroups()),
                snapshots.teamsJson(s.teams()));
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEMPLATE_SAVED", "settings_template", id, null,
                Map.of("name", name));
        return get(user, id);
    }

    @Transactional(readOnly = true)
    public List<TemplateSummary> list(SessionUser user) {
        return templates.list(user.id()).stream().map(this::summary).toList();
    }

    @Transactional(readOnly = true)
    public TemplateSummary get(SessionUser user, UUID id) {
        return summary(templates.find(user.id(), id).orElseThrow(TemplateService::notFound));
    }

    @Transactional
    public TemplateSummary rename(SessionUser user, UUID id, String newName) {
        templates.find(user.id(), id).orElseThrow(TemplateService::notFound);
        String name = TournamentService.cleanName(newName);
        if (templates.nameTaken(user.id(), name, id)) {
            throw taken(name);
        }
        templates.rename(user.id(), id, name);
        return get(user, id);
    }

    @Transactional
    public void delete(SessionUser user, UUID id) {
        if (!templates.delete(user.id(), id)) {
            throw notFound();
        }
        audit.record(null, Audit.Actor.ORGANIZER, user.id(), "TEMPLATE_DELETED", "settings_template", id, null, null);
    }

    static ApiException notFound() {
        return ApiException.notFound("TEMPLATE_NOT_FOUND", "Template not found.");
    }

    /** "6 × 8 · 5 overs · purse 10,000" */
    private TemplateSummary summary(TemplateRepository.TemplateRow t) {
        String text;
        try {
            Rules r = snapshots.fromTemplate(t.rules(), t.priceGroups(), null, false).rules();
            text = r.teamCount() + " × " + r.squadSize() + " · " + r.oversPerSide() + " overs · purse "
                    + NumberFormat.getIntegerInstance(Locale.ENGLISH).format(r.purse());
        } catch (RuntimeException e) {
            text = "Saved under older rules; check it when used";
        }
        return new TemplateSummary(t.id(), t.name(), text, t.teams() != null, t.updatedAt());
    }

    private static ApiException taken(String name) {
        Violation v = Violation.of("name", "NAME_TAKEN", "You already have a template called " + name + ".");
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TournamentController.java -->
### `app/src/main/java/com/bolibazz/tournament/TournamentController.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ImageResponses;
import com.bolibazz.shared.RequestHeaders;
import com.bolibazz.tournament.TournamentDtos.*;
import com.bolibazz.tournament.rules.Rules;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Organizer API for module 1 (LLD §4.3 to §4.6). Ownership is checked in the service on every call. */
@RestController
@RequestMapping("/api/v1/tournaments")
public class TournamentController {

    private final TournamentService service;
    private final SetupExtrasService extras;
    private final ScorerService scorers;
    private final TemplateService templates;
    private final LifecycleService lifecycle;

    public TournamentController(TournamentService service, SetupExtrasService extras, ScorerService scorers,
                                TemplateService templates, LifecycleService lifecycle) {
        this.service = service;
        this.extras = extras;
        this.scorers = scorers;
        this.templates = templates;
        this.lifecycle = lifecycle;
    }

    @GetMapping
    public List<TournamentSummary> list(@AuthenticationPrincipal SessionUser user,
                                        @RequestParam(required = false) String status) {
        return service.list(user, status);
    }

    @PostMapping
    public ResponseEntity<TournamentDetail> create(@AuthenticationPrincipal SessionUser user,
                                                   @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                   @RequestBody CreateTournamentRequest body) {
        TournamentDetail created = service.create(user, body, RequestHeaders.parseIdempotencyKey(idempotencyKey));
        return ResponseEntity.created(URI.create("/api/v1/tournaments/" + created.id())).body(created);
    }

    @GetMapping("/{tid}")
    public TournamentDetail get(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.get(user, tid);
    }

    @PatchMapping("/{tid}")
    public TournamentDetail rename(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                   @RequestBody RenameRequest body) {
        return service.rename(user, tid, body == null ? null : body.name());
    }

    @GetMapping("/{tid}/progress")
    public Progress progress(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.progress(user, tid);
    }

    @GetMapping("/{tid}/rules")
    public ResponseEntity<RulesView> rules(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        RulesView view = service.getRules(user, tid);
        return ResponseEntity.ok().eTag(String.valueOf(view.version())).body(view);
    }

    @PostMapping("/{tid}/rules/preview")
    public Preview preview(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @RequestBody Rules draft) {
        return service.preview(user, tid, draft);
    }

    @PutMapping("/{tid}/rules")
    public ResponseEntity<RulesView> saveRules(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                               @RequestHeader("If-Match") String ifMatch,
                                               @RequestParam(defaultValue = "false") boolean confirmTeamRemoval,
                                               @RequestBody Rules draft) {
        RulesView view = service.saveRules(user, tid, draft, RequestHeaders.parseVersion(ifMatch), confirmTeamRemoval);
        return ResponseEntity.ok().eTag(String.valueOf(view.version())).body(view);
    }

    @GetMapping("/{tid}/teams")
    public List<TeamView> teams(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.teams(user, tid);
    }

    @PatchMapping("/{tid}/teams/{teamId}")
    public TeamView updateTeam(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                               @PathVariable UUID teamId, @RequestHeader("If-Match") String ifMatch,
                               @RequestBody TeamUpdateRequest body) {
        return service.updateTeam(user, tid, teamId, body, RequestHeaders.parseVersion(ifMatch));
    }

    @GetMapping("/{tid}/access")
    public AccessView access(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.access(user, tid);
    }

    @PostMapping("/{tid}/access/viewer-code/regenerate")
    public AccessView regenerate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return service.regenerateViewerCode(user, tid);
    }

    @PostMapping("/{tid}/archive")
    public TournamentDetail archive(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return lifecycle.setArchived(user, tid, true);
    }

    @PostMapping("/{tid}/unarchive")
    public TournamentDetail unarchive(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return lifecycle.setArchived(user, tid, false);
    }

    @DeleteMapping("/{tid}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        lifecycle.deleteByOrganizer(user, tid);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{tid}/save-as-template")
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateService.TemplateSummary saveAsTemplate(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                          @RequestBody TemplateService.SaveRequest body) {
        return templates.saveFromTournament(user, tid, body);
    }

    // ---- price groups (BR-SET-04)

    @GetMapping("/{tid}/price-groups")
    public List<PriceGroupRepository.PriceGroup> priceGroups(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return extras.listGroups(user, tid);
    }

    @PostMapping("/{tid}/price-groups")
    @ResponseStatus(HttpStatus.CREATED)
    public PriceGroupRepository.PriceGroup addPriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                         @RequestBody SetupExtrasService.PriceGroupRequest body) {
        return extras.addGroup(user, tid, body);
    }

    @PatchMapping("/{tid}/price-groups/{groupId}")
    public PriceGroupRepository.PriceGroup updatePriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                            @PathVariable UUID groupId, @RequestHeader("If-Match") String ifMatch,
                                                            @RequestBody SetupExtrasService.PriceGroupRequest body) {
        return extras.updateGroup(user, tid, groupId, body, RequestHeaders.parseVersion(ifMatch));
    }

    @DeleteMapping("/{tid}/price-groups/{groupId}")
    public ResponseEntity<Void> deletePriceGroup(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                 @PathVariable UUID groupId) {
        extras.deleteGroup(user, tid, groupId);
        return ResponseEntity.noContent().build();
    }

    // ---- logos

    @PutMapping(value = "/{tid}/teams/{teamId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TeamView setLogo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId,
                            @RequestParam("file") MultipartFile file) throws IOException {
        return extras.setLogo(user, tid, teamId, file.getBytes());
    }

    @DeleteMapping("/{tid}/teams/{teamId}/logo")
    public TeamView removeLogo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId) {
        return extras.removeLogo(user, tid, teamId);
    }

    @GetMapping("/{tid}/teams/{teamId}/logo")
    public ResponseEntity<byte[]> logo(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid, @PathVariable UUID teamId) {
        return ImageResponses.privateCached(extras.logo(user, tid, teamId));
    }

    // ---- scorer login (BR-ACC-03, C-39)

    public record ScorerCreateRequest(String username) {
    }

    @PostMapping("/{tid}/access/scorer")
    @ResponseStatus(HttpStatus.CREATED)
    public ScorerService.Credentials createScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid,
                                                  @RequestBody(required = false) ScorerCreateRequest body) {
        return scorers.create(user, tid, body == null ? null : body.username());
    }

    @PostMapping("/{tid}/access/scorer/reset-password")
    public ScorerService.Credentials resetScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        return scorers.resetPassword(user, tid);
    }

    @PostMapping("/{tid}/access/scorer/disable")
    public AccessView disableScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        scorers.setActive(user, tid, false);
        return service.access(user, tid);
    }

    @PostMapping("/{tid}/access/scorer/enable")
    public AccessView enableScorer(@AuthenticationPrincipal SessionUser user, @PathVariable UUID tid) {
        scorers.setActive(user, tid, true);
        return service.access(user, tid);
    }

}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TournamentDtos.java -->
### `app/src/main/java/com/bolibazz/tournament/TournamentDtos.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Impact;
import com.bolibazz.tournament.rules.LockPolicy;
import com.bolibazz.tournament.rules.Rules;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** API records for module 1 (LLD §4). Entities never leave the service layer. */
public final class TournamentDtos {

    private TournamentDtos() {
    }

    public record Source(String type, UUID id) {
    }

    public record CreateTournamentRequest(String name, Source source, Boolean includeTeams) {
    }

    public record RenameRequest(String name) {
    }

    public record NextStep(String label, String link) {
    }

    public record TournamentSummary(UUID id, String name, String status, String stage, NextStep nextStep) {
    }

    public record TournamentDetail(UUID id, String name, String status, String stage, Instant createdAt,
                                   LockPolicy.Milestones milestones, int version) {
    }

    public record RulesView(Rules rules, int version, Map<String, LockPolicy.Lock> locks, Impact impact,
                            List<Violation> warnings) {
    }

    public record Preview(Impact impact, List<Violation> violations, List<Violation> warnings,
                          Map<String, List<Object>> changes) {
    }

    public record TeamView(UUID id, int position, String name, String shortCode, int version, String logoUrl) {
    }

    public record TeamUpdateRequest(String name, String shortCode) {
    }

    public record ScorerView(String username, String status) {
    }

    public record AccessView(String viewerCode, String registrationUrl, ScorerView scorer) {
    }

    public record ProgressItem(String key, String label, boolean done, String detail, String link) {
    }

    public record Progress(List<ProgressItem> items, NextStep nextStep) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TournamentRepository.java -->
### `app/src/main/java/com/bolibazz/tournament/TournamentRepository.java`
```java
package com.bolibazz.tournament;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Tournament rows. Every read of an organizer's tournament takes the owner ID as well (BR-ACC-02):
 * there is deliberately no "find by ID alone" method.
 */
@Repository
public class TournamentRepository {

    private static final String COLS = """
            id, owner_id, name, status, viewer_code, viewer_code_version, registration_token, auction_started_at,
            first_toss_at, first_payment_verified_at, first_official_league_result_at, first_official_result_at,
            created_at, version""";

    private final JdbcClient jdbc;

    public TournamentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID ownerId, String name, String viewerCode, String registrationToken, UUID copiedFrom) {
        jdbc.sql("""
                INSERT INTO tournament (id, owner_id, name, viewer_code, registration_token, copied_from_id)
                VALUES (:id, :owner, :name, :code, :token, :from)""")
                .param("id", id).param("owner", ownerId).param("name", name)
                .param("code", viewerCode).param("token", registrationToken).param("from", copiedFrom).update();
    }

    public Optional<TournamentRow> findOwned(UUID id, UUID ownerId) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id AND owner_id = :owner")
                .param("id", id).param("owner", ownerId).query(TournamentRepository::map).optional();
    }

    /** Same as findOwned, but locks the row for the rest of the transaction (serializes edits). */
    public Optional<TournamentRow> findOwnedForUpdate(UUID id, UUID ownerId) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id AND owner_id = :owner FOR UPDATE")
                .param("id", id).param("owner", ownerId).query(TournamentRepository::map).optional();
    }

    public List<TournamentRow> listByOwner(UUID ownerId, String status) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE owner_id = :owner AND (CAST(:status AS text) IS NULL OR status = :status)"
                        + " ORDER BY created_at DESC")
                .param("owner", ownerId).param("status", status).query(TournamentRepository::map).list();
    }

    /** Public lookup for viewers: the code is the only key. */
    public Optional<TournamentRow> findByViewerCode(String code) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE viewer_code = :code")
                .param("code", code).query(TournamentRepository::map).optional();
    }

    /** Public lookup for the registration form: the token is the only key (module 2). */
    public Optional<TournamentRow> findByRegistrationToken(String token) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE registration_token = :t")
                .param("t", token).query(TournamentRepository::map).optional();
    }

    public Optional<String> findName(UUID id) {
        return jdbc.sql("SELECT name FROM tournament WHERE id = :id").param("id", id).query(String.class).optional();
    }

    public boolean nameTaken(UUID ownerId, String name, UUID excludingId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM tournament
                               WHERE owner_id = :owner AND lower(name) = lower(:name)
                                 AND (CAST(:excluding AS uuid) IS NULL OR id <> :excluding))""")
                .param("owner", ownerId).param("name", name).param("excluding", excludingId)
                .query(Boolean.class).single();
    }

    public boolean viewerCodeExists(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM tournament WHERE viewer_code = :c)")
                .param("c", code).query(Boolean.class).single();
    }

    public boolean registrationTokenExists(String token) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM tournament WHERE registration_token = :t)")
                .param("t", token).query(Boolean.class).single();
    }

    public void updateViewerCode(UUID id, UUID ownerId, String code) {
        jdbc.sql("""
                UPDATE tournament SET viewer_code = :code, viewer_code_version = viewer_code_version + 1,
                       updated_at = now(), version = version + 1
                WHERE id = :id AND owner_id = :owner""")
                .param("code", code).param("id", id).param("owner", ownerId).update();
    }

    public void rename(UUID id, UUID ownerId, String name) {
        jdbc.sql("UPDATE tournament SET name = :name, updated_at = now(), version = version + 1 WHERE id = :id AND owner_id = :owner")
                .param("name", name).param("id", id).param("owner", ownerId).update();
    }

    /** Module 2, C-62: set once, on the very first verified payment; later calls are no-ops. */
    public void markFirstPaymentVerified(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET first_payment_verified_at = now(), version = version + 1
                WHERE id = :id AND first_payment_verified_at IS NULL""").param("id", id).update();
    }

    /** Module 3, C-38: set once, when the auction starts; locks the auction-settings fields (LockPolicy). */
    public void markAuctionStarted(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET auction_started_at = now(), version = version + 1
                WHERE id = :id AND auction_started_at IS NULL""").param("id", id).update();
    }

    /** Clears auction_started_at when an organizer stops and resets the auction before matches start. */
    public void clearAuctionStarted(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET auction_started_at = NULL, updated_at = now(), version = version + 1
                WHERE id = :id""").param("id", id).update();
    }

    /** Module 5/6, C-10/C-12/P-19: set once when the first Official league or overall result is confirmed. */
    public void markFirstOfficialLeagueResult(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET first_official_league_result_at = now(), version = version + 1
                WHERE id = :id AND first_official_league_result_at IS NULL""").param("id", id).update();
    }

    public void markFirstOfficialResult(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET first_official_result_at = now(), version = version + 1
                WHERE id = :id AND first_official_result_at IS NULL""").param("id", id).update();
    }

    public void setStatus(UUID id, UUID ownerId, String status) {
        jdbc.sql("UPDATE tournament SET status = :s, updated_at = now(), version = version + 1 WHERE id = :id AND owner_id = :owner")
                .param("s", status).param("id", id).param("owner", ownerId).update();
    }

    /** Cascades to rules, teams, images, price groups and the scorer login. */
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM tournament WHERE id = :id").param("id", id).update();
    }

    /** Platform admin only: names, owners and stage, no private data (C-64). */
    public List<TournamentRow> listAll(UUID ownerId) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE (CAST(:owner AS uuid) IS NULL OR owner_id = :owner)"
                        + " ORDER BY created_at DESC")
                .param("owner", ownerId).query(TournamentRepository::map).list();
    }

    /** Platform admin only. */
    public Optional<TournamentRow> findAny(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id")
                .param("id", id).query(TournamentRepository::map).optional();
    }

    public Optional<TournamentRow> findAnyForUpdate(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id FOR UPDATE")
                .param("id", id).query(TournamentRepository::map).optional();
    }

    static TournamentRow map(ResultSet rs, int n) throws SQLException {
        return new TournamentRow((UUID) rs.getObject("id"), (UUID) rs.getObject("owner_id"), rs.getString("name"),
                rs.getString("status"), rs.getString("viewer_code"), rs.getInt("viewer_code_version"),
                rs.getString("registration_token"), ts(rs, "auction_started_at"), ts(rs, "first_toss_at"),
                ts(rs, "first_payment_verified_at"), ts(rs, "first_official_league_result_at"),
                ts(rs, "first_official_result_at"), ts(rs, "created_at"), rs.getInt("version"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TournamentRow.java -->
### `app/src/main/java/com/bolibazz/tournament/TournamentRow.java`
```java
package com.bolibazz.tournament;

import java.time.Instant;
import java.util.UUID;

public record TournamentRow(UUID id, UUID ownerId, String name, String status, String viewerCode,
                            int viewerCodeVersion, String registrationToken, Instant auctionStartedAt,
                            Instant firstTossAt, Instant firstPaymentVerifiedAt, Instant firstOfficialLeagueResultAt,
                            Instant firstOfficialResultAt, Instant createdAt, int version) {

    public boolean archived() {
        return "ARCHIVED".equals(status);
    }

    public String stage() {
        if (firstTossAt != null) {
            return "MATCHES";
        }
        if (auctionStartedAt != null) {
            return "AUCTION";
        }
        return "SETUP";
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/TournamentService.java -->
### `app/src/main/java/com/bolibazz/tournament/TournamentService.java`
```java
package com.bolibazz.tournament;

import com.bolibazz.identity.SessionUser;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.shared.Ids;
import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.TeamRepository.TeamRow;
import com.bolibazz.tournament.TournamentDtos.*;
import com.bolibazz.tournament.rules.Impact;
import com.bolibazz.tournament.rules.ImpactCalculator;
import com.bolibazz.tournament.rules.LockPolicy;
import com.bolibazz.tournament.rules.Rules;
import com.bolibazz.tournament.rules.RulesValidator;
import com.bolibazz.viewer.ViewerStreamHub;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Organizer-side tournament operations. Every method starts by resolving the tournament through
 * {@link #owned(SessionUser, UUID)}: someone else's tournament is reported as "not found" (404), never 403,
 * so its existence isn't revealed (LLD §3.5).
 */
@Service
public class TournamentService {

    private final TournamentRepository tournaments;
    private final RulesRepository rules;
    private final TeamRepository teams;
    private final IdempotencyRepository idempotency;
    private final PriceGroupRepository groups;
    private final ImageRepository images;
    private final TemplateRepository templates;
    private final ScorerRepository scorers;
    private final Snapshots snapshots;
    private final Audit audit;
    private final ViewerStreamHub streamHub;
    private final String publicBaseUrl;

    public TournamentService(TournamentRepository tournaments, RulesRepository rules, TeamRepository teams,
                             IdempotencyRepository idempotency, PriceGroupRepository groups, ImageRepository images,
                             TemplateRepository templates, ScorerRepository scorers, Snapshots snapshots, Audit audit,
                             ViewerStreamHub streamHub,
                             @Value("${bolibazz.public-base-url:http://localhost:8080}") String publicBaseUrl) {
        this.tournaments = tournaments;
        this.rules = rules;
        this.teams = teams;
        this.idempotency = idempotency;
        this.groups = groups;
        this.images = images;
        this.templates = templates;
        this.scorers = scorers;
        this.snapshots = snapshots;
        this.audit = audit;
        this.streamHub = streamHub;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    // ---------------------------------------------------------------- tournaments

    @Transactional
    public TournamentDetail create(SessionUser user, CreateTournamentRequest body, UUID idempotencyKey) {
        String name = cleanName(body == null ? null : body.name());
        String sourceType = body == null || body.source() == null || body.source().type() == null
                ? "DEFAULTS" : body.source().type().toUpperCase(Locale.ROOT);
        UUID sourceId = body == null || body.source() == null ? null : body.source().id();
        boolean includeTeams = body != null && Boolean.TRUE.equals(body.includeTeams());
        String hash = sha256(name.toLowerCase(Locale.ROOT) + "|" + sourceType + "|" + sourceId + "|" + includeTeams);

        if (!idempotency.claim(user.id(), idempotencyKey, hash)) {
            IdempotencyRepository.Entry previous = idempotency.find(user.id(), idempotencyKey).orElseThrow();
            if (!previous.requestHash().equals(hash)) {
                throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                        "This request key was already used for a different request. Reload and try again.");
            }
            return detail(owned(user, previous.tournamentId()));
        }

        Snapshots.Snapshot source = switch (sourceType) {
            case "DEFAULTS" -> Snapshots.defaults();
            case "TOURNAMENT" -> snapshots.ofTournament(owned(user, requireSourceId(sourceId)).id(), includeTeams);
            case "TEMPLATE" -> {
                TemplateRepository.TemplateRow t = templates.find(user.id(), requireSourceId(sourceId))
                        .orElseThrow(TemplateService::notFound);
                yield snapshots.fromTemplate(t.rules(), t.priceGroups(), t.teams(), includeTeams);
            }
            default -> throw ApiException.unprocessable("SOURCE_INVALID", "Start from DEFAULTS, TOURNAMENT or TEMPLATE.");
        };
        // A template saved under older limits is checked again, so it can never create an invalid tournament.
        RulesValidator.Result check = RulesValidator.validate(source.rules(), source.groupPrices());
        if (!check.valid()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "RULES_INVALID",
                    "These settings don't fit the current rules: " + check.violations().get(0).message(),
                    check.violations(), Map.of());
        }
        if (tournaments.nameTaken(user.id(), name, null)) {
            throw nameTaken(name);
        }

        UUID id = Ids.newId();
        tournaments.insert(id, user.id(), name, uniqueViewerCode(), uniqueRegistrationToken(),
                "TOURNAMENT".equals(sourceType) ? sourceId : null);
        rules.insert(id, source.rules());
        source.priceGroups().forEach(g -> groups.insert(Ids.newId(), id, g.name(), g.price()));
        List<Snapshots.TeamSpec> teamSpecs = source.teams();
        if (teamSpecs != null && teamSpecs.size() == source.rules().teamCount()) {
            for (Snapshots.TeamSpec spec : teamSpecs) {
                UUID logoId = null;
                if (spec.logo() != null) {
                    logoId = Ids.newId();
                    Snapshots.Logo l = spec.logo();
                    images.insert(logoId, id, "LOGO", new ImageRepository.Image(logoId, l.mime(), l.width(), l.height(),
                            l.sha256(), l.content()));
                }
                teams.insert(Ids.newId(), id, spec.position(), spec.name(), spec.shortCode(), logoId);
            }
        } else {
            addTeams(id, 1, source.rules().teamCount(), List.of());
        }
        idempotency.complete(user.id(), idempotencyKey, id, 201);
        Map<String, Object> after = new java.util.LinkedHashMap<>();
        after.put("name", name);
        after.put("source", sourceType);
        after.put("sourceId", sourceId);
        after.put("includeTeams", includeTeams);
        audit.record(id, Audit.Actor.ORGANIZER, user.id(), "TOURNAMENT_CREATED", "tournament", id, null, after);
        return detail(owned(user, id));
    }

    private static UUID requireSourceId(UUID id) {
        if (id == null) {
            throw ApiException.unprocessable("SOURCE_ID_REQUIRED", "Choose the tournament or template to start from.");
        }
        return id;
    }

    @Transactional(readOnly = true)
    public List<TournamentSummary> list(SessionUser user, String status) {
        String s = status == null || status.isBlank() ? null : status.toUpperCase(Locale.ROOT);
        if (s != null && !s.equals("ACTIVE") && !s.equals("ARCHIVED")) {
            throw ApiException.unprocessable("STATUS_INVALID", "Status must be ACTIVE or ARCHIVED.");
        }
        return tournaments.listByOwner(user.id(), s).stream()
                .map(t -> new TournamentSummary(t.id(), t.name(), t.status(), t.stage(), progress(t).nextStep()))
                .toList();
    }

    @Transactional(readOnly = true)
    public TournamentDetail get(SessionUser user, UUID tid) {
        return detail(owned(user, tid));
    }

    @Transactional
    public TournamentDetail rename(SessionUser user, UUID tid, String newName) {
        TournamentRow t = ownedForUpdate(user, tid);
        requireNotArchived(t);
        String name = cleanName(newName);
        if (tournaments.nameTaken(user.id(), name, tid)) {
            throw nameTaken(name);
        }
        tournaments.rename(tid, user.id(), name);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TOURNAMENT_RENAMED", "tournament", tid,
                Map.of("name", t.name()), Map.of("name", name));
        return detail(owned(user, tid));
    }

    @Transactional(readOnly = true)
    public Progress progress(SessionUser user, UUID tid) {
        return progress(owned(user, tid));
    }

    // ---------------------------------------------------------------- rules

    @Transactional(readOnly = true)
    public RulesView getRules(SessionUser user, UUID tid) {
        TournamentRow t = owned(user, tid);
        return rulesView(t, currentRules(tid));
    }

    /** Validates a draft and returns the impact. Saves nothing (LLD §4.4). */
    @Transactional(readOnly = true)
    public Preview preview(SessionUser user, UUID tid, Rules draft) {
        TournamentRow t = owned(user, tid);
        RulesRepository.Versioned saved = currentRules(tid);
        RulesValidator.Result result = RulesValidator.validate(draft, groupPrices(tid));
        List<Violation> violations = new ArrayList<>(result.violations());
        if (result.valid()) {
            violations.addAll(LockPolicy.check(saved.rules(), draft, milestones(t)));
        }
        List<Violation> warnings = new ArrayList<>(result.warnings());
        if (draft.teamCount() != null && draft.teamCount() < saved.rules().teamCount()) {
            List<String> lost = customTeamsRemoved(tid, draft.teamCount());
            if (!lost.isEmpty()) {
                warnings.add(teamRemovalWarning(draft.teamCount(), lost));
            }
        }
        Impact before = ImpactCalculator.calculate(saved.rules());
        Impact after = ImpactCalculator.calculate(draft);
        return new Preview(after, violations, warnings, ImpactCalculator.changes(before, after));
    }

    @Transactional
    public RulesView saveRules(SessionUser user, UUID tid, Rules draft, int expectedVersion, boolean confirmTeamRemoval) {
        TournamentRow t = ownedForUpdate(user, tid);
        requireNotArchived(t);
        RulesRepository.Versioned saved = currentRules(tid);
        if (saved.version() != expectedVersion) {
            throw stale(saved.version());
        }
        RulesValidator.Result result = RulesValidator.validate(draft, groupPrices(tid));
        List<Violation> violations = new ArrayList<>(result.violations());
        if (result.valid()) {
            violations.addAll(LockPolicy.check(saved.rules(), draft, milestones(t)));
        }
        if (!violations.isEmpty()) {
            boolean onlyLocks = violations.stream().allMatch(v -> v.code().equals("FIELD_LOCKED"));
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, onlyLocks ? "FIELD_LOCKED" : "RULES_INVALID",
                    violations.get(0).message(), violations, Map.of());
        }
        int oldCount = saved.rules().teamCount();
        int newCount = draft.teamCount();
        if (newCount < oldCount && !confirmTeamRemoval) {
            List<String> lost = customTeamsRemoved(tid, newCount);
            if (!lost.isEmpty()) {
                Violation v = teamRemovalWarning(newCount, lost);
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "TEAM_REMOVAL_NEEDS_CONFIRMATION",
                        v.message(), List.of(new Violation("teamCount", "TEAM_REMOVAL_NEEDS_CONFIRMATION", v.message(),
                        Map.of("teams", lost))), Map.of());
            }
        }
        if (!rules.update(tid, draft, expectedVersion)) {
            throw stale(currentRules(tid).version());
        }
        // C-60: team rows follow the team count (only before the auction; the lock check above enforces that).
        if (newCount > oldCount) {
            addTeams(tid, oldCount + 1, newCount, teams.list(tid));
        } else if (newCount < oldCount) {
            teams.deleteAbove(tid, newCount);
        }
        RulesRepository.Versioned after = currentRules(tid);
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "RULES_UPDATED", "tournament_rules", tid,
                saved.rules(), after.rules());
        return rulesView(t, after);
    }

    // ---------------------------------------------------------------- teams

    @Transactional(readOnly = true)
    public List<TeamView> teams(SessionUser user, UUID tid) {
        owned(user, tid);
        return teams.list(tid).stream().map(TournamentService::teamView).toList();
    }

    @Transactional
    public TeamView updateTeam(SessionUser user, UUID tid, UUID teamId, TeamUpdateRequest body, int expectedVersion) {
        TournamentRow t = ownedForUpdate(user, tid);
        requireNotArchived(t);
        List<TeamRow> all = teams.list(tid);
        TeamRow team = all.stream().filter(x -> x.id().equals(teamId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("TEAM_NOT_FOUND", "Team not found."));
        if (team.version() != expectedVersion) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION",
                    "Someone saved changes in another tab. Reload to see them.", List.of(),
                    Map.of("current", teamView(team)));
        }
        String name = body == null || body.name() == null ? "" : body.name().trim().replaceAll("\\s+", " ");
        String code = body == null || body.shortCode() == null ? "" : body.shortCode().trim().toUpperCase(Locale.ROOT);
        List<Violation> v = new ArrayList<>();
        if (name.isEmpty() || name.length() > 30) {
            v.add(Violation.of("name", "TEAM_NAME_INVALID", "Team names must be 1 to 30 characters."));
        }
        if (!code.matches("^[A-Z]{2,4}$")) {
            v.add(Violation.of("shortCode", "SHORT_CODE_INVALID", "Short codes are 2 to 4 capital letters, like KNG."));
        }
        for (TeamRow other : all) {
            if (other.id().equals(teamId)) {
                continue;
            }
            if (other.name().equalsIgnoreCase(name)) {
                v.add(Violation.of("name", "TEAM_NAME_TAKEN", name + " is already used by team " + other.position() + "."));
            }
            if (other.shortCode().equals(code)) {
                v.add(Violation.of("shortCode", "SHORT_CODE_TAKEN", code + " is already used by team " + other.position() + "."));
            }
        }
        if (!v.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "TEAM_INVALID", v.get(0).message(), v, Map.of());
        }
        if (!teams.rename(tid, teamId, name, code, expectedVersion)) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION", "Someone saved changes in another tab. Reload to see them.");
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEAM_UPDATED", "team", teamId,
                Map.of("name", team.name(), "shortCode", team.shortCode()), Map.of("name", name, "shortCode", code));
        return teamView(teams.find(tid, teamId).orElseThrow());
    }

    // ---------------------------------------------------------------- access

    @Transactional(readOnly = true)
    public AccessView access(SessionUser user, UUID tid) {
        return accessView(owned(user, tid));
    }

    /** AC-ACC-05: the old code stops working immediately. */
    @Transactional
    public AccessView regenerateViewerCode(SessionUser user, UUID tid) {
        TournamentRow t = ownedForUpdate(user, tid);
        requireNotArchived(t);
        String code = uniqueViewerCode();
        tournaments.updateViewerCode(tid, user.id(), code);
        streamHub.disconnectAll(tid);
        // The codes themselves are not written to the audit log; the version number is enough to trace it.
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "VIEWER_CODE_REGENERATED", "tournament", tid,
                Map.of("viewerCodeVersion", t.viewerCodeVersion()), Map.of("viewerCodeVersion", t.viewerCodeVersion() + 1));
        return accessView(owned(user, tid));
    }

    // ---------------------------------------------------------------- helpers

    // Public: module 2 (and later modules) resolve ownership through these same checks, so someone else's
    // tournament is always reported as "not found", never 403, from any module (LLD §3.5).
    public TournamentRow owned(SessionUser user, UUID tid) {
        return tournaments.findOwned(tid, user.id()).orElseThrow(TournamentService::notFound);
    }

    public TournamentRow ownedForUpdate(SessionUser user, UUID tid) {
        return tournaments.findOwnedForUpdate(tid, user.id()).orElseThrow(TournamentService::notFound);
    }

    public static ApiException notFound() {
        return ApiException.notFound("TOURNAMENT_NOT_FOUND", "Tournament not found.");
    }

    private RulesRepository.Versioned currentRules(UUID tid) {
        return rules.find(tid).orElseThrow(TournamentService::notFound);
    }

    private RulesView rulesView(TournamentRow t, RulesRepository.Versioned saved) {
        List<Violation> warnings = new ArrayList<>(RulesValidator.validate(saved.rules(), groupPrices(t.id())).warnings());
        List<TeamRow> rows = teams.list(t.id());
        List<String> defaults = rows.stream().filter(TeamRow::hasDefaultName).map(TeamRow::name).toList();
        if (!defaults.isEmpty()) {
            warnings.add(Violation.of("teams", "DEFAULT_TEAM_NAMES", defaultNamesMessage(defaults)));
        }
        return new RulesView(saved.rules(), saved.version(), LockPolicy.locks(milestones(t)),
                ImpactCalculator.calculate(saved.rules()), warnings);
    }

    private Progress progress(TournamentRow t) {
        String base = "/t/" + t.id();
        List<TeamRow> rows = teams.list(t.id());
        List<String> defaults = rows.stream().filter(TeamRow::hasDefaultName).map(TeamRow::name).toList();
        boolean settingsValid = rules.find(t.id()).map(r -> RulesValidator.validate(r.rules(), groupPrices(t.id())).valid()).orElse(false);
        List<ProgressItem> items = List.of(
                new ProgressItem("settings", "Settings complete and valid", settingsValid,
                        settingsValid ? null : "Fix the settings errors", base + "/setup"),
                new ProgressItem("teams", "Teams named", defaults.isEmpty(),
                        defaults.isEmpty() ? null : defaultNamesMessage(defaults), base + "/teams"),
                new ProgressItem("logos", "Team logos (optional)", true,
                        rows.stream().filter(r -> r.logoImageId() != null).count() + " of " + rows.size() + " added",
                        base + "/teams"),
                new ProgressItem("scorer", "Scorer login created", scorers.find(t.id())
                        .map(sc -> "ACTIVE".equals(sc.status())).orElse(false),
                        scorers.find(t.id()).isPresent() ? null : "Create one before match day", base + "/access"),
                new ProgressItem("access", "Viewer code and registration link ready", true, null, base + "/access"));
        NextStep next = items.stream().filter(i -> !i.done()).findFirst()
                .map(i -> new NextStep(switch (i.key()) {
                    case "teams" -> "Name your teams (" + defaultCount(defaults) + ")";
                    case "scorer" -> "Create the scorer login";
                    default -> i.label();
                }, i.link()))
                .orElse(new NextStep("Share the viewer code. Registrations open in module 2.", base + "/access"));
        return new Progress(items, next);
    }

    private static String defaultCount(List<String> defaults) {
        return defaults.size() + " still called " + joinNames(defaults);
    }

    private static String defaultNamesMessage(List<String> defaults) {
        return defaults.size() == 1 ? "1 team still has its default name: " + defaults.get(0) + "."
                : defaults.size() + " teams still have default names: " + joinNames(defaults) + ".";
    }

    private static String joinNames(List<String> names) {
        if (names.size() == 1) {
            return names.get(0);
        }
        if (names.size() > 4) {
            return String.join(", ", names.subList(0, 3)) + " and " + (names.size() - 3) + " more";
        }
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }

    Map<String, Integer> groupPrices(UUID tid) {
        Map<String, Integer> m = new java.util.LinkedHashMap<>();
        groups.list(tid).forEach(g -> m.put(g.name(), g.price()));
        return m;
    }

    private List<String> customTeamsRemoved(UUID tid, int newCount) {
        return teams.list(tid).stream().filter(t -> t.position() > newCount && (!t.hasDefaultName() || t.logoImageId() != null))
                .map(t -> t.logoImageId() == null ? t.name() : t.name() + " (with its logo)").toList();
    }

    private static Violation teamRemovalWarning(int newCount, List<String> lost) {
        return new Violation("teamCount", "TEAM_REMOVAL_NEEDS_CONFIRMATION", "Lowering to " + newCount
                + " teams removes " + joinNames(lost) + ". Confirm to continue.", Map.of("teams", lost));
    }

    private void addTeams(UUID tid, int from, int to, List<TeamRow> existing) {
        Set<String> names = existing.stream().map(t -> t.name().toLowerCase(Locale.ROOT)).collect(Collectors.toCollection(HashSet::new));
        Set<String> codes = existing.stream().map(TeamRow::shortCode).collect(Collectors.toCollection(HashSet::new));
        for (int p = from; p <= to; p++) {
            String name = "Team " + p;
            for (int n = 2; names.contains(name.toLowerCase(Locale.ROOT)); n++) {
                name = "Team " + p + " (" + n + ")";
            }
            String code = "T" + letters(p);
            for (int k = p + 32; codes.contains(code); k += 32) {
                code = "T" + letters(k);
            }
            names.add(name.toLowerCase(Locale.ROOT));
            codes.add(code);
            teams.insert(Ids.newId(), tid, p, name, code);
        }
    }

    /** 1 -> A, 26 -> Z, 27 -> AA (bijective base 26). */
    static String letters(int n) {
        StringBuilder sb = new StringBuilder();
        while (n > 0) {
            n--;
            sb.insert(0, (char) ('A' + n % 26));
            n /= 26;
        }
        return sb.toString();
    }

    private String uniqueViewerCode() {
        for (int i = 0; i < 20; i++) {
            String code = Codes.newViewerCode();
            if (!tournaments.viewerCodeExists(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique viewer code");
    }

    private String uniqueRegistrationToken() {
        for (int i = 0; i < 20; i++) {
            String token = Codes.newRegistrationToken();
            if (!tournaments.registrationTokenExists(token)) {
                return token;
            }
        }
        throw new IllegalStateException("Could not generate a unique registration token");
    }

    AccessView accessView(TournamentRow t) {
        ScorerView scorer = scorers.find(t.id()).map(sc -> new ScorerView(sc.username(), sc.status())).orElse(null);
        return new AccessView(t.viewerCode(), publicBaseUrl + "/r/" + t.registrationToken(), scorer);
    }

    static TournamentDetail detail(TournamentRow t) {
        return new TournamentDetail(t.id(), t.name(), t.status(), t.stage(), t.createdAt(), milestones(t), t.version());
    }

    static LockPolicy.Milestones milestones(TournamentRow t) {
        return new LockPolicy.Milestones(t.auctionStartedAt(), t.firstTossAt(), t.firstPaymentVerifiedAt(),
                t.firstOfficialLeagueResultAt(), t.firstOfficialResultAt());
    }

    static TeamView teamView(TeamRow t) {
        return new TeamView(t.id(), t.position(), t.name(), t.shortCode(), t.version(),
                t.logoSha() == null ? null : "/api/v1/tournaments/" + t.tournamentId() + "/teams/" + t.id() + "/logo?v=" + t.logoSha().substring(0, 12));
    }

    public static void requireNotArchived(TournamentRow t) {
        if (t.archived()) {
            throw ApiException.unprocessable("TOURNAMENT_ARCHIVED", "This tournament is archived and read-only.");
        }
    }

    private static ApiException stale(int currentVersion) {
        return new ApiException(HttpStatus.CONFLICT, "STALE_VERSION",
                "Someone saved changes in another tab. Reload to see them.", List.of(),
                Map.of("currentVersion", currentVersion));
    }

    static ApiException nameTaken(String name) {
        Violation v = Violation.of("name", "NAME_TAKEN", "You already have a tournament called " + name + ".");
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
    }

    static String cleanName(String raw) {
        String name = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (name.length() < 3 || name.length() > 60) {
            Violation v = Violation.of("name", "NAME_INVALID", "Tournament names must be 3 to 60 characters.");
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, v.code(), v.message(), List.of(v), Map.of());
        }
        return name;
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/rules/Impact.java -->
### `app/src/main/java/com/bolibazz/tournament/rules/Impact.java`
```java
package com.bolibazz.tournament.rules;

/**
 * Derived numbers shown in the Impact panel (LLD §5.3). Fields are null when the inputs they need are missing,
 * or when they don't apply to the format (for example league matches in a knockout-only tournament).
 */
public record Impact(
        Integer requiredPool,
        RolePool rolePool,
        Integer leagueMatches,
        Integer leagueRounds,
        Integer playoffMatches,
        Integer knockoutMatches,
        Integer knockoutRounds,
        Integer totalMatches,
        Long auctionPoints,
        Long minimumSpend,
        Long maxTopupPointsPerTeam,
        Integer bowlersNeeded) {

    public record Range(int min, int max) {
    }

    public record RolePool(Range batsman, Range bowler, Range allRounder) {
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/rules/ImpactCalculator.java -->
### `app/src/main/java/com/bolibazz/tournament/rules/ImpactCalculator.java`
```java
package com.bolibazz.tournament.rules;

import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.Format;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Pure calculation of the impact numbers (LLD §5.3). Shared by preview and save, so both always agree. */
public final class ImpactCalculator {

    private ImpactCalculator() {
    }

    public static Impact calculate(Rules r) {
        Integer teams = r.teamCount();
        Integer squad = r.squadSize();
        Integer pool = (teams != null && squad != null) ? teams * squad : null;

        Impact.RolePool rolePool = null;
        if (teams != null && allPresent(r.batMin(), r.batMax(), r.bowlMin(), r.bowlMax(), r.arMin(), r.arMax())) {
            rolePool = new Impact.RolePool(
                    new Impact.Range(teams * r.batMin(), teams * r.batMax()),
                    new Impact.Range(teams * r.bowlMin(), teams * r.bowlMax()),
                    new Impact.Range(teams * r.arMin(), teams * r.arMax()));
        }

        Integer leagueMatches = null;
        Integer leagueRounds = null;
        Integer playoffMatches = null;
        Integer knockoutMatches = null;
        Integer knockoutRounds = null;
        Integer total = null;
        if (teams != null && r.format() != null) {
            if (r.format() == Format.KNOCKOUT) {
                knockoutMatches = teams - 1;
                knockoutRounds = knockoutRounds(teams);
                total = knockoutMatches;
            } else {
                boolean dbl = r.roundRobin() == Rules.RoundRobin.DOUBLE;
                int single = teams * (teams - 1) / 2;
                int singleRounds = teams % 2 == 0 ? teams - 1 : teams; // odd count: one bye per round
                leagueMatches = dbl ? single * 2 : single;
                leagueRounds = dbl ? singleRounds * 2 : singleRounds;
                total = leagueMatches;
                if (r.format() == Format.LEAGUE_PLAYOFFS && r.playoffFormat() != null) {
                    playoffMatches = switch (r.playoffFormat()) {
                        case TOP4 -> 3;
                        case IPL -> 4;
                        case TOP2 -> 1;
                    };
                    total = leagueMatches + playoffMatches;
                }
            }
        }

        Long auctionPoints = (teams != null && r.purse() != null) ? (long) teams * r.purse() : null;
        Long minimumSpend = (pool != null && r.basePrice() != null) ? (long) pool * r.basePrice() : null;
        Long topupPerTeam = (r.topupMax() != null && r.topupPoints() != null) ? (long) r.topupMax() * r.topupPoints() : null;

        return new Impact(pool, rolePool, leagueMatches, leagueRounds, playoffMatches, knockoutMatches, knockoutRounds,
                total, auctionPoints, minimumSpend, topupPerTeam, bowlersNeeded(r));
    }

    /** Bowlers needed per innings: one per over (fresh bowler every over) or one per pattern entry. */
    public static Integer bowlersNeeded(Rules r) {
        if (r.bowlingPatternType() == BowlingPatternType.CUSTOM) {
            return r.bowlingPattern() == null ? null : r.bowlingPattern().size();
        }
        return r.bowlingPatternType() == BowlingPatternType.FRESH_EVERY_OVER ? r.oversPerSide() : null;
    }

    /** Rounds by halving; an odd count gives one bye in that round. 6 teams: 6 -> 3 -> 2 -> 1 = 3 rounds. */
    static int knockoutRounds(int teams) {
        int rounds = 0;
        int remaining = teams;
        while (remaining > 1) {
            remaining = (remaining + 1) / 2;
            rounds++;
        }
        return rounds;
    }

    /** Values that differ between the saved and the draft settings, e.g. requiredPool: [48, 64]. */
    public static Map<String, List<Object>> changes(Impact saved, Impact draft) {
        Map<String, List<Object>> out = new LinkedHashMap<>();
        diff(out, "requiredPool", saved.requiredPool(), draft.requiredPool());
        diff(out, "leagueMatches", saved.leagueMatches(), draft.leagueMatches());
        diff(out, "leagueRounds", saved.leagueRounds(), draft.leagueRounds());
        diff(out, "playoffMatches", saved.playoffMatches(), draft.playoffMatches());
        diff(out, "knockoutMatches", saved.knockoutMatches(), draft.knockoutMatches());
        diff(out, "knockoutRounds", saved.knockoutRounds(), draft.knockoutRounds());
        diff(out, "totalMatches", saved.totalMatches(), draft.totalMatches());
        diff(out, "auctionPoints", saved.auctionPoints(), draft.auctionPoints());
        diff(out, "minimumSpend", saved.minimumSpend(), draft.minimumSpend());
        diff(out, "maxTopupPointsPerTeam", saved.maxTopupPointsPerTeam(), draft.maxTopupPointsPerTeam());
        diff(out, "bowlersNeeded", saved.bowlersNeeded(), draft.bowlersNeeded());
        return out;
    }

    private static void diff(Map<String, List<Object>> out, String key, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            out.put(key, java.util.Arrays.asList(before, after));
        }
    }

    private static boolean allPresent(Object... values) {
        for (Object v : values) {
            if (v == null) {
                return false;
            }
        }
        return true;
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/rules/LockPolicy.java -->
### `app/src/main/java/com/bolibazz/tournament/rules/LockPolicy.java`
```java
package com.bolibazz.tournament.rules;

import com.bolibazz.shared.Violation;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Lock matrix (LLD §6, BR-SET-11c). Milestone timestamps are set once by later modules and never cleared. */
public final class LockPolicy {

    public record Milestones(Instant auctionStartedAt, Instant firstTossAt, Instant firstPaymentVerifiedAt,
                             Instant firstOfficialLeagueResultAt, Instant firstOfficialResultAt) {
    }

    public record Lock(boolean locked, String reason) {
    }

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("d MMM yyyy 'at' HH:mm", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    static final Set<String> AUCTION_FIELDS = Set.of("format", "teamCount", "roundRobin", "playoffFormat",
            "squadSize", "batMin", "batMax", "bowlMin", "bowlMax", "arMin", "arMax", "purse", "basePrice",
            "minIncrement", "topupFeeInr", "topupPoints", "topupMax");
    static final Set<String> LEAGUE_RESULT_FIELDS = Set.of("pointsWin", "pointsTie", "pointsNoResult", "pointsLoss",
            "tieBreakers");
    static final Set<String> OFFICIAL_RESULT_FIELDS = Set.of("mvpPointsRun", "mvpPointsWicket", "mvpPointsDot");
    static final Set<String> TOSS_FIELDS = Set.of("playingSide", "oversPerSide", "bowlingPatternType",
            "bowlingPattern", "lastBatterPlaysAlone", "soloRunCounting", "freeHit", "tiePolicy");
    static final Set<String> PAYMENT_FIELDS = Set.of("registrationFeeInr");

    private LockPolicy() {
    }

    /** Locked fields with the reason shown next to them. */
    public static Map<String, Lock> locks(Milestones m) {
        Map<String, Lock> out = new LinkedHashMap<>();
        add(out, AUCTION_FIELDS, m.auctionStartedAt(), "the auction started");
        add(out, LEAGUE_RESULT_FIELDS, m.firstOfficialLeagueResultAt(), "the first league result became Official");
        add(out, OFFICIAL_RESULT_FIELDS, m.firstOfficialResultAt(), "the first result became Official");
        add(out, TOSS_FIELDS, m.firstTossAt(), "the first toss was recorded");
        add(out, PAYMENT_FIELDS, m.firstPaymentVerifiedAt(), "the first payment was verified");
        return out;
    }

    /** V-10: a locked field may not change. */
    public static List<Violation> check(Rules saved, Rules draft, Milestones m) {
        Map<String, Lock> locks = locks(m);
        List<Violation> out = new ArrayList<>();
        if (locks.isEmpty()) {
            return out;
        }
        Map<String, Object> before = values(saved);
        Map<String, Object> after = values(draft);
        for (Map.Entry<String, Lock> e : locks.entrySet()) {
            if (!Objects.equals(before.get(e.getKey()), after.get(e.getKey()))) {
                out.add(Violation.of(e.getKey(), "FIELD_LOCKED", e.getValue().reason()));
            }
        }
        return out;
    }

    public static Map<String, Object> values(Rules r) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (RecordComponent c : Rules.class.getRecordComponents()) {
            try {
                out.put(c.getName(), c.getAccessor().invoke(r));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        return out;
    }

    private static void add(Map<String, Lock> out, Set<String> fields, Instant at, String event) {
        if (at == null) {
            return;
        }
        String reason = "Locked because " + event + " on " + WHEN.format(at) + ".";
        fields.stream().sorted().forEach(f -> out.put(f, new Lock(true, reason)));
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/rules/Rules.java -->
### `app/src/main/java/com/bolibazz/tournament/rules/Rules.java`
```java
package com.bolibazz.tournament.rules;

import java.util.List;

/**
 * All tournament settings (BR-SET-01 to 08, LLD §3.3). Boxed types so a missing value is reported as a
 * violation instead of silently becoming 0. Plain Java: no Spring or database code.
 */
public record Rules(
        Format format,
        Integer teamCount, Integer squadSize, Integer playingSide,
        Integer batMin, Integer batMax, Integer bowlMin, Integer bowlMax, Integer arMin, Integer arMax,
        Integer purse, Integer basePrice, Integer minIncrement,
        Integer topupFeeInr, Integer topupPoints, Integer topupMax,
        Integer oversPerSide, BowlingPatternType bowlingPatternType, List<Integer> bowlingPattern,
        Boolean lastBatterPlaysAlone, SoloRunCounting soloRunCounting, Boolean freeHit, TiePolicy tiePolicy,
        Integer pointsWin, Integer pointsTie, Integer pointsNoResult, Integer pointsLoss,
        List<String> tieBreakers, RoundRobin roundRobin, PlayoffFormat playoffFormat,
        Integer registrationFeeInr, Refund refundBeforeAuction, Refund refundAfterAuctionStart,
        Refund refundReleasedUnapproved, Boolean photoRequired,
        Integer mvpPointsRun, Integer mvpPointsWicket, Integer mvpPointsDot, Integer outlookThresholdPct) {

    public enum Format { LEAGUE, KNOCKOUT, LEAGUE_PLAYOFFS }

    public enum BowlingPatternType { FRESH_EVERY_OVER, CUSTOM }

    public enum SoloRunCounting { ALL, PAIRS_ONLY }

    public enum TiePolicy { LEAGUE_POINT_KNOCKOUT_SUPER_OVER, SUPER_OVER_ALWAYS }

    public enum RoundRobin { SINGLE, DOUBLE }

    public enum PlayoffFormat { TOP4, IPL, TOP2 }

    public enum Refund { FULL, NONE }

    public static final List<String> DEFAULT_TIE_BREAKERS = List.of("POINTS", "WINS", "NRR", "HEAD_TO_HEAD", "DRAW");

    /** Defaults for a new tournament: the acceptance-criteria example (6 x 8, purse 10,000, base 500, 5 overs). */
    public static Rules defaults() {
        return new Rules(Format.LEAGUE_PLAYOFFS, 6, 8, 8, 2, 4, 2, 4, 1, 3, 10_000, 500, 50, 0, 0, 0,
                5, BowlingPatternType.FRESH_EVERY_OVER, null, false, SoloRunCounting.ALL, true,
                TiePolicy.LEAGUE_POINT_KNOCKOUT_SUPER_OVER, 2, 1, 1, 0, DEFAULT_TIE_BREAKERS, RoundRobin.SINGLE,
                PlayoffFormat.TOP4, 0, Refund.FULL, Refund.NONE, Refund.FULL, false, 1, 12, 1, 50);
    }

    public Rules withTeamCount(int n) {
        return new Rules(format, n, squadSize, playingSide, batMin, batMax, bowlMin, bowlMax, arMin, arMax, purse,
                basePrice, minIncrement, topupFeeInr, topupPoints, topupMax, oversPerSide, bowlingPatternType,
                bowlingPattern, lastBatterPlaysAlone, soloRunCounting, freeHit, tiePolicy, pointsWin, pointsTie,
                pointsNoResult, pointsLoss, tieBreakers, roundRobin, playoffFormat, registrationFeeInr,
                refundBeforeAuction, refundAfterAuctionStart, refundReleasedUnapproved, photoRequired, mvpPointsRun,
                mvpPointsWicket, mvpPointsDot, outlookThresholdPct);
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/tournament/rules/RulesValidator.java -->
### `app/src/main/java/com/bolibazz/tournament/rules/RulesValidator.java`
```java
package com.bolibazz.tournament.rules;

import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Rules.BowlingPatternType;
import com.bolibazz.tournament.rules.Rules.Format;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Blocking rules V-01 to V-09 and warnings W-01, W-05 (LLD §5). Pure Java, so the preview and the save
 * enforce exactly the same thing. V-10 (locks) and V-11 (team names) are checked by the service.
 */
public final class RulesValidator {

    public static final int MIN_TEAMS = 2;
    public static final int MAX_TEAMS = 32;
    public static final int MIN_SQUAD = 2;
    public static final int MAX_SQUAD = 25;
    public static final int MIN_OVERS = 1;
    public static final int MAX_OVERS = 50;
    /** Sanity ceiling for virtual points and rupee amounts, so totals can never overflow. */
    public static final int MAX_AMOUNT = 100_000_000;

    private static final Set<String> MIDDLE_TIE_BREAKERS = Set.of("WINS", "NRR", "HEAD_TO_HEAD");

    public record Result(List<Violation> violations, List<Violation> warnings) {
        public boolean valid() {
            return violations.isEmpty();
        }
    }

    private RulesValidator() {
    }

    public static Result validate(Rules r) {
        return validate(r, Map.of());
    }

    /** @param groupPrices optional price groups, name to price (BR-SET-04); they change the cheapest way to fill a squad. */
    public static Result validate(Rules r, Map<String, Integer> groupPrices) {
        List<Violation> v = new ArrayList<>();
        List<Violation> w = new ArrayList<>();
        if (!required(r, v)) {
            return new Result(Collections.unmodifiableList(v), List.of());
        }
        teams(r, v);
        squadAndMatch(r, v);
        roles(r, v);
        money(r, groupPrices, v, w);
        topups(r, v);
        bowling(r, v, w);
        league(r, v);
        if (r.registrationFeeInr() < 0 || r.registrationFeeInr() > MAX_AMOUNT) {
            v.add(Violation.of("registrationFeeInr", "FEE_INVALID", "The registration fee can't be negative."));
        }
        if (r.mvpPointsRun() < 0 || r.mvpPointsWicket() < 0 || r.mvpPointsDot() < 0
                || r.mvpPointsRun() > 100 || r.mvpPointsWicket() > 100 || r.mvpPointsDot() > 100) {
            v.add(Violation.of("mvpPointsRun", "MVP_POINTS_INVALID", "MVP points must be whole numbers from 0 to 100."));
        }
        if (r.outlookThresholdPct() < 1 || r.outlookThresholdPct() > 100) {
            v.add(Violation.of("outlookThresholdPct", "OUTLOOK_THRESHOLD_INVALID",
                    "The qualification outlook threshold must be from 1% to 100%."));
        }
        int pool = r.teamCount() * r.squadSize();
        if (r.teamCount() > 16 || pool > 300) {
            Impact impact = ImpactCalculator.calculate(r);
            String matches = impact.totalMatches() == null ? "" : " and " + fmt(impact.totalMatches()) + " matches";
            w.add(Violation.of("teamCount", "LARGE_TOURNAMENT", "Big tournament: " + r.teamCount() + " × "
                    + r.squadSize() + " = " + fmt(pool) + " players" + matches + ". Check you have enough match days."));
        }
        return new Result(Collections.unmodifiableList(v), Collections.unmodifiableList(w));
    }

    private static boolean required(Rules r, List<Violation> v) {
        Object[][] fields = {
                {"format", r.format()}, {"teamCount", r.teamCount()}, {"squadSize", r.squadSize()},
                {"playingSide", r.playingSide()}, {"batMin", r.batMin()}, {"batMax", r.batMax()},
                {"bowlMin", r.bowlMin()}, {"bowlMax", r.bowlMax()}, {"arMin", r.arMin()}, {"arMax", r.arMax()},
                {"purse", r.purse()}, {"basePrice", r.basePrice()}, {"minIncrement", r.minIncrement()},
                {"topupFeeInr", r.topupFeeInr()}, {"topupPoints", r.topupPoints()}, {"topupMax", r.topupMax()},
                {"oversPerSide", r.oversPerSide()}, {"bowlingPatternType", r.bowlingPatternType()},
                {"lastBatterPlaysAlone", r.lastBatterPlaysAlone()}, {"soloRunCounting", r.soloRunCounting()},
                {"freeHit", r.freeHit()}, {"tiePolicy", r.tiePolicy()}, {"pointsWin", r.pointsWin()},
                {"pointsTie", r.pointsTie()}, {"pointsNoResult", r.pointsNoResult()}, {"pointsLoss", r.pointsLoss()},
                {"tieBreakers", r.tieBreakers()}, {"roundRobin", r.roundRobin()}, {"playoffFormat", r.playoffFormat()},
                {"registrationFeeInr", r.registrationFeeInr()}, {"refundBeforeAuction", r.refundBeforeAuction()},
                {"refundAfterAuctionStart", r.refundAfterAuctionStart()},
                {"refundReleasedUnapproved", r.refundReleasedUnapproved()}, {"photoRequired", r.photoRequired()},
                {"mvpPointsRun", r.mvpPointsRun()}, {"mvpPointsWicket", r.mvpPointsWicket()},
                {"mvpPointsDot", r.mvpPointsDot()}, {"outlookThresholdPct", r.outlookThresholdPct()}};
        for (Object[] f : fields) {
            if (f[1] == null) {
                v.add(Violation.of((String) f[0], "REQUIRED", "This setting is required."));
            }
        }
        return v.isEmpty();
    }

    // V-01
    private static void teams(Rules r, List<Violation> v) {
        int n = r.teamCount();
        if (n < MIN_TEAMS || n > MAX_TEAMS) {
            v.add(new Violation("teamCount", "TEAM_COUNT_OUT_OF_RANGE",
                    "Choose between " + MIN_TEAMS + " and " + MAX_TEAMS + " teams.", Map.of("min", MIN_TEAMS, "max", MAX_TEAMS)));
            return;
        }
        int needed;
        String what;
        if (r.format() == Format.KNOCKOUT) {
            needed = 2;
            what = "A knockout needs";
        } else if (r.format() == Format.LEAGUE) {
            needed = 3;
            what = "A league needs";
        } else {
            switch (r.playoffFormat()) {
                case TOP2 -> { needed = 3; what = "A league with a Top-2 final needs"; }
                case IPL -> { needed = 4; what = "IPL-style playoffs need"; }
                default -> { needed = 4; what = "Top-4 semi-finals need"; }
            }
        }
        if (n < needed) {
            v.add(new Violation("teamCount", "TOO_FEW_TEAMS_FOR_FORMAT",
                    what + " at least " + needed + " teams; you have " + n + ".", Map.of("min", needed)));
        }
    }

    // V-02
    private static void squadAndMatch(Rules r, List<Violation> v) {
        if (r.squadSize() < MIN_SQUAD || r.squadSize() > MAX_SQUAD) {
            v.add(Violation.of("squadSize", "SQUAD_SIZE_OUT_OF_RANGE",
                    "Squad size must be between " + MIN_SQUAD + " and " + MAX_SQUAD + " players."));
        }
        if (r.playingSide() < 2) {
            v.add(Violation.of("playingSide", "PLAYING_SIDE_TOO_SMALL", "Playing side must be at least 2."));
        } else if (r.playingSide() > r.squadSize()) {
            v.add(Violation.of("playingSide", "PLAYING_SIDE_TOO_LARGE",
                    "Playing side can't be more than the squad size of " + r.squadSize() + "."));
        }
        if (r.oversPerSide() < MIN_OVERS || r.oversPerSide() > MAX_OVERS) {
            v.add(Violation.of("oversPerSide", "OVERS_OUT_OF_RANGE",
                    "Overs per side must be between " + MIN_OVERS + " and " + MAX_OVERS + "."));
        }
    }

    // V-03
    private static void roles(Rules r, List<Violation> v) {
        boolean ok = role(v, "bat", "Batsman", r.batMin(), r.batMax())
                & role(v, "bowl", "Bowler", r.bowlMin(), r.bowlMax())
                & role(v, "ar", "All-rounder", r.arMin(), r.arMax());
        if (!ok) {
            return;
        }
        int sumMin = r.batMin() + r.bowlMin() + r.arMin();
        int sumMax = r.batMax() + r.bowlMax() + r.arMax();
        if (sumMax < r.squadSize()) {
            v.add(new Violation("batMax", "ROLE_MAXIMUMS_TOO_LOW", "Role maximums add up to " + sumMax
                    + ", less than the squad size of " + r.squadSize() + ".", Map.of("sum", sumMax, "squadSize", r.squadSize())));
        }
        if (sumMin > r.squadSize()) {
            v.add(new Violation("batMin", "ROLE_MINIMUMS_TOO_HIGH", "Role minimums add up to " + sumMin
                    + ", more than the squad size of " + r.squadSize() + ".", Map.of("sum", sumMin, "squadSize", r.squadSize())));
        }
    }

    private static boolean role(List<Violation> v, String prefix, String label, int min, int max) {
        if (min < 0) {
            v.add(Violation.of(prefix + "Min", "ROLE_MIN_NEGATIVE", label + " minimum can't be negative."));
            return false;
        }
        if (max < min) {
            v.add(Violation.of(prefix + "Max", "ROLE_MAX_BELOW_MIN",
                    label + " maximum (" + max + ") can't be less than the minimum (" + min + ")."));
            return false;
        }
        return true;
    }

    // V-04
    private static void money(Rules r, Map<String, Integer> groups, List<Violation> v, List<Violation> w) {
        boolean ok = positive(v, "purse", "Purse", r.purse())
                & positive(v, "basePrice", "Base price", r.basePrice())
                & positive(v, "minIncrement", "Minimum bid increment", r.minIncrement());
        if (!ok) {
            return;
        }
        // Players not in a group use the base price, so the cheapest squad uses the lowest of all of them.
        int lowest = groups.values().stream().reduce(r.basePrice(), Math::min);
        long needed = (long) r.squadSize() * lowest;
        if (r.purse() < needed) {
            v.add(new Violation("purse", "PURSE_TOO_SMALL", "Each team needs at least " + r.squadSize() + " × "
                    + fmt(lowest) + " = " + fmt(needed) + " points to fill its squad, but the purse is "
                    + fmt(r.purse()) + ".", Map.of("needed", needed)));
            return;
        }
        groups.entrySet().stream().max(Map.Entry.comparingByValue())
                .filter(top -> (long) r.squadSize() * top.getValue() > r.purse())
                .ifPresent(top -> w.add(Violation.of("purse", "PURSE_BELOW_TOP_GROUP", "If a team buys only "
                        + top.getKey() + " players at " + fmt(top.getValue()) + ", it can't fill its squad.")));
    }

    private static boolean positive(List<Violation> v, String field, String label, int value) {
        if (value <= 0) {
            v.add(Violation.of(field, "MUST_BE_POSITIVE", label + " must be more than 0."));
            return false;
        }
        if (value > MAX_AMOUNT) {
            v.add(Violation.of(field, "TOO_LARGE", label + " can't be more than " + fmt(MAX_AMOUNT) + "."));
            return false;
        }
        return true;
    }

    // V-05
    private static void topups(Rules r, List<Violation> v) {
        if (r.topupMax() < 0 || r.topupMax() > 100) {
            v.add(Violation.of("topupMax", "TOPUP_MAX_INVALID", "Maximum top-ups must be from 0 to 100 (0 turns them off)."));
            return;
        }
        if (r.topupFeeInr() < 0 || r.topupFeeInr() > MAX_AMOUNT) {
            v.add(Violation.of("topupFeeInr", "TOPUP_FEE_INVALID", "The top-up fee can't be negative."));
        }
        if (r.topupPoints() < 0 || r.topupPoints() > MAX_AMOUNT) {
            v.add(Violation.of("topupPoints", "TOPUP_POINTS_INVALID", "Top-up points can't be negative."));
        } else if (r.topupMax() > 0 && r.topupPoints() == 0) {
            v.add(Violation.of("topupPoints", "TOPUP_POINTS_REQUIRED", "Top-up points must be more than 0 when top-ups are on."));
        }
    }

    // V-06, V-07, W-01
    private static void bowling(Rules r, List<Violation> v, List<Violation> w) {
        int overs = r.oversPerSide();
        if (overs < MIN_OVERS || overs > MAX_OVERS) {
            return; // already reported
        }
        int bowlersNeeded;
        if (r.bowlingPatternType() == BowlingPatternType.CUSTOM) {
            List<Integer> p = r.bowlingPattern();
            if (p == null || p.isEmpty()) {
                v.add(Violation.of("bowlingPattern", "PATTERN_REQUIRED", "Enter the custom bowling pattern, for example 2–1–1."));
                return;
            }
            if (p.stream().anyMatch(x -> x == null || x < 1)) {
                v.add(Violation.of("bowlingPattern", "PATTERN_INVALID", "Each bowler in the pattern must bowl at least 1 over."));
                return;
            }
            String shown = p.stream().map(String::valueOf).collect(Collectors.joining("–"));
            int sum = p.stream().mapToInt(Integer::intValue).sum();
            if (sum != overs) {
                v.add(Violation.of("bowlingPattern", "PATTERN_SUM_MISMATCH",
                        "Pattern " + shown + " adds up to " + sum + " overs, but each side bowls " + overs + "."));
                return;
            }
            int largest = Collections.max(p);
            if (largest > (overs - largest) + 1) {
                v.add(Violation.of("bowlingPattern", "PATTERN_FORCES_CONSECUTIVE_OVERS", "Pattern " + shown
                        + " can't be bowled in " + overs + " overs without someone bowling consecutive overs."));
                return;
            }
            bowlersNeeded = p.size();
        } else {
            bowlersNeeded = overs;
        }
        if (r.playingSide() >= 2 && r.playingSide() <= r.squadSize()) {
            if (r.playingSide() < bowlersNeeded) {
                String what = r.bowlingPatternType() == BowlingPatternType.CUSTOM
                        ? "This bowling pattern" : "Fresh bowler every over";
                v.add(Violation.of("playingSide", "NOT_ENOUGH_BOWLERS", what + " needs " + bowlersNeeded
                        + " bowlers; the playing side is " + r.playingSide() + "."));
            } else if (r.playingSide() - 1 < bowlersNeeded) {
                w.add(Violation.of("playingSide", "SHORT_SIDE_CANNOT_BOWL",
                        "A team playing one short couldn't complete the bowling pattern."));
            }
        }
    }

    // V-08
    private static void league(Rules r, List<Violation> v) {
        int[] pts = {r.pointsWin(), r.pointsTie(), r.pointsNoResult(), r.pointsLoss()};
        for (int p : pts) {
            if (p < 0 || p > 10) {
                v.add(Violation.of("pointsWin", "POINTS_OUT_OF_RANGE", "Points must be whole numbers from 0 to 10."));
                return;
            }
        }
        if (r.pointsWin() <= r.pointsLoss()) {
            v.add(Violation.of("pointsWin", "WIN_NOT_ABOVE_LOSS", "A win must be worth more points than a loss."));
        }
        List<String> tb = r.tieBreakers();
        if (tb.isEmpty() || !"POINTS".equals(tb.get(0))) {
            v.add(Violation.of("tieBreakers", "POINTS_NOT_FIRST", "Points must always be the first tie-breaker."));
            return;
        }
        if (!"DRAW".equals(tb.get(tb.size() - 1))) {
            v.add(Violation.of("tieBreakers", "DRAW_NOT_LAST", "The recorded draw must always be the last tie-breaker."));
            return;
        }
        List<String> middle = tb.subList(1, tb.size() - 1);
        if (middle.size() != 3 || !new HashSet<>(middle).equals(MIDDLE_TIE_BREAKERS)) {
            v.add(Violation.of("tieBreakers", "TIE_BREAKERS_INVALID",
                    "Between Points and the draw, list Wins, Net run rate and Head-to-head once each, in any order."));
        }
    }

    static String fmt(long n) {
        return NumberFormat.getIntegerInstance(Locale.ENGLISH).format(n);
    }
}
```
