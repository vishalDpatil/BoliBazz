package com.bolibazz.fixtures.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Knockout-only bracket: recorded random draw, byes to one team per round when the remaining count is odd,
 * full bracket fixed at setup (BR-FIX-01/05, C-23, C-24, LLD §B.3). A later round's teams aren't known until
 * module 5 decides a winner, so those slots carry a placeholder label instead of a team ID (P-53).
 */
public final class KnockoutBracketGenerator {

    private KnockoutBracketGenerator() {
    }

    /** One line feeding into a match: either a known team (round 1, or a bye carried forward) or a placeholder. */
    private record Feeder(UUID teamId, String placeholder) {
        static Feeder team(UUID id) {
            return new Feeder(id, null);
        }

        static Feeder placeholder(String text) {
            return new Feeder(null, text);
        }
    }

    public record Slot(int round, String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder,
                       String awayPlaceholder, boolean bye) {
    }

    public record Bracket(List<Slot> slots) {
    }

    public static Bracket draw(List<UUID> teamIds, RandomGenerator rng) {
        List<UUID> shuffled = new ArrayList<>(teamIds);
        shuffle(shuffled, rng);

        List<Feeder> feeders = new ArrayList<>();
        for (UUID id : shuffled) {
            feeders.add(Feeder.team(id));
        }
        List<Slot> slots = new ArrayList<>();
        // C-24: no feeder gets a second bye if another arrangement avoids it.
        java.util.Set<Feeder> alreadyByed = new java.util.HashSet<>();
        int round = 1;
        while (feeders.size() > 1) {
            boolean isFinal = feeders.size() == 2;
            List<Feeder> roundFeeders = new ArrayList<>(feeders);
            Feeder byeFeeder = null;
            if (roundFeeders.size() % 2 != 0) {
                int byeIndex = -1;
                for (int i = roundFeeders.size() - 1; i >= 0; i--) {
                    if (!alreadyByed.contains(roundFeeders.get(i))) {
                        byeIndex = i;
                        break;
                    }
                }
                // Defensive fallback only: every remaining feeder has already had a bye, which shouldn't
                // happen because a feeder that already took one always plays its very next round.
                if (byeIndex == -1) {
                    byeIndex = roundFeeders.size() - 1;
                }
                byeFeeder = roundFeeders.remove(byeIndex);
                alreadyByed.add(byeFeeder);
            }
            List<Feeder> next = new ArrayList<>();
            int matches = roundFeeders.size() / 2;
            for (int i = 0; i < matches; i++) {
                Feeder home = roundFeeders.get(2 * i);
                Feeder away = roundFeeders.get(2 * i + 1);
                String label = isFinal ? "Final" : "R" + round + "M" + (i + 1);
                slots.add(new Slot(round, label, home.teamId(), away.teamId(),
                        home.teamId() == null ? home.placeholder() : null,
                        away.teamId() == null ? away.placeholder() : null, false));
                next.add(Feeder.placeholder("Winner " + label));
            }
            if (byeFeeder != null) {
                String label = "R" + round + "Bye";
                slots.add(new Slot(round, label, byeFeeder.teamId(), null,
                        byeFeeder.teamId() == null ? byeFeeder.placeholder() : null, null, true));
                next.add(byeFeeder);
            }
            feeders = next;
            round++;
        }
        return new Bracket(slots);
    }

    private static void shuffle(List<UUID> list, RandomGenerator rng) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            UUID tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }
}
