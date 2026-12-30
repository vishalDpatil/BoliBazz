package com.bolibazz.standings;

import com.bolibazz.scoring.rules.Ball;
import com.bolibazz.scoring.rules.Control;
import com.bolibazz.scoring.rules.OfficialMatchResult;
import java.util.List;
import java.util.UUID;

/**
 * Frozen Official match state stored in {@code match.official_snapshot} (P-64) so reopening an Official result
 * ({@code UNDER_CORRECTION}) preserves prior Official standings, leaderboards, and outlook until re-approved
 * (C-20, AC-LDR-04, E-49).
 */
public record OfficialMatchSnapshot(
        OfficialMatchResult result,
        List<SnapshotBall> mainDeliveries
) {
    public record SnapshotBall(
            UUID id,
            String innings,
            int overNumber,
            int ballInOver,
            int sequence,
            UUID bowlerId,
            UUID strikerId,
            UUID nonStrikerId,
            String control,
            int runsBatter,
            int runsExtra,
            boolean legal,
            boolean freeHit,
            UUID dismissedSquadMemberId,
            String dismissalType,
            UUID fielderSquadMemberId
    ) {
        public static SnapshotBall fromBall(Ball b) {
            return new SnapshotBall(b.id(), b.innings(), b.overNumber(), b.ballInOver(), b.sequence(),
                    b.bowlerId(), b.strikerId(), b.nonStrikerId(), b.control().name(), b.runsBatter(),
                    b.runsExtra(), b.legal(), b.freeHit(), b.dismissedSquadMemberId(), b.dismissalType(), b.fielderSquadMemberId());
        }

        public Ball toBall() {
            return new Ball(id, innings, overNumber, ballInOver, sequence, bowlerId, strikerId, nonStrikerId,
                    Control.valueOf(control), runsBatter, runsExtra, legal, freeHit, dismissedSquadMemberId,
                    dismissalType, false, false, fielderSquadMemberId);
        }
    }

    public List<Ball> toBalls() {
        return mainDeliveries == null ? List.of() : mainDeliveries.stream().map(SnapshotBall::toBall).toList();
    }
}
