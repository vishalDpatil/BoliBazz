# Browser, Accessibility and Experience Report

Date: 2026-12-20
Environment: local Docker application at `http://127.0.0.1:8080`
Evidence: [browser matrix summary](../../e2e/artifacts/browser-matrix-final/summary.json)

## Result

The real-browser matrix completed in Chromium, Firefox and WebKit at desktop (`1440x900`), tablet (`834x1112`) and mobile (`390x844`) viewports.

An additional Chromium organizer accessibility matrix covered setup, teams, applicants, auction, fixtures and standings at desktop and mobile sizes: 12 route/viewport checks passed, with zero axe-core violations and no horizontal overflow.

| Result | Count |
|---|---:|
| Automated checks passed | 114 |
| Automated checks failed | 0 |
| Warnings | 3 |

The three warnings are WebKit match-center keyboard traversals. DOM inspection confirmed that all scorer links are visible, have `tabIndex: 0`, valid `href` values and usable dimensions. Chromium and Firefox traverse them; Playwright WebKit on this Windows runner skips anchor links during synthetic Tab presses and cycles through the button/body. This is retained as a WebKit-runner warning and requires manual Safari/macOS/iOS verification; no application change is justified by the evidence.

## Functional coverage

The completed Module 7 API rehearsal was reused rather than rerun against the existing data: 48 players, six teams, auction constraints and purse enforcement, mandatory allocation, 16 official fixtures, standings and results. The result is recorded in [module7_rehearsal_result.json](../../e2e/journeys/module7_rehearsal_result.json).

The browser pass additionally verified:

- scorer login and Match Center access;
- active live scorecard rendering and correction-pending state;
- public viewer scorecard rendering without private-field words;
- scorer access to organizer routes redirects to `/scorer`;
- an anonymous organizer-route request redirects to `/login`;
- full isolated organizer browser rehearsal, including correction review/approval, innings transition, official result and public viewer result;
- PWA manifest discovery and service-worker registration at the site scope;
- responsive layout without horizontal overflow at all tested sizes;
- keyboard traversal, axe-core WCAG 2 A/AA scans and touch-target minimums.

The clean isolated organizer browser rehearsal passed end-to-end with no problems and produced seven screenshots. It covered admin/organizer setup, registration/approval, auction preparation, toss, scoring, suspend/resume, correction review/approval, innings transition, official result, public scorecard, standings and privacy. The existing 48-player rehearsal was not altered or rerun.

## Accessibility findings

- Final axe-core run: no WCAG 2 A/AA violations in the tested scorer, live-scoring and viewer screens.
- Organizer route axe-core follow-up: 12 desktop/mobile route checks passed with zero WCAG A/AA violations.
- Keyboard: Chromium and Firefox passed the scripted traversal checks. WebKit produced the three runner-specific warnings described above; DOM focusability is present.
- Colour contrast: one real failure was found and fixed. `.status-pill.ok` used `#43c889` on `#183126` at 3.92:1; it now uses the lighter `--emerald` token. The rebuilt app was rerun through the matrix with zero axe failures.
- Touch targets: no visible interactive control was below 24x24 CSS pixels in the tested screens. The product requirement still calls for 44x44 targets, so a 44px design review remains advisable even though 24px is the WCAG 2.2 AA minimum criterion used by this check.
- Screen reader compatibility and physical-device behavior require manual testing with NVDA/JAWS/VoiceOver/TalkBack on real hardware.

## Experience ratings

Before this run, ratings were explicitly unassigned pending browser evidence. The following are provisional post-test ratings, not owner sign-off:

| Area | Before | After | Basis |
|---|---:|---:|---|
| Overall UI/UX | Unrated | 8.0/10 | Consistent scorer/viewer layouts and no tested overflow |
| Tournament organizer | Unrated | 7.5/10 | Functional rehearsal evidence; organizer browser journey not repeated here |
| First-time non-technical organizer | Unrated | 7.0/10 | Clear routes, but usability needs a moderated first-use test |
| Auction host | Unrated | 7.5/10 | Auction rehearsal and control surfaces validated |
| Scorer | Unrated | 8.0/10 | Live keypad, correction state, responsive layouts and access control tested |
| Viewer | Unrated | 8.5/10 | Public scorecard, standings route and privacy surface tested |
| Mobile experience | Unrated | 7.5/10 | 390px layout and touch sizing passed; physical devices not tested |
| Accessibility | Unrated | 7.5/10 | axe passed after contrast fix; WebKit and manual assistive-tech checks remain |
| Performance | Unrated | 8.0/10 | Existing bounded-load and SSE evidence remains passing |
| Production readiness | Unrated | 6.5/10 | Local evidence is strong, but operational/device gates remain |

## Remaining limitations

Physical-device testing, real screen-reader testing, Safari/iOS behavior, off-site backup verification and production deployment controls remain open. Bounded database-outage, app-crash and combined app/database restart drills have passed; the LIVE scorecard recovered with HTTP 200 and intact score data in each recovery path. The application remains **NOT READY FOR PRODUCTION** until the remaining gates and owner approval are complete.

## Screenshots and raw evidence

Screenshots and per-screen axe JSON are stored under [e2e/artifacts/browser-matrix-final](../../e2e/artifacts/browser-matrix-final). The final matrix was read-only against the existing active match; no Docker volume was removed or reset.
