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

    public record TeamView(UUID id, int position, String name, String shortCode, int version, String logoUrl,
                           String ownerName, String ownerPhotoUrl) {
        public TeamView(UUID id, int position, String name, String shortCode, int version, String logoUrl) {
            this(id, position, name, shortCode, version, logoUrl, null, null);
        }
    }

    public record TeamUpdateRequest(String name, String shortCode, String ownerName) {
        public TeamUpdateRequest(String name, String shortCode) {
            this(name, shortCode, null);
        }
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
