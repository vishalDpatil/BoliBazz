# Independent review of BoliBuzz 2.0

This checkpoint covers the first successful 48-player rehearsal and the initial Chromium captures against the isolated server on port 18082. The browser loaded the newly built static files against the rehearsal API. Review findings refer to that build. See [test results](TEST_REPORT.md) for subsequent fixes and retests.

Scores out of 10 reflect the demonstrated scope. A score of 5 means a partial journey, 7 means the core flow works with meaningful gaps, and 9 requires repeatable completion with recovery evidence. No comparable baseline ratings or human user trials were available. API rehearsal cannot establish a person's ease of use.

| Perspective | Score | Evidence and strengths | Gap and recommended next check |
|---|---|---|---|
| First-time organizer | Unverified | The rehearsal reached approval, allocation and fixtures through APIs. | Have a first-time user complete setup, payment verification, scorer assignment and recovery using the UI alone. |
| Professional organizer | 7 for operations | Six owners and captains, 36 first-round sales and six automatic sales produced 48 squad members. All 16 matches reached official status. | The run used a zero registration fee. Repeat with paid registrations, disputed bids and an interrupted scoring handoff. |
| Viewer | 7 | The 360 px entry screen has a single code field. The home screen identifies Mumbai Mavericks as champions and links to the final. | The official projector still asked for 12 runs off zero balls. Replace chase instructions with the result and check live-to-official transitions. |
| Scorer | Unverified for usability | The API accepted the full fixture list. The focused integration run covered scoring and draw behavior. | Time one-handed wicket, keeper, undo and interrupted save actions on a phone. The rehearsal did not demonstrate these controls. |
| Team owner | 5 for allocation | Six unique allocations survived a read after each step. The organizer can record manual slips. | Owners lack individual participation links. Test scoped, expiring invitations with replay and wrong-owner attempts. |
| Player | Unverified for usability | The API registered 48 synthetic players. The viewer leaderboard displays named players. | Check registration, payment status, approval and personal statistics in one authenticated journey. |
| UI designer | 7 for sampled screens | Navy and saffron, bottom navigation and the champion card establish a consistent hierarchy. Entry and standings fit the mobile viewport. | The fielding tab is partly hidden on the mobile home page. The fullscreen control overlaps the bowler card. Wrap tabs and reserve space for controls. |
| Senior developer | 7 | Tournament-scoped round-two SQL eliminates a lookup per player. Server-owned draw transitions and an updated OpenAPI contract have focused tests. | Draw start still loads each captain separately. Batch that check and test changes to teams during a draw. |
| QA engineer | 7 | Fourteen focused integration tests passed. The rehearsal verified standings and selected public privacy properties after restart. | Initial Vitest coverage missed all four thresholds. Add branch tests for draw recovery, correction and live disconnects. |
| DevOps engineer | 6 | A separate Docker database retained the final and champion through an application restart. | A restart does not demonstrate backup restoration. Restore into another isolated volume and compare results before release. |

## Additional checks

- **Performance** scored 5. The initial 100 standings requests with 20 workers returned six rows each. Median latency was 2,095 ms and p95 was 2,724 ms. Repeat without concurrent builds, profile SQL and test sustained viewer traffic before estimating production capacity.
- **Accessibility** scored 6 for the mobile sample. Entry had no serious or critical axe findings. Six viewer routes reported a visible-label mismatch and the result page also reported contrast. Verify corrected accessible names, contrast, keyboard navigation and touch zoom.
- **Security** remains unverified as a whole. Cross-tournament draw access and a public response field check provide limited evidence. Review rights for all new operations and test private data exclusion throughout.
- **Reference fidelity and business compliance** remain unverified across the full brief. The sample demonstrates shared styling and a successful tournament. It does not establish all 39 concepts or all scoring variants.

Local evidence includes `tmp/contracts.log`, `tmp/retry.log`, `tmp/recheck.log`, `tmp/design-tests2.log`, `tmp/visual2.log` and the first `tmp/screens2` captures for screens 01, 05, 11 and 39. These local artifacts may be replaced on subsequent runs. Keep rehearsal credentials and tournament identifiers private.
