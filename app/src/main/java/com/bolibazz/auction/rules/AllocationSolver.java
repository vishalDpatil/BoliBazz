package com.bolibazz.auction.rules;

import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.auction.rules.AuctionState.TeamState;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Limits;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.RoleCounts;
import com.bolibazz.shared.Violation;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * BR-AUC-05 / BR-RND-04,05,07 / BR-APP-05: the exact (not heuristic) allocation-feasibility search (LLD
 * Â§B.3). Whether every remaining player can be assigned so every team ends with exactly squadSize
 * players, every role count lands within [min, max], and no team's cost exceeds its points left.
 */
public final class AllocationSolver {

    // shortcut: budget of 2,000,000 search nodes, then block with SOLVER_BUDGET rather than search
    // forever - blocking is the safe direction (BR-RND-08 relies on every accepted action keeping a
    // valid completion possible). Tune with the module-7 load test (P-40).
    private static final long NODE_BUDGET = 2_000_000;

    private AllocationSolver() {
    }

    public record Feasibility(boolean ok, Violation violation) {
        public static Feasibility feasible() {
            return new Feasibility(true, null);
        }

        public static Feasibility blocked(String code, String message) {
            return new Feasibility(false, Violation.of("allocation", code, message));
        }
    }

    private static final class BudgetExceeded extends RuntimeException {
        BudgetExceeded() {
            super(null, null, false, false);
        }
    }

    /** Thrown by {@link #randomAllocation} when every retry ran out of search budget (not when no allocation exists). */
    public static final class SolverBudgetExceeded extends RuntimeException {
        public SolverBudgetExceeded() {
            super(null, null, false, false);
        }
    }

    private static final class Budget {
        long nodes;

        void tick() {
            if (++nodes > NODE_BUDGET) {
                throw new BudgetExceeded();
            }
        }
    }

    /** One (role, price) class of interchangeable remaining players. */
    private record ClassInfo(Role role, int price, List<UUID> ids) {
    }

