package com.bolibazz.scoring.rules;

/** The scorer's delivery controls (BR-SCO-01). There's no 6 button (AC-SCO-01). */
public enum Control {
    ONE,
    TWO,
    /** 4-run boundary hit. */
    FOUR,
    DOT,
    BOX_OUT,
    NO_BALL,
    WIDE,
    WICKET,
    /** Completed running runs on a legal ball that doesn't reach a 1D/2D zone (BR-SCO-02a). */
    RUNS,
    /** Batter retires hurt: not a wicket, not a legal ball, may return later. */
    RETIRED_HURT
}
