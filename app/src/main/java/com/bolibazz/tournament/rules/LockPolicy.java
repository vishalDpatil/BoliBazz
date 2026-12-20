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