    public static Feasibility check(AuctionState s) {
        Limits limits = s.limits();
        List<TeamState> teams = s.teams();
        List<Remaining> remaining = s.remaining();

        // Guard: with() doesn't itself enforce limits (teamsThatCanTake and automatic assignment call
        // checkAssignment directly, without BidRules.teamFit), so a team already over its squad size or
        // a role maximum must be caught here.
        for (TeamState t : teams) {
            if (t.counts().total() > limits.squadSize()) {
                return Feasibility.blocked("ALLOCATION_INFEASIBLE",
                        t.name() + " would have more than " + limits.squadSize() + " players.");
            }
            for (Role r : Role.values()) {
                int max = limits.of(r).max();
                if (t.counts().of(r) > max) {
                    return Feasibility.blocked("ALLOCATION_INFEASIBLE",
                            t.name() + " would have " + t.counts().of(r) + " " + plural(r) + " (maximum " + max + ").");
                }
            }
        }

        // Step 1.1: total places must equal the number of remaining players (a guard; should always hold).
        int totalPlaces = teams.stream().mapToInt(t -> limits.squadSize() - t.counts().total()).sum();
        if (totalPlaces != remaining.size()) {
            return Feasibility.blocked("ALLOCATION_INFEASIBLE", "Pool size and remaining places don't match ("
                    + remaining.size() + " players, " + totalPlaces + " places).");
        }

        // Step 1.2: per team, points left must cover the k cheapest remaining prices (k = places left).
        // k = 0 still needs checking: a team that is already full must not have gone purse-negative.
        List<Integer> pricesAsc = remaining.stream().map(Remaining::price).sorted().toList();
        for (TeamState t : teams) {
            int k = limits.squadSize() - t.counts().total();
            int needed = k == 0 ? 0 : pricesAsc.subList(0, k).stream().mapToInt(Integer::intValue).sum();
            if (t.pointsLeft() < needed) {
                if (k == 0) {
                    return Feasibility.blocked("ALLOCATION_INFEASIBLE", t.name() + " would have " + fmt(t.pointsLeft()) + " left.");
                }
                int minEach = pricesAsc.get(0);
                return Feasibility.blocked("ALLOCATION_INFEASIBLE", t.name() + " would have " + fmt(t.pointsLeft())
                        + " left but need " + k + " more player" + (k == 1 ? "" : "s") + " at " + fmt(minEach)
                        + " minimum each (" + fmt(needed) + ").");
            }
        }

        // Step 1.3: per team and role, the minimum must still be reachable and the maximum must still
        // allow the team to fill all its places.
        Map<Role, Integer> remainingByRole = new EnumMap<>(Role.class);
        for (Role r : Role.values()) {
            remainingByRole.put(r, (int) remaining.stream().filter(p -> p.role() == r).count());
        }
        for (TeamState t : teams) {
            int placesLeft = limits.squadSize() - t.counts().total();
            int capacity = 0;
            for (Role r : Role.values()) {
                int have = t.counts().of(r);
                int min = limits.of(r).min();
                int max = limits.of(r).max();
                int need = min - have;
                if (need > remainingByRole.get(r)) {
                    return Feasibility.blocked("ALLOCATION_INFEASIBLE", t.name() + " can reach only "
                            + (have + remainingByRole.get(r)) + " " + plural(r) + " (minimum " + min + ").");
                }
                capacity += Math.max(0, max - have);
            }
            if (capacity < placesLeft) {
                return Feasibility.blocked("ALLOCATION_INFEASIBLE", t.name() + "'s role maximums allow only "
                        + capacity + " more players but " + placesLeft + " places remain.");
            }
        }

        // Step 1.4: every remaining player must have at least one team that could take them alone.
        for (Remaining p : remaining) {
            boolean placeable = teams.stream().anyMatch(t -> couldTakeAlone(t, p, limits));
            if (!placeable) {
                return Feasibility.blocked("ALLOCATION_INFEASIBLE", namedReason(p));
            }
        }

        // Step 2: exact search, depth-first team by team (sorted by points left descending), memoised on
        // (team index, remaining class-count vector).
        List<ClassInfo> classes = classesOf(remaining);
        int[] avail = new int[classes.size()];
        Arrays.setAll(avail, i -> classes.get(i).ids().size());
        List<TeamState> order = teams.stream().sorted(Comparator.comparingInt(TeamState::pointsLeft).reversed()).toList();
        Budget budget = new Budget();
        try {
            if (exists(order, 0, avail, classes, limits, budget, new HashMap<>())) {
                return Feasibility.feasible();
            }
        } catch (BudgetExceeded e) {
            return Feasibility.blocked("SOLVER_BUDGET", "Can't confirm this bid is safe; try a lower amount or contact support");
        }

        // Step 3: step 1 passed but the exhaustive search still found no witness - name the most
        // expensive remaining player (the same "could then go to no team" wording).
        return remaining.stream().max(Comparator.comparingInt(Remaining::price))
                .map(p -> Feasibility.blocked("ALLOCATION_INFEASIBLE", namedReason(p)))
                .orElseGet(() -> Feasibility.blocked("ALLOCATION_INFEASIBLE",
                        "No way remains to fill every squad within the purses and role limits."));
    }

    public static Feasibility checkAssignment(AuctionState s, UUID applicantId, UUID teamId, int price) {
        return check(s.with(applicantId, teamId, price));
    }

