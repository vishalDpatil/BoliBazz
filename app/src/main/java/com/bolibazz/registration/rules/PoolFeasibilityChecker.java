package com.bolibazz.registration.rules;

import com.bolibazz.shared.Violation;
import com.bolibazz.tournament.rules.Rules;
import java.util.Map;

/**
 * BR-APP-02, 03, 04: pool capacity and role feasibility. Pure Java, no Spring or database code, so
 * {@code ApplicantService} (approval) and the pool-banner endpoint always agree, and module 3 reuses this
 * unchanged for the full recheck at auction start and before every bid (LLD 07 Â§4).
 */
public final class PoolFeasibilityChecker {

    public enum Role {
        BATSMAN("Batsmen"), BOWLER("Bowlers"), ALL_ROUNDER("All-rounders"), FIELDER("Fielders");

        private final String plural;

        Role(String plural) {
            this.plural = plural;
        }
    }

    public record RoleCounts(int batsman, int bowler, int allRounder, int fielder) {
        public static final RoleCounts ZERO = new RoleCounts(0, 0, 0, 0);

        public RoleCounts(int batsman, int bowler, int allRounder) {
            this(batsman, bowler, allRounder, 0);
        }

        public int of(Role role) {
            return switch (role) {
                case BATSMAN -> batsman;
                case BOWLER -> bowler;
                case ALL_ROUNDER -> allRounder;
                case FIELDER -> fielder;
            };
        }

        public int total() {
            return batsman + bowler + allRounder + fielder;
        }

        public RoleCounts plus(Role role) {
            return switch (role) {
                case BATSMAN -> new RoleCounts(batsman + 1, bowler, allRounder, fielder);
                case BOWLER -> new RoleCounts(batsman, bowler + 1, allRounder, fielder);
                case ALL_ROUNDER -> new RoleCounts(batsman, bowler, allRounder + 1, fielder);
                case FIELDER -> new RoleCounts(batsman, bowler, allRounder, fielder + 1);
            };
        }
    }

    public record RoleLimit(int min, int max) {
    }

    public record Limits(int teamCount, int squadSize, RoleLimit bat, RoleLimit bowl, RoleLimit ar, RoleLimit fielder) {
        public Limits(int teamCount, int squadSize, RoleLimit bat, RoleLimit bowl, RoleLimit ar) {
            this(teamCount, squadSize, bat, bowl, ar, new RoleLimit(0, squadSize));
        }

        public int requiredPool() {
            return teamCount * squadSize;
        }

        public RoleLimit of(Role role) {
            return switch (role) {
                case BATSMAN -> bat;
                case BOWLER -> bowl;
                case ALL_ROUNDER -> ar;
                case FIELDER -> fielder;
            };
        }
    }

    public record Check(boolean allowed, Violation violation) {
        static Check ok() {
            return new Check(true, null);
        }

        private static Check blocked(String code, String message, Map<String, Object> params) {
            return new Check(false, new Violation("role", code, message, params));
        }
    }

    private PoolFeasibilityChecker() {
    }

    public static Limits limitsOf(Rules r) {
        return new Limits(r.teamCount(), r.squadSize(), new RoleLimit(r.batMin(), r.batMax()),
                new RoleLimit(r.bowlMin(), r.bowlMax()), new RoleLimit(r.arMin(), r.arMax()));
    }

    /**
     * Would approving one more player into {@code role} still leave every team's squad completable
     * (BR-APP-02: the pool itself; BR-APP-03: this role's own maximum, and every role's minimum)?
     */
    public static Check canApprove(Role role, RoleCounts current, Limits limits) {
        int pool = limits.requiredPool();
        if (current.total() >= pool) {
            return Check.blocked("POOL_FULL", "Pool is full (" + pool + " of " + pool + ").", Map.of("pool", pool));
        }
        int roleMax = limits.teamCount() * limits.of(role).max();
        if (current.of(role) + 1 > roleMax) {
            return Check.blocked("ROLE_MAXIMUM_REACHED", "Pool maximum for " + role.plural + " is " + roleMax
                    + " (" + limits.teamCount() + " × " + limits.of(role).max() + ").",
                    Map.of("role", role.name(), "max", roleMax));
        }
        RoleCounts after = current.plus(role);
        int remaining = pool - after.total();
        for (Role r : Role.values()) {
            int required = limits.teamCount() * limits.of(r).min();
            int need = required - after.of(r);
            if (need > remaining) {
                return Check.blocked("ROLE_MINIMUM_AT_RISK", "The last " + need + " place" + (need == 1 ? "" : "s")
                        + " must be " + r.plural + " (" + required + " needed, " + after.of(r) + " approved).",
                        Map.of("role", r.name(), "needed", required, "approved", after.of(r)));
            }
        }
        return Check.ok();
    }

    /** The roles a declared batting / bowling / dual-skill / fielder applicant may be approved as (BR-APP-01). */
    public static java.util.List<Role> eligibleRoles(boolean declaredBatting, boolean declaredBowling) {
        if (declaredBatting && declaredBowling) {
            return java.util.List.of(Role.BATSMAN, Role.BOWLER, Role.ALL_ROUNDER);
        }
        if (declaredBatting) {
            return java.util.List.of(Role.BATSMAN);
        }
        if (declaredBowling) {
            return java.util.List.of(Role.BOWLER);
        }
        return java.util.List.of(Role.FIELDER);
    }

    /** Remaining places per role, for the pool banner shown on every approval screen (BR-APP-04). */
    public record RoleStatus(int approved, int min, int max) {
    }

    public record PoolStatus(int requiredPool, int approvedCount, Map<Role, RoleStatus> byRole) {
    }

    public static PoolStatus status(RoleCounts current, Limits limits) {
        Map<Role, RoleStatus> byRole = new java.util.EnumMap<>(Role.class);
        for (Role r : Role.values()) {
            byRole.put(r, new RoleStatus(current.of(r), limits.teamCount() * limits.of(r).min(),
                    limits.teamCount() * limits.of(r).max()));
        }
        return new PoolStatus(limits.requiredPool(), current.total(), byRole);
    }
}
