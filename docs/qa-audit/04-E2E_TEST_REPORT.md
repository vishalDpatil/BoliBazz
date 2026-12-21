# E2E Test Report

## Executed evidence

- Docker deployment verified at `http://localhost:8080`; `app` and `db` containers were healthy.
- User completed the mandatory first-run admin password change.
- Organizer login succeeded and opened the organizer console.
- Created `BoliBazz Audit Cup 2026` from defaults: 6 teams, 8 players per squad, 48 auction players, 18 matches, 5 overs per side.
- Saved setup and renamed all six teams; each card displayed `✓ Saved`.
- Public viewer `/v/{code}` loaded the tournament overview with all six team names and the expected 48-player / 18-match configuration.
- Invalid viewer code showed the user-facing alert: `That viewer code doesn't work. Check it with the organizer; it may have been changed.`
- Public registration rejected a name/phone submission with no skill and displayed `Declare batting, bowling, or both.`
- One synthetic batting applicant was submitted successfully and appeared in the organizer Applicants list with `Submitted` status and jersey size `M`.
- Attempting to start the auction before approvals was rejected with `The pool must be exactly 48 approved players to start (currently 0).`; no auction state transition occurred.
- Viewer routes for squads, fixtures, standings, leaderboards and exports loaded readable empty states.

## Failed / blocked

- `/v/{code}/auction` and `/v/{code}/big-screen` remained on `Loading…` for a clean pre-auction tournament. The underlying viewer auction API returned HTTP 404. See `BUG-VIEW-001`.
- The initial smoke pass did not execute scorer creation, full registration, auction or fixture execution; these are now covered by the connected Module 7 rehearsal below.
- Browser console showed no error/warning entries during the executed checks.

## Module 7 connected rehearsal — verified

Executed `e2e/journeys/module7_rehearsal.py` against the local Docker deployment using normal registration, organizer, auction, fixture, scoring and public viewer APIs.

- 48 players registered and approved: 16 batsmen, 16 bowlers, 16 all-rounders.
- Registration rate limiting was honored: 5 submissions per minute; registration/approval took 614.8 seconds.
- Auction completed in 618.1 seconds: 42 Round-1 sales, 6 Round-2 automatic sales, 48 total squad players.
- 16 matches completed and became Official in 625.6 seconds.
- Final was officially won by Mumbai Mavericks over Delhi Daredevils.
- Viewer standings and privacy checks passed; no phone, registration fee, refund or pending-applicant fields were exposed.
- Result evidence: `e2e/journeys/module7_rehearsal_result.json`.

