package com.bolibazz.fixtures.rules;

import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Rules.PlayoffFormat;
import java.util.List;
import java.util.Optional;

/**
 * Fixed placeholder structure for a league-plus-playoffs format (BR-FIX-03, LLD §B.3). Deterministic per
 * format: no randomness, no real team IDs (filling placeholders from the final table is deferred, P-49).
 */
public final class PlayoffShapeGenerator {

    private PlayoffShapeGenerator() {
    }

    public record PlaceholderSlot(String slotLabel, String homePlaceholder, String awayPlaceholder) {
    }

    public record Result(List<PlaceholderSlot> slots, Violation violation) {
        public boolean valid() {
            return violation == null;
        }
    }

    public static Result shape(PlayoffFormat format, int teamCount) {
        Optional<Violation> tooFew = minimumTeams(format, teamCount);
        if (tooFew.isPresent()) {
            return new Result(List.of(), tooFew.get());
        }
        List<PlaceholderSlot> slots = switch (format) {
            case TOP4 -> List.of(
                    new PlaceholderSlot("SF1", "1st place", "4th place"),
                    new PlaceholderSlot("SF2", "2nd place", "3rd place"),
                    new PlaceholderSlot("Final", "Winner SF1", "Winner SF2"));
            case IPL -> List.of(
                    new PlaceholderSlot("Q1", "1st place", "2nd place"),
                    new PlaceholderSlot("Eliminator", "3rd place", "4th place"),
                    new PlaceholderSlot("Q2", "Loser Q1", "Winner Eliminator"),
                    new PlaceholderSlot("Final", "Winner Q1", "Winner Q2"));
            case TOP2 -> List.of(new PlaceholderSlot("Final", "1st place", "2nd place"));
        };
        return new Result(slots, null);
    }

    private static Optional<Violation> minimumTeams(PlayoffFormat format, int teamCount) {
        int min = switch (format) {
            case TOP4, IPL -> 4;
            case TOP2 -> 3;
        };
        if (teamCount < min) {
            return Optional.of(Violation.of("playoffFormat", "PLAYOFF_FORMAT_NEEDS_MORE_TEAMS",
                    format.name() + " playoffs need at least " + min + " teams (currently " + teamCount + ")."));
        }
        return Optional.empty();
    }
}
