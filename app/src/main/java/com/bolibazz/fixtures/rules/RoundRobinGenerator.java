package com.bolibazz.fixtures.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * League fixtures via the circle method (BR-FIX-02, LLD §B.3). Pure Java, no Spring, no SQL.
 */
public final class RoundRobinGenerator {

    private RoundRobinGenerator() {
    }

    public record Pairing(int round, UUID homeTeamId, UUID awayTeamId) {
    }

    /** Standard circle method. An odd team count gets a rotating bye placeholder dropped from the result. */
    public static List<Pairing> singleRoundRobin(List<UUID> teamIds) {
        List<UUID> teams = new ArrayList<>(teamIds);
        boolean bye = teams.size() % 2 != 0;
        if (bye) {
            teams.add(null); // bye placeholder, never a real pairing
        }
        int n = teams.size();
        int rounds = n - 1;
        UUID fixed = teams.get(0);
        List<UUID> rotating = new ArrayList<>(teams.subList(1, n));
        List<Pairing> result = new ArrayList<>();
        for (int r = 0; r < rounds; r++) {
            List<UUID> arranged = new ArrayList<>();
            arranged.add(fixed);
            arranged.addAll(rotating);
            for (int i = 0; i < n / 2; i++) {
                UUID home = arranged.get(i);
                UUID away = arranged.get(n - 1 - i);
                if (home != null && away != null) {
                    result.add(new Pairing(r + 1, home, away));
                }
            }
            UUID last = rotating.remove(rotating.size() - 1);
            rotating.add(0, last);
        }
        return result;
    }

    /** The single round-robin's fixtures, plus the return leg with home/away swapped (no venue meaning here). */
    public static List<Pairing> doubleRoundRobin(List<UUID> teamIds) {
        List<Pairing> first = singleRoundRobin(teamIds);
        int legRounds = first.stream().mapToInt(Pairing::round).max().orElse(0);
        List<Pairing> result = new ArrayList<>(first);
        for (Pairing p : first) {
            result.add(new Pairing(p.round() + legRounds, p.awayTeamId(), p.homeTeamId()));
        }
        return result;
    }
}
