package com.bolibazz.auction;

import com.bolibazz.shared.ApiException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Each transition chooses only the current slip. No future result exists to leak. */
public record CaptainDraw(int version, Stage stage, boolean manual, List<String> owners,
                          List<UUID> teams, List<UUID> captains, Pick current, List<Pick> saved) {
    public enum Stage { SETUP, OWNER, TEAM, CAPTAIN, REVEAL, COMPLETE }
    public record Pick(String owner, UUID team, UUID captain) {}
    public record Command(String action, Boolean manual, List<String> owners, List<UUID> captains, String choice) {}
    private static final SecureRandom RANDOM = new SecureRandom();

    static CaptainDraw empty(int version) {
        return new CaptainDraw(version, Stage.SETUP, false, List.of(), List.of(), List.of(), null, List.of());
    }

    boolean active() {
        return stage != Stage.SETUP && stage != Stage.COMPLETE;
    }

    CaptainDraw start(Command command, List<UUID> availableTeams) {
        var names = command.owners();
        var players = command.captains();
        int n = availableTeams.size();
        if (active() || n == 0 || names == null || players == null || names.size() != n || players.size() != n
                || names.stream().anyMatch(s -> s == null || s.isBlank() || s.length() > 80)
                || names.stream().map(s -> s.strip().toLowerCase(Locale.ROOT)).distinct().count() != n
                || names.stream().anyMatch(s -> saved.stream().anyMatch(p -> p.owner().equalsIgnoreCase(s.strip())))
                || players.stream().filter(java.util.Objects::nonNull).distinct().count() != n) {
            throw invalid("Choose one unique owner and one approved captain per available team.");
        }
        return nextRound(version + 1, Boolean.TRUE.equals(command.manual()), names.stream().map(String::strip).toList(),
                availableTeams, players, saved);
    }

    private static CaptainDraw nextRound(int version, boolean manual, List<String> owners,
                                         List<UUID> teams, List<UUID> captains, List<Pick> saved) {
        if (owners.size() == 1) {
            return new CaptainDraw(version, Stage.REVEAL, manual, List.of(), List.of(), List.of(),
                    new Pick(owners.getFirst(), teams.getFirst(), captains.getFirst()), saved);
        }
        return new CaptainDraw(version, owners.isEmpty() ? Stage.COMPLETE : Stage.OWNER,
                manual, owners, teams, captains, null, saved);
    }

    CaptainDraw advance(Command command) {
        if (active() && "CLOSE".equals(command.action())) {
            return new CaptainDraw(version + 1, Stage.SETUP, false, List.of(), List.of(), List.of(), null, saved);
        }
        if (!active() || !stage.name().equals(command.action())) {
            throw invalid("Refresh the draw and try the current step.");
        }
        var names = new ArrayList<>(owners);
        var sides = new ArrayList<>(teams);
        var players = new ArrayList<>(captains);
        int v = version + 1;
        return switch (stage) {
            case OWNER -> new CaptainDraw(v, Stage.TEAM, manual, names, sides, players,
                    new Pick(take(names, command.choice()), null, null), saved);
            case TEAM -> new CaptainDraw(v, Stage.CAPTAIN, manual, names, sides, players,
                    new Pick(current.owner(), take(sides, command.choice()), null), saved);
            case CAPTAIN -> new CaptainDraw(v, Stage.REVEAL, manual, names, sides, players,
                    new Pick(current.owner(), current.team(), take(players, command.choice())), saved);
            case REVEAL -> {
                var results = new ArrayList<>(saved);
                results.add(current);
                yield nextRound(v, manual, names, sides, players, results);
            }
            default -> throw invalid("Start the draw first.");
        };
    }

    private <T> T take(List<T> pool, String choice) {
        if (!manual) return pool.remove(RANDOM.nextInt(pool.size()));
        for (int i = 0; i < pool.size(); i++) {
            if (pool.get(i).toString().equals(choice)) return pool.remove(i);
        }
        throw invalid("Choose a remaining slip.");
    }

    private static ApiException invalid(String message) {
        return ApiException.unprocessable("DRAW_INVALID", message);
    }
}
