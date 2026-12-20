package com.bolibazz.standings.rules;

import java.util.UUID;

/** One team's standings row (BR-STD-01/05). Ranking order is the order {@link StandingsEngine#table} returns. */
public record TeamStandingsRow(
        UUID teamId,
        int played,
        int won,
        int lost,
        int tied,
        int noResult,
        int points,
        double nrr,
        int runsFor,
        double ballsFor,
        int runsAgainst,
        double ballsAgainst
) {
}
