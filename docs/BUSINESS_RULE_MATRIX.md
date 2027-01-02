# Business rule verification

The decision log and requirements remain authoritative. This matrix covers changed behavior and selected regression checks.

| Rule | Expected and observed | Evidence |
|---|---|---|
| BR-ACC-02 | A different organizer gets 404 on draw reads | CaptainDrawIT AC_DRAW_02 |
| BR-DRAW-01 | Unique slips, automatic final trio and explicit confirmation. Persisted state read back after each step | CaptainDrawTest AC_DRAW_01, paid rehearsal |
| BR-DRAW-02 | Owner may captain. One slot, role and base price per captain. Captains excluded from lots | CaptainDrawIT AC_DRAW_02, 42 regular purchases in rehearsal |
| BR-WDR-01 | Before auction, withdrawing a captain restores purse and slot with a compensating entry | CaptainDrawIT AC_WDR_01 |
| BR-RND-03 | One opportunity per round, original unsold price retained by tournament-scoped query | Auction integration suite, six automatic sales |
| BR-SCO-18 | Catch credits bowler and one fielder. Wide stumping retains extra. Wrong side rejected | ScoringRulesBranchCoverageTest and LiveScoringIT AC_SCO_19 |
| BR-LDR-06 | Caught and bowled counts once. Voids, walkovers and Super Overs excluded | LeaderboardCalculatorTest AC_LDR_07 |
| C-69 and existing run-out rules | Owner retained the confirmed exceptions. No blanket ban added | Scoring regression suite, no dedicated rehearsal of short-handed repeat |
| Viewer data | Public auction and standings checks exclude sensitive fields | PublicAuctionPrivacyIT, PublicPortalPrivacyAndSseIT, rehearsal |
| BR-DRAW-03 | Organizer authorizes one phone selection with a five-minute link. Stale version and reuse rejected. | CaptainDrawIT and OwnerDrawPage AC_DRAW_03 |

Existing historical dismissals with no recorded fielder remain unattributed. Corrections that need fielder reassignment and draw changes after setup edits require more testing.
