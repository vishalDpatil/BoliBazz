package com.bolibazz.scoring.rules;

import java.util.UUID;

/**
 * The engine's input: one delivery, mirroring the {@code delivery} table columns (LLD v0.2 §B.2). Not a
 * repository type - no tournament/match ids, since every class here is scoped to the list it's given.
 * {@code runsBatter}/{@code runsExtra}/{@code legal} are the already-derived values (DeliveryOutcome.derive's
 * output, persisted), not the raw scorer button press.
 */
public record Ball(
        UUID id,
        String innings,
        int overNumber,
        int ballInOver,
        int sequence,
        UUID bowlerId,
        UUID strikerId,
        UUID nonStrikerId,
        Control control,
        int runsBatter,
        int runsExtra,
        boolean legal,
        boolean freeHit,
        UUID dismissedSquadMemberId,
        String dismissalType,
        boolean repeatBowlerConfirmed,
        boolean voided,
        UUID fielderSquadMemberId
) {
    public Ball(UUID id, String innings, int overNumber, int ballInOver, int sequence,
                UUID bowlerId, UUID strikerId, UUID nonStrikerId, Control control,
                int runsBatter, int runsExtra, boolean legal, boolean freeHit, UUID dismissedSquadMemberId,
                String dismissalType, boolean repeatBowlerConfirmed, boolean voided) {
        this(id, innings, overNumber, ballInOver, sequence, bowlerId, strikerId, nonStrikerId,
                control, runsBatter, runsExtra, legal, freeHit, dismissedSquadMemberId,
                dismissalType, repeatBowlerConfirmed, voided, null);
    }

    public int totalRuns() {
        return runsBatter + runsExtra;
    }

    public boolean isWicket() {
        return dismissedSquadMemberId != null && control != Control.RETIRED_HURT;
    }
}
