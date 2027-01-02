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
        Impact before = ImpactCalculator.calculate(saved.rules(), groupPrices(tid).values());
        Impact after = ImpactCalculator.calculate(draft, groupPrices(tid).values());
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
        String rawOwner = body == null || body.ownerName() == null ? null : body.ownerName().trim().replaceAll("\\s+", " ");
        String ownerName = (rawOwner == null || rawOwner.isEmpty()) ? null : rawOwner;
        List<Violation> v = new ArrayList<>();
        if (name.isEmpty() || name.length() > 30) {
            v.add(Violation.of("name", "TEAM_NAME_INVALID", "Team names must be 1 to 30 characters."));
        }
        if (!code.matches("^[A-Z]{2,4}$")) {
            v.add(Violation.of("shortCode", "SHORT_CODE_INVALID", "Short codes are 2 to 4 capital letters, like KNG."));
        }
        if (ownerName != null && ownerName.length() > 80) {
            v.add(Violation.of("ownerName", "OWNER_NAME_INVALID", "Owner names must be 80 characters or fewer."));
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
        boolean updated = (body != null && body.ownerName() != null)
                ? teams.update(tid, teamId, name, code, ownerName, expectedVersion)
                : teams.rename(tid, teamId, name, code, expectedVersion);
        if (!updated) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_VERSION", "Someone saved changes in another tab. Reload to see them.");
        }
        audit.record(tid, Audit.Actor.ORGANIZER, user.id(), "TEAM_UPDATED", "team", teamId,
                Map.of("name", team.name(), "shortCode", team.shortCode()),
                Map.of("name", name, "shortCode", code, "ownerName", ownerName == null ? "" : ownerName));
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
        if (user.platformAdmin()) {
            return tournaments.findById(tid).orElseThrow(TournamentService::notFound);
        }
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
                ImpactCalculator.calculate(saved.rules(), groupPrices(t.id()).values()), warnings);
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
                .orElse(new NextStep("Open registration or start the auction.", base + "/access"));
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
        String logoUrl = t.logoSha() == null ? null
                : "/api/v1/tournaments/" + t.tournamentId() + "/teams/" + t.id() + "/logo?v=" + t.logoSha().substring(0, 12);
        String ownerPhotoUrl = t.ownerPhotoSha() == null ? null
                : "/api/v1/tournaments/" + t.tournamentId() + "/teams/" + t.id() + "/owner-photo?v=" + t.ownerPhotoSha().substring(0, 12);
        return new TeamView(t.id(), t.position(), t.name(), t.shortCode(), t.version(), logoUrl, t.ownerName(), ownerPhotoUrl);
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
