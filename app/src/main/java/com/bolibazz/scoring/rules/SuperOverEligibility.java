package com.bolibazz.scoring.rules;

import java.util.List;
import java.util.UUID;

/** Super Over nomination rules across repeated tied Super Overs (BR-SO-01/02/03). */
public final class SuperOverEligibility {

    private SuperOverEligibility() {
    }

    /** One completed round: one team's single over, bowled by {@code bowlerId}, in Super Over {@code roundNumber}. */
    public record SuperOverRound(int roundNumber, UUID teamId, UUID bowlerId, List<UUID> dismissedBatterIds) {
    }

    /** False once {@code bowlerId} has bowled in any earlier Super Over (BR-SO-03). */
    public static boolean canBowl(UUID bowlerId, List<SuperOverRound> rounds) {
        return rounds.stream().noneMatch(round -> round.bowlerId().equals(bowlerId));
    }

    /** False once {@code batterId} has been dismissed in any earlier Super Over (BR-SO-03). */
    public static boolean canBat(UUID batterId, List<SuperOverRound> rounds) {
        return rounds.stream().noneMatch(round -> round.dismissedBatterIds().contains(batterId));
    }
}
