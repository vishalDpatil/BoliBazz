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