    /** BR-RND-04: every team for which {@code checkAssignment} at the player's own applicable price is ok. */
    public static List<UUID> teamsThatCanTake(AuctionState s, UUID applicantId) {
        Remaining p = s.remaining().stream().filter(r -> r.applicantId().equals(applicantId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Not in remaining: " + applicantId));
        List<UUID> out = new ArrayList<>();
        for (TeamState t : s.teams()) {
            if (checkAssignment(s, applicantId, t.id(), p.price()).ok()) {
                out.add(t.id());
            }
        }
        return out;
    }

    /**
     * BR-RND-05: the same search with the team order shuffled at each step, so any result is valid by
     * construction. Retries a few times on budget exhaustion (a different shuffle may finish within
     * budget) before giving up with {@link SolverBudgetExceeded} - that's a distinct outcome from "no
     * allocation exists" (empty), since callers rely on BR-RND-08's invariant that one always exists here.
     */
    public static Optional<Map<UUID, UUID>> randomAllocation(AuctionState s, RandomGenerator rng) {
        final int maxAttempts = 3;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            Limits limits = s.limits();
            List<ClassInfo> classes = classesOf(s.remaining());
            int[] avail = new int[classes.size()];
            Arrays.setAll(avail, i -> classes.get(i).ids().size());
            List<TeamState> pool = new ArrayList<>(s.teams());
            Map<UUID, int[]> perTeamTake = new LinkedHashMap<>();
            Budget budget = new Budget();
            boolean found;
            try {
                found = randomFill(pool, avail, classes, limits, rng, budget, perTeamTake);
            } catch (BudgetExceeded e) {
                if (attempt == maxAttempts) {
                    throw new SolverBudgetExceeded();
                }
                continue;
            }
            if (!found) {
                return Optional.empty();
            }
            return Optional.of(resultOf(classes, perTeamTake, rng));
        }
        throw new IllegalStateException("unreachable");
    }

    private static Map<UUID, UUID> resultOf(List<ClassInfo> classes, Map<UUID, int[]> perTeamTake, RandomGenerator rng) {
        // Specific player IDs within a class are interchangeable (same role and price): hand them out at random.
        Map<UUID, UUID> result = new LinkedHashMap<>();
        for (int c = 0; c < classes.size(); c++) {
            List<UUID> ids = new ArrayList<>(classes.get(c).ids());
            shuffle(ids, rng);
            int pos = 0;
            for (Map.Entry<UUID, int[]> e : perTeamTake.entrySet()) {
                int n = e.getValue()[c];
                for (int i = 0; i < n; i++) {
                    result.put(ids.get(pos++), e.getKey());
                }
            }
        }
        return result;
    }

    private static boolean couldTakeAlone(TeamState t, Remaining p, Limits limits) {
        int placesLeft = limits.squadSize() - t.counts().total();
        return placesLeft > 0 && t.counts().of(p.role()) < limits.of(p.role()).max() && t.pointsLeft() >= p.price();
    }

    private static String namedReason(Remaining p) {
        String group = p.groupName() != null ? p.groupName() + ", " : "";
        return p.name() + " (" + group + p.price() + ") could then go to no team.";
    }

    private static String fmt(long n) {
        return NumberFormat.getIntegerInstance(Locale.ENGLISH).format(n);
    }

    private static String plural(Role role) {
        return switch (role) {
            case BATSMAN -> "Batsmen";
            case BOWLER -> "Bowlers";
            case ALL_ROUNDER -> "All-rounders";
        };
    }

    private static List<ClassInfo> classesOf(List<Remaining> remaining) {
        Map<String, ClassInfo> byKey = new LinkedHashMap<>();
        for (Remaining r : remaining) {
            String key = r.role() + "#" + r.price();
            byKey.computeIfAbsent(key, k -> new ClassInfo(r.role(), r.price(), new ArrayList<>())).ids().add(r.applicantId());
        }
        return new ArrayList<>(byKey.values());
    }

    // --- exact (deterministic, memoised) search --------------------------------------------------

    private static boolean exists(List<TeamState> order, int idx, int[] avail, List<ClassInfo> classes, Limits limits,
                                   Budget budget, Map<String, Boolean> memo) {
        budget.tick();
        if (idx == order.size()) {
            return allZero(avail);
        }
        String key = idx + "|" + Arrays.toString(avail);
        Boolean cached = memo.get(key);
        if (cached != null) {
            return cached;
        }
        TeamState team = order.get(idx);
        int placesLeft = limits.squadSize() - team.counts().total();
        boolean result = fillTeam(team, limits, classes, avail, 0, placesLeft, 0, RoleCounts.ZERO,
                new int[classes.size()], order, idx, budget, memo);
        memo.put(key, result);
        return result;
    }

    private static boolean fillTeam(TeamState team, Limits limits, List<ClassInfo> classes, int[] avail, int classIdx,
                                     int placesLeft, int cost, RoleCounts added, int[] take, List<TeamState> order,
                                     int teamIdx, Budget budget, Map<String, Boolean> memo) {
        budget.tick();
        if (classIdx == classes.size()) {
            if (placesLeft != 0 || !withinRoleLimits(team, limits, added)) {
                return false;
            }
            int[] newAvail = avail.clone();
            for (int i = 0; i < take.length; i++) {
                newAvail[i] -= take[i];
            }
            return exists(order, teamIdx + 1, newAvail, classes, limits, budget, memo);
        }
        ClassInfo cls = classes.get(classIdx);
        int maxTake = Math.min(avail[classIdx], placesLeft);
        // Largest x first: greedily saturating each class before falling back to the next one finds a
        // witness fast whenever there's slack, and still tries every x (just in a different order) when
        // there isn't, so correctness is unaffected - only how quickly a witness (or the budget) is hit.
        for (int x = maxTake; x >= 0; x--) {
            int newCost = cost + x * cls.price();
            if (newCost > team.pointsLeft()) {
                continue; // this x costs too much; a smaller one might not
            }
            RoleCounts newAdded = plusN(added, cls.role(), x);
            if (newAdded.of(cls.role()) + team.counts().of(cls.role()) > limits.of(cls.role()).max()) {
                continue; // this x breaks the role maximum; a smaller one might not
            }
            take[classIdx] = x;
            if (fillTeam(team, limits, classes, avail, classIdx + 1, placesLeft - x, newCost, newAdded, take, order,
                    teamIdx, budget, memo)) {
                return true;
            }
        }
        take[classIdx] = 0;
        return false;
    }

    // --- random (shuffled, un-memoised) search ----------------------------------------------------

    private static boolean randomFill(List<TeamState> remainingTeams, int[] avail, List<ClassInfo> classes, Limits limits,
                                       RandomGenerator rng, Budget budget, Map<UUID, int[]> perTeamTake) {
        budget.tick();
        if (remainingTeams.isEmpty()) {
            return allZero(avail);
        }
        List<TeamState> order = new ArrayList<>(remainingTeams);
        shuffle(order, rng);
        TeamState team = order.get(0);
        List<TeamState> rest = order.subList(1, order.size());

        List<int[]> combos = new ArrayList<>();
        int placesLeft = limits.squadSize() - team.counts().total();
        collectCombos(team, limits, classes, avail, 0, placesLeft, 0, RoleCounts.ZERO, new int[classes.size()], combos, budget);
        shuffle(combos, rng);
        for (int[] take : combos) {
            int[] newAvail = avail.clone();
            for (int i = 0; i < take.length; i++) {
                newAvail[i] -= take[i];
            }
            perTeamTake.put(team.id(), take);
            if (randomFill(rest, newAvail, classes, limits, rng, budget, perTeamTake)) {
                return true;
            }
            perTeamTake.remove(team.id());
        }
        return false;
    }

    private static void collectCombos(TeamState team, Limits limits, List<ClassInfo> classes, int[] avail, int classIdx,
                                       int placesLeft, int cost, RoleCounts added, int[] take, List<int[]> out, Budget budget) {
        budget.tick();
        if (classIdx == classes.size()) {
            if (placesLeft == 0 && withinRoleLimits(team, limits, added)) {
                out.add(take.clone());
            }
            return;
        }
        ClassInfo cls = classes.get(classIdx);
        int maxTake = Math.min(avail[classIdx], placesLeft);
        for (int x = 0; x <= maxTake; x++) {
            int newCost = cost + x * cls.price();
            if (newCost > team.pointsLeft()) {
                break;
            }
            RoleCounts newAdded = plusN(added, cls.role(), x);
            if (newAdded.of(cls.role()) + team.counts().of(cls.role()) > limits.of(cls.role()).max()) {
                break;
            }
            take[classIdx] = x;
            collectCombos(team, limits, classes, avail, classIdx + 1, placesLeft - x, newCost, newAdded, take, out, budget);
        }
        take[classIdx] = 0;
    }

    // --- shared helpers ----------------------------------------------------------------------------

    private static boolean withinRoleLimits(TeamState team, Limits limits, RoleCounts added) {
        for (Role r : Role.values()) {
            int total = team.counts().of(r) + added.of(r);
            if (total < limits.of(r).min() || total > limits.of(r).max()) {
                return false;
            }
        }
        return true;
    }

    private static RoleCounts plusN(RoleCounts base, Role role, int n) {
        RoleCounts result = base;
        for (int i = 0; i < n; i++) {
            result = result.plus(role);
        }
        return result;
    }

    private static boolean allZero(int[] avail) {
        for (int a : avail) {
            if (a != 0) {
                return false;
            }
        }
        return true;
    }

    private static <T> void shuffle(List<T> list, RandomGenerator rng) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            T tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }
}
