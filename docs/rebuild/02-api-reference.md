# 02 — HTTP API reference

Generated from `web/openapi.json` (springdoc, ordered by keys). The React app generates `src/generated/api-types.ts` from this file with
`openapi-typescript openapi.json -o src/generated/api-types.ts --properties-required-by-default`.

**Cross-cutting contract (applies to every endpoint):**
- Base path `/api/v1`. JSON. Errors are RFC 9457 Problem Details with `code` and, for validation, `violations[] {field, code, message}` (plain-English messages).
- Session cookie `SESSION` (Spring Session JDBC, 12h). CSRF cookie `XSRF-TOKEN` → header `X-XSRF-TOKEN` on every write (except `/viewer/**`, `/register/**`).
- Creates need `Idempotency-Key: <uuid>` (replay returns the first response). Updates need `If-Match: <version>` (stale → 409/412).
- Roles: `/admin/**` ADMIN; `/tournaments/**`, `/templates/**` ORGANIZER; `/scorer/**` SCORER; `/viewer/**`, `/register/**`, `/auth/login|scorer/login|me` public.
- Tournament isolation: someone else's tournament or child id → **404**, never 403.

## admin-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/admin/organizers` |  |  | 200: */*: OrganizerRow[] |
| POST | `/api/v1/admin/organizers` |  | application/json: CreateOrganizerRequest | 201: */*: CreatedAccount |
| POST | `/api/v1/admin/organizers/{id}/disable` | id(p*) |  | 200: OK |
| POST | `/api/v1/admin/organizers/{id}/enable` | id(p*) |  | 200: OK |
| POST | `/api/v1/admin/organizers/{id}/reset-password` | id(p*) |  | 200: */*: CreatedAccount |

## admin-tournament-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/admin/tournaments` | ownerId(q) |  | 200: */*: AdminTournament[] |
| POST | `/api/v1/admin/tournaments/{tid}/delete` | tid(p*) | application/json: AdminDeleteRequest | 200: */*: AdminDeleteResult |

## applicant-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/tournaments/{tid}/applicants` | tid(p*), status(q) |  | 200: */*: ApplicantView[] |
| POST | `/api/v1/tournaments/{tid}/applicants/bulk-approve` | tid(p*) |  | 200: */*: BulkApproveResult |
| GET | `/api/v1/tournaments/{tid}/applicants/pool` | tid(p*) |  | 200: */*: PoolStatus |
| GET | `/api/v1/tournaments/{tid}/applicants/refunds` | tid(p*) |  | 200: */*: RefundView[] |
| GET | `/api/v1/tournaments/{tid}/applicants/replacement-list` | tid(p*) |  | 200: */*: ReplacementCandidate[] |
| GET | `/api/v1/tournaments/{tid}/applicants/{id}` | tid(p*), id(p*) |  | 200: */*: ApplicantView |
| PATCH | `/api/v1/tournaments/{tid}/applicants/{id}` | tid(p*), id(p*), If-Match(h*) | application/json: UpdateApplicantRequest | 200: */*: ApplicantView |
| POST | `/api/v1/tournaments/{tid}/applicants/{id}/approve` | tid(p*), id(p*) | application/json: ApproveRequest | 200: */*: ApplicantView |
| DELETE | `/api/v1/tournaments/{tid}/applicants/{id}/photo` | tid(p*), id(p*) |  | 200: */*: ApplicantView |
| GET | `/api/v1/tournaments/{tid}/applicants/{id}/photo` | tid(p*), id(p*) |  | 200: */*: string <byte> |
| PUT | `/api/v1/tournaments/{tid}/applicants/{id}/photo` | tid(p*), id(p*) | multipart/form-data: object | 200: */*: ApplicantView |
| PATCH | `/api/v1/tournaments/{tid}/applicants/{id}/price-group` | tid(p*), id(p*), If-Match(h*) | application/json: SetPriceGroupRequest | 200: */*: ApplicantView |
| POST | `/api/v1/tournaments/{tid}/applicants/{id}/reject` | tid(p*), id(p*) | application/json: CloseRequest | 200: */*: AlreadyRecorded |
| POST | `/api/v1/tournaments/{tid}/applicants/{id}/release` | tid(p*), id(p*) | application/json: RefundRequest | 200: */*: AlreadyRecorded |
| POST | `/api/v1/tournaments/{tid}/applicants/{id}/verify-payment` | tid(p*), id(p*) |  | 200: */*: AlreadyRecorded |
| POST | `/api/v1/tournaments/{tid}/applicants/{id}/withdraw` | tid(p*), id(p*) | application/json: RefundRequest | 200: */*: AlreadyRecorded |

## auction-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/tournaments/{tid}/auction` | tid(p*) |  | 200: */*: AuctionStateView |
| GET | `/api/v1/tournaments/{tid}/auction/history` | tid(p*), afterSeq(q), limit(q) |  | 200: */*: AuctionEventView[] |
| POST | `/api/v1/tournaments/{tid}/auction/lots/{lotId}/bids` | tid(p*), lotId(p*), If-Match(h*), Idempotency-Key(h*) | application/json: AuctionBidRequest | 200: */*: AuctionStateView |
| POST | `/api/v1/tournaments/{tid}/auction/lots/{lotId}/close` | tid(p*), lotId(p*), If-Match(h*), Idempotency-Key(h*) |  | 200: */*: AuctionCloseResult |
| POST | `/api/v1/tournaments/{tid}/auction/lots/{lotId}/undo` | tid(p*), lotId(p*), If-Match(h*) |  | 200: */*: AuctionStateView |
| POST | `/api/v1/tournaments/{tid}/auction/next` | tid(p*), If-Match(h*), Idempotency-Key(h*) |  | 200: */*: AuctionStateView |
| POST | `/api/v1/tournaments/{tid}/auction/reset` | tid(p*), If-Match(h*) | application/json: ResetAuctionRequest | 200: OK |
| POST | `/api/v1/tournaments/{tid}/auction/start` | tid(p*) |  | 200: */*: AuctionStateView |
| GET | `/api/v1/tournaments/{tid}/auction/topups` | tid(p*) |  | 200: */*: AuctionTopupActivationView[] |
| POST | `/api/v1/tournaments/{tid}/auction/topups` | tid(p*), If-Match(h*), Idempotency-Key(h*) | application/json: AuctionTopupRequest | 200: */*: AuctionStateView |

## auction-viewer-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/viewer/{code}/auction` | code(p*), afterSeq(q) |  | 200: */*: PublicAuctionView |
| GET | `/api/v1/viewer/{code}/auction/lot-photo` | code(p*) |  | 200: */*: string <byte> |
| GET | `/api/v1/viewer/{code}/squads` | code(p*) |  | 200: */*: PublicSquadView[] |

## auth-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| POST | `/api/v1/auth/change-password` |  | application/json: ChangePasswordRequest | 200: OK |
| POST | `/api/v1/auth/login` |  | application/json: LoginRequest | 200: */*: LoginResponse |
| POST | `/api/v1/auth/logout` |  |  | 200: OK |
| GET | `/api/v1/auth/me` |  |  | 200: */*: Me |
| POST | `/api/v1/auth/scorer/login` |  | application/json: LoginRequest | 200: */*: ScorerLoginResponse |

## export-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/tournaments/{tid}/exports/cards/players/{squadMemberId}.png` | tid(p*), squadMemberId(p*) |  | 200: */*: string <byte> |
| GET | `/api/v1/tournaments/{tid}/exports/cards/teams/{teamId}.png` | tid(p*), teamId(p*) |  | 200: */*: string <byte> |
| GET | `/api/v1/tournaments/{tid}/exports/jersey-orders.xlsx` | tid(p*) |  | 200: */*: string <byte> |
| GET | `/api/v1/tournaments/{tid}/exports/squads.pdf` | tid(p*) |  | 200: */*: string <byte> |
| GET | `/api/v1/tournaments/{tid}/exports/workbook.xlsx` | tid(p*) |  | 200: */*: string <byte> |

## fixture-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/tournaments/{tid}/fixtures` | tid(p*) |  | 200: */*: MatchView[] |
| POST | `/api/v1/tournaments/{tid}/fixtures/regenerate` | tid(p*) |  | 200: */*: RegenerateResult |
| PATCH | `/api/v1/tournaments/{tid}/fixtures/{matchId}` | tid(p*), matchId(p*), If-Match(h*) | application/json: MatchScheduleRequest | 200: */*: MatchView |
| POST | `/api/v1/tournaments/{tid}/fixtures/{matchId}/lineups/{teamId}` | tid(p*), matchId(p*), teamId(p*), If-Match(h*) | application/json: LineupSubmitRequest | 200: */*: LineupSubmitResult |
| GET | `/api/v1/tournaments/{tid}/fixtures/{matchId}/lineups/{teamId}/eligible-players` | tid(p*), matchId(p*), teamId(p*) |  | 200: */*: EligiblePlayerView[] |
| POST | `/api/v1/tournaments/{tid}/fixtures/{matchId}/walkover` | tid(p*), matchId(p*), If-Match(h*) | application/json: WalkoverRequest | 200: */*: MatchView |

## fixture-viewer-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/viewer/{code}/fixtures` | code(p*) |  | 200: */*: PublicFixturesView |

## public-export-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/viewer/{code}/exports/cards/players/{squadMemberId}.png` | code(p*), squadMemberId(p*) |  | 200: */*: string <byte> |
| GET | `/api/v1/viewer/{code}/exports/cards/teams/{position}.png` | code(p*), position(p*) |  | 200: */*: string <byte> |
| GET | `/api/v1/viewer/{code}/exports/squads.pdf` | code(p*) |  | 200: */*: string <byte> |

## public-standings-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/viewer/{code}/leaderboards` | code(p*) |  | 200: */*: LeaderboardsView |
| GET | `/api/v1/viewer/{code}/outlook` | code(p*) |  | 200: */*: QualificationOutlookView |
| GET | `/api/v1/viewer/{code}/standings` | code(p*) |  | 200: */*: StandingsRow[] |
| GET | `/api/v1/viewer/{code}/standings/detail` | code(p*) |  | 200: */*: StandingsDetailView |

## registration-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/register/{token}` | token(p*) |  | 200: */*: RegistrationInfo |
| POST | `/api/v1/register/{token}` | token(p*), name(q*), phone(q*), declaredBatting(q), declaredBowling(q), submittedBy(q), jerseySize(q) | multipart/form-data: object | 200: */*: RegisterResult |

## scorer-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/scorer/fixtures` |  |  | 200: */*: MatchView[] |
| GET | `/api/v1/scorer/me` |  |  | 200: */*: ScorerHome |

## scorer-scoring-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/scorer/matches/{matchId}/scoring` | matchId(p*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/abandon` | matchId(p*), If-Match(h*) | application/json: ReasonRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/balls` | matchId(p*), Idempotency-Key(h*) | application/json: BallRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/close-innings-1` | matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/corrections` | matchId(p*), Idempotency-Key(h*) | application/json: CorrectionProposeRequest | 200: */*: CorrectionRequestView |
| GET | `/api/v1/scorer/matches/{matchId}/scoring/deliveries` | matchId(p*) |  | 200: */*: DeliveryView[] |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/end-innings` | matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/repeat-bowler-confirmation` | matchId(p*), If-Match(h*) | application/json: RepeatBowlerConfirmationRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/resume` | matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| GET | `/api/v1/scorer/matches/{matchId}/scoring/roster` | matchId(p*) |  | 200: */*: RosterEntry[] |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/submit` | matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/super-over/outcome` | matchId(p*), If-Match(h*) | application/json: SuperOverOutcomeRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/super-over/start` | matchId(p*), If-Match(h*) | application/json: SuperOverStartRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/suspend` | matchId(p*), If-Match(h*) | application/json: ReasonRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/toss` | matchId(p*), If-Match(h*) | application/json: TossRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/scorer/matches/{matchId}/scoring/walkover` | matchId(p*), If-Match(h*) | application/json: WalkoverRequest | 200: */*: MatchScoringView |

## scoring-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring` | tid(p*), matchId(p*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/abandon` | tid(p*), matchId(p*), If-Match(h*) | application/json: ReasonRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/balls` | tid(p*), matchId(p*), Idempotency-Key(h*) | application/json: BallRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/close-innings-1` | tid(p*), matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/confirm` | tid(p*), matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/corrections` | tid(p*), matchId(p*), Idempotency-Key(h*) | application/json: CorrectionProposeRequest | 200: */*: CorrectionRequestView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/corrections/{id}/decide` | tid(p*), matchId(p*), id(p*) | application/json: CorrectionDecideRequest | 200: */*: CorrectionRequestView |
| GET | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/deliveries` | tid(p*), matchId(p*) |  | 200: */*: DeliveryView[] |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/end-innings` | tid(p*), matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/overs` | tid(p*), matchId(p*), If-Match(h*) | application/json: OversRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/reopen` | tid(p*), matchId(p*), If-Match(h*) | application/json: ReasonRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/reopen/winner` | tid(p*), matchId(p*), If-Match(h*) | application/json: ReplaceWinnerRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/repeat-bowler-confirmation` | tid(p*), matchId(p*), If-Match(h*) | application/json: RepeatBowlerConfirmationRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/resume` | tid(p*), matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/return` | tid(p*), matchId(p*), If-Match(h*) | application/json: ReasonRequest | 200: */*: MatchScoringView |
| GET | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/roster` | tid(p*), matchId(p*) |  | 200: */*: RosterEntry[] |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/submit` | tid(p*), matchId(p*), If-Match(h*) |  | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/super-over/outcome` | tid(p*), matchId(p*), If-Match(h*) | application/json: SuperOverOutcomeRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/super-over/start` | tid(p*), matchId(p*), If-Match(h*) | application/json: SuperOverStartRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/suspend` | tid(p*), matchId(p*), If-Match(h*) | application/json: ReasonRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/toss` | tid(p*), matchId(p*), If-Match(h*) | application/json: TossRequest | 200: */*: MatchScoringView |
| POST | `/api/v1/tournaments/{tid}/matches/{matchId}/scoring/walkover` | tid(p*), matchId(p*), If-Match(h*) | application/json: WalkoverRequest | 200: */*: MatchScoringView |

## scoring-viewer-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/viewer/{code}/matches/{matchId}/scoring` | code(p*), matchId(p*) |  | 200: */*: PublicMatchScoringView |
| GET | `/api/v1/viewer/{code}/matches/{matchId}/scoring/deliveries` | code(p*), matchId(p*) |  | 200: */*: PublicDeliveryView[] |

## squad-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/tournaments/{tid}/squads` | tid(p*) |  | 200: */*: SquadView[] |
| POST | `/api/v1/tournaments/{tid}/squads/members/{memberId}/replace` | tid(p*), memberId(p*), Idempotency-Key(h*) | application/json: SquadReplaceRequest | 200: */*: SquadReplaceResult |
| GET | `/api/v1/tournaments/{tid}/squads/members/{memberId}/replacement-candidates` | tid(p*), memberId(p*) |  | 200: */*: SquadReplacementCandidate[] |
| POST | `/api/v1/tournaments/{tid}/squads/members/{memberId}/withdraw` | tid(p*), memberId(p*) | application/json: SquadWithdrawRequest | 200: */*: SquadAlreadyRecorded |
| GET | `/api/v1/tournaments/{tid}/squads/teams/{teamId}/purse-history` | tid(p*), teamId(p*) |  | 200: */*: SquadPurseEntryView[] |

## standings-and-outlook-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/tournaments/{tid}/leaderboards` | tid(p*) |  | 200: */*: LeaderboardsView |
| GET | `/api/v1/tournaments/{tid}/outlook` | tid(p*) |  | 200: */*: QualificationOutlookView |
| GET | `/api/v1/tournaments/{tid}/standings` | tid(p*) |  | 200: */*: StandingsRow[] |
| GET | `/api/v1/tournaments/{tid}/standings/detail` | tid(p*) |  | 200: */*: StandingsDetailView |
| POST | `/api/v1/tournaments/{tid}/standings/draw` | tid(p*) | application/json: RecordDrawRequest | 200: */*: StandingsDetailView |

## template-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/templates` |  |  | 200: */*: TemplateSummary[] |
| DELETE | `/api/v1/templates/{id}` | id(p*) |  | 200: OK |
| GET | `/api/v1/templates/{id}` | id(p*) |  | 200: */*: TemplateSummary |
| PATCH | `/api/v1/templates/{id}` | id(p*) | application/json: RenameRequest | 200: */*: TemplateSummary |

## tournament-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/tournaments` | status(q) |  | 200: */*: TournamentSummary[] |
| POST | `/api/v1/tournaments` | Idempotency-Key(h*) | application/json: CreateTournamentRequest | 200: */*: TournamentDetail |
| DELETE | `/api/v1/tournaments/{tid}` | tid(p*) |  | 200: OK |
| GET | `/api/v1/tournaments/{tid}` | tid(p*) |  | 200: */*: TournamentDetail |
| PATCH | `/api/v1/tournaments/{tid}` | tid(p*) | application/json: RenameRequest | 200: */*: TournamentDetail |
| GET | `/api/v1/tournaments/{tid}/access` | tid(p*) |  | 200: */*: AccessView |
| POST | `/api/v1/tournaments/{tid}/access/scorer` | tid(p*) | application/json: ScorerCreateRequest | 201: */*: Credentials |
| POST | `/api/v1/tournaments/{tid}/access/scorer/disable` | tid(p*) |  | 200: */*: AccessView |
| POST | `/api/v1/tournaments/{tid}/access/scorer/enable` | tid(p*) |  | 200: */*: AccessView |
| POST | `/api/v1/tournaments/{tid}/access/scorer/reset-password` | tid(p*) |  | 200: */*: Credentials |
| POST | `/api/v1/tournaments/{tid}/access/viewer-code/regenerate` | tid(p*) |  | 200: */*: AccessView |
| POST | `/api/v1/tournaments/{tid}/archive` | tid(p*) |  | 200: */*: TournamentDetail |
| GET | `/api/v1/tournaments/{tid}/price-groups` | tid(p*) |  | 200: */*: PriceGroup[] |
| POST | `/api/v1/tournaments/{tid}/price-groups` | tid(p*) | application/json: PriceGroupRequest | 201: */*: PriceGroup |
| DELETE | `/api/v1/tournaments/{tid}/price-groups/{groupId}` | tid(p*), groupId(p*) |  | 200: OK |
| PATCH | `/api/v1/tournaments/{tid}/price-groups/{groupId}` | tid(p*), groupId(p*), If-Match(h*) | application/json: PriceGroupRequest | 200: */*: PriceGroup |
| GET | `/api/v1/tournaments/{tid}/progress` | tid(p*) |  | 200: */*: Progress |
| GET | `/api/v1/tournaments/{tid}/rules` | tid(p*) |  | 200: */*: RulesView |
| PUT | `/api/v1/tournaments/{tid}/rules` | tid(p*), If-Match(h*), confirmTeamRemoval(q) | application/json: Rules | 200: */*: RulesView |
| POST | `/api/v1/tournaments/{tid}/rules/preview` | tid(p*) | application/json: Rules | 200: */*: Preview |
| POST | `/api/v1/tournaments/{tid}/save-as-template` | tid(p*) | application/json: SaveRequest | 201: */*: TemplateSummary |
| GET | `/api/v1/tournaments/{tid}/teams` | tid(p*) |  | 200: */*: TeamView[] |
| PATCH | `/api/v1/tournaments/{tid}/teams/{teamId}` | tid(p*), teamId(p*), If-Match(h*) | application/json: TeamUpdateRequest | 200: */*: TeamView |
| DELETE | `/api/v1/tournaments/{tid}/teams/{teamId}/logo` | tid(p*), teamId(p*) |  | 200: */*: TeamView |
| GET | `/api/v1/tournaments/{tid}/teams/{teamId}/logo` | tid(p*), teamId(p*) |  | 200: */*: string <byte> |
| PUT | `/api/v1/tournaments/{tid}/teams/{teamId}/logo` | tid(p*), teamId(p*) | multipart/form-data: object | 200: */*: TeamView |
| POST | `/api/v1/tournaments/{tid}/unarchive` | tid(p*) |  | 200: */*: TournamentDetail |

## viewer-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| POST | `/api/v1/viewer/resolve` |  | application/json: ResolveRequest | 200: */*: Resolved |
| GET | `/api/v1/viewer/{code}` | code(p*) |  | 200: */*: PublicSummary |
| GET | `/api/v1/viewer/{code}/applicants/{id}/photo` | code(p*), id(p*) |  | 200: */*: string <byte> |
| GET | `/api/v1/viewer/{code}/teams/{position}/logo` | code(p*), position(p*) |  | 200: */*: string <byte> |

## viewer-stream-controller

| Method | Path | Params | Request body | Responses |
|---|---|---|---|---|
| GET | `/api/v1/viewer/{code}/stream` | code(p*), Last-Event-ID(h), afterSeq(q) |  | 200: text/event-stream: SseEmitter |

## Schemas

Fields marked `*` are required. Types: `Name` = another schema, `[]` = array.

### AccessView
- `registrationUrl`: string
- `scorer`: ScorerView
- `viewerCode`: string

### AdminDeleteRequest
- `confirmName`: string
- `reason`: string

### AdminDeleteResult
- `backupFile`: string
- `exportFile`: string

### AdminTournament
- `createdAt`: string <date-time>
- `id`: string <uuid>
- `name`: string
- `ownerId`: string <uuid>
- `ownerUsername`: string
- `stage`: string
- `status`: string

### AlreadyRecorded
- `alreadyRecorded`: boolean
- `applicant`: ApplicantView

### ApplicantView
- `approvedRole`: string
- `closedReason`: string
- `createdAt`: string <date-time>
- `declaredBatting`: boolean
- `declaredBowling`: boolean
- `id`: string <uuid>
- `jerseySize`: string
- `name`: string
- `phone`: string
- `photoUrl`: string
- `priceGroupId`: string <uuid>
- `status`: string
- `submittedBy`: string
- `version`: integer <int32>

### ApproveRequest
- `priceGroupId`: string <uuid>
- `role`: string

### AuctionAutomaticSale
- `applicantId`: string <uuid>
- `applicantName`: string
- `price`: integer <int32>
- `teamId`: string <uuid>
- `teamName`: string

### AuctionBidRequest
- `amount`: integer <int32>
- `teamId`: string <uuid>

### AuctionBidView
- `amount`: integer <int32>
- `bidId`: string <uuid>
- `createdAt`: string <date-time>
- `status`: string
- `teamId`: string <uuid>
- `teamName`: string

### AuctionCloseResult
- `automaticSales`: AuctionAutomaticSale[]
- `state`: AuctionStateView

### AuctionEventView
- `actorId`: string <uuid>
- `actorType`: string
- `amount`: integer <int32>
- `applicantId`: string <uuid>
- `applicantName`: string
- `at`: string <date-time>
- `lotId`: string <uuid>
- `message`: string
- `reasonCode`: string
- `round`: integer <int32>
- `seq`: integer <int64>
- `teamId`: string <uuid>
- `teamName`: string
- `type`: string

### AuctionHighestBid
- `amount`: integer <int32>
- `teamId`: string <uuid>
- `teamName`: string

### AuctionLotView
- `applicantId`: string <uuid>
- `bids`: AuctionBidView[]
- `highestBid`: AuctionHighestBid
- `lotId`: string <uuid>
- `name`: string
- `nextValidBid`: integer <int32>
- `openingPrice`: integer <int32>
- `photoUrl`: string
- `priceGroup`: string
- `role`: string

### AuctionRoleLimit
- `max`: integer <int32>
- `min`: integer <int32>

### AuctionSetProgress
- `left`: integer <int32>
- `role`: string
- `total`: integer <int32>

### AuctionStateView
- `currentRole`: string
- `lot`: AuctionLotView
- `round`: integer <int32>
- `setProgress`: AuctionSetProgress
- `status`: string
- `teams`: AuctionTeamView[]
- `topups`: AuctionTopupsView
- `version`: integer <int32>

### AuctionTeamView
- `blockedCode`: string
- `blockedMessage`: string
- `filled`: integer <int32>
- `logoUrl`: string
- `name`: string
- `pointsLeft`: integer <int32>
- `roleCounts`: map<string,integer <int32>>
- `roleLimits`: map<string,AuctionRoleLimit>
- `squadSize`: integer <int32>
- `teamId`: string <uuid>

### AuctionTopupActivationView
- `activatedAt`: string <date-time>
- `feeInr`: integer <int32>
- `points`: integer <int32>
- `round`: integer <int32>
- `seq`: integer <int32>
- `teamId`: string <uuid>
- `teamName`: string

### AuctionTopupRequest
- `teamId`: string <uuid>

### AuctionTopupsView
- `max`: integer <int32>
- `pointsPerTeam`: integer <int32>
- `used`: integer <int32>

### BallRequest
- `ballNumber`: integer <int32>
- `bowlerSquadMemberId`: string <uuid>
- `control`: string
- `dismissal`: string
- `dismissedSquadMemberId`: string <uuid>
- `nonStrikerAfter`: string <uuid>
- `nonStrikerSquadMemberId`: string <uuid>
- `runs`: integer <int32>
- `strikerAfter`: string <uuid>
- `strikerSquadMemberId`: string <uuid>

### BattingLeaderView
- `ballsFaced`: integer <int32>
- `matchLines`: PlayerMatchLine[]
- `matches`: integer <int32>
- `ones`: integer <int32>
- `playerName`: string
- `rank`: integer <int32>
- `runs`: integer <int32>
- `squadMemberId`: string <uuid>
- `strikeRate`: number <double>
- `teamName`: string
- `twos`: integer <int32>

### BowlingLeaderView
- `dots`: integer <int32>
- `economy`: number <double>
- `legalBalls`: integer <int32>
- `matchLines`: PlayerMatchLine[]
- `matches`: integer <int32>
- `noBalls`: integer <int32>
- `playerName`: string
- `rank`: integer <int32>
- `runsConceded`: integer <int32>
- `squadMemberId`: string <uuid>
- `teamName`: string
- `wickets`: integer <int32>
- `wides`: integer <int32>

### BulkApproveResult
- `approvedCount`: integer <int32>
- `skippedCount`: integer <int32>
- `verifiedCount`: integer <int32>

### ChangePasswordRequest
- `currentPassword`: string
- `newPassword`: string

### CloseRequest
- `reason`: string

### CorrectionDecideRequest
- `approve`: boolean
- `approveVoid`: boolean

### CorrectionProposeRequest
- `deliveryId`: string <uuid>
- `proposedChange`: map<string,>
- `reason`: string

### CorrectionRequestView
- `classification`: string
- `deliveryId`: string <uuid>
- `id`: string <uuid>
- `original`: map<string,>
- `proposed`: map<string,>
- `proposedBy`: string
- `reason`: string
- `requiresVoidApproval`: boolean
- `status`: string

### CreateOrganizerRequest
- `displayName`: string
- `phone`: string
- `username`: string

### CreateTournamentRequest
- `includeTeams`: boolean
- `name`: string
- `source`: Source

### CreatedAccount
- `id`: string <uuid>
- `temporaryPassword`: string
- `username`: string

### Credentials
- `temporaryPassword`: string
- `username`: string

### DeliveryView
- `ballInOver`: integer <int32>
- `control`: string
- `dismissalType`: string
- `dismissedSquadMemberId`: string <uuid>
- `enteredBy`: string
- `freeHit`: boolean
- `id`: string <uuid>
- `innings`: string
- `isLegal`: boolean
- `overNumber`: integer <int32>
- `runsBatter`: integer <int32>
- `runsExtra`: integer <int32>
- `sequence`: integer <int32>
- `voided`: boolean

### EligiblePlayerView
- `name`: string
- `photoUrl`: string
- `role`: string
- `squadMemberId`: string <uuid>

### Impact
- `auctionPoints`: integer <int64>
- `bowlersNeeded`: integer <int32>
- `knockoutMatches`: integer <int32>
- `knockoutRounds`: integer <int32>
- `leagueMatches`: integer <int32>
- `leagueRounds`: integer <int32>
- `maxTopupPointsPerTeam`: integer <int64>
- `minimumSpend`: integer <int64>
- `playoffMatches`: integer <int32>
- `requiredPool`: integer <int32>
- `rolePool`: RolePool
- `totalMatches`: integer <int32>

### LeaderboardsView
- `mostRuns`: BattingLeaderView[]
- `mostWickets`: BowlingLeaderView[]
- `mvp`: MvpLeaderView[]

### LineupSubmitRequest
- `squadMemberIds`: string <uuid>[]

### LineupSubmitResult
- `accepted`: integer <int32>
- `match`: MatchView
- `repeatBowlerNeeded`: boolean
- `requiredSize`: integer <int32>

### Lock
- `locked`: boolean
- `reason`: string

### LoginRequest
- `password`: string
- `username`: string

### LoginResponse
- `mustChangePassword`: boolean
- `user`: Me

### MatchBatterLine
- `ballsFaced`: integer <int32>
- `dismissalSummary`: string
- `ones`: integer <int32>
- `out`: boolean
- `playerName`: string
- `runs`: integer <int32>
- `squadMemberId`: string <uuid>
- `teamId`: string <uuid>
- `twos`: integer <int32>

### MatchBowlerLine
- `dots`: integer <int32>
- `legalBalls`: integer <int32>
- `noBalls`: integer <int32>
- `playerName`: string
- `runsConceded`: integer <int32>
- `squadMemberId`: string <uuid>
- `teamId`: string <uuid>
- `wickets`: integer <int32>
- `wides`: integer <int32>

### MatchScheduleRequest
- `court`: string
- `date`: string <date>
- `time`: string <time-local>

### MatchScoringView
- `battingTeamId`: string <uuid>
- `bowler`: string <uuid>
- `currentInnings`: string
- `freeHitPending`: boolean
- `matchId`: string <uuid>
- `nonStriker`: string <uuid>
- `oversLimit`: integer <int32>
- `pendingCorrection`: CorrectionRequestView
- `repeatBowlerConfirmationNeeded`: boolean
- `score`: ScoreView
- `status`: string
- `striker`: string <uuid>
- `target`: integer <int32>
- `version`: integer <int32>

### MatchTeamRef
- `name`: string
- `teamId`: string <uuid>

### MatchView
- `awayPlaceholder`: string
- `awayTeam`: MatchTeamRef
- `bye`: boolean
- `court`: string
- `date`: string <date>
- `homePlaceholder`: string
- `homeTeam`: MatchTeamRef
- `id`: string <uuid>
- `repeatBowlerTeam`: MatchTeamRef
- `round`: integer <int32>
- `slotLabel`: string
- `stage`: string
- `status`: string
- `time`: string <time-local>
- `version`: integer <int32>
- `walkoverReason`: string
- `winnerTeam`: MatchTeamRef

### Me
- `displayName`: string
- `id`: string <uuid>
- `mustChangePassword`: boolean
- `roles`: string[]
- `tournamentId`: string <uuid>
- `username`: string

### Milestones
- `auctionStartedAt`: string <date-time>
- `firstOfficialLeagueResultAt`: string <date-time>
- `firstOfficialResultAt`: string <date-time>
- `firstPaymentVerifiedAt`: string <date-time>
- `firstTossAt`: string <date-time>

### MvpLeaderView
- `dots`: integer <int32>
- `matchLines`: PlayerMatchLine[]
- `matches`: integer <int32>
- `mvpPoints`: integer <int32>
- `playerName`: string
- `rank`: integer <int32>
- `runs`: integer <int32>
- `squadMemberId`: string <uuid>
- `teamName`: string
- `wickets`: integer <int32>

### NextStep
- `label`: string
- `link`: string

### NrrMarginHint
- `chaseWithinOvers`: string
- `minWinMarginRuns`: integer <int32>
- `referenceScore`: integer <int32>

### OrganizerRow
- `displayName`: string
- `id`: string <uuid>
- `lastSignInAt`: string <date-time>
- `platformAdmin`: boolean
- `status`: string
- `tournaments`: integer <int32>
- `username`: string

### OversRequest
- `overs`: integer <int32>

### PlayerMatchLine
- `ballsFaced`: integer <int32>
- `dismissalSummary`: string
- `dots`: integer <int32>
- `legalBallsBowled`: integer <int32>
- `matchId`: string <uuid>
- `matchLabel`: string
- `mvpPoints`: integer <int32>
- `noBalls`: integer <int32>
- `ones`: integer <int32>
- `out`: boolean
- `runs`: integer <int32>
- `runsConceded`: integer <int32>
- `twos`: integer <int32>
- `wickets`: integer <int32>
- `wides`: integer <int32>

### PoolStatus
- `approvedCount`: integer <int32>
- `byRole`: map<string,RoleStatus>
- `requiredPool`: integer <int32>

### Preview
- `changes`: map<string,[]>
- `impact`: Impact
- `violations`: Violation[]
- `warnings`: Violation[]

### PriceGroup
- `id`: string <uuid>
- `name`: string
- `price`: integer <int32>
- `version`: integer <int32>

### PriceGroupRequest
- `name`: string
- `price`: integer <int32>

### Progress
- `items`: ProgressItem[]
- `nextStep`: NextStep

### ProgressItem
- `detail`: string
- `done`: boolean
- `key`: string
- `label`: string
- `link`: string

### PublicAuctionBid
- `amount`: integer <int32>
- `teamName`: string

### PublicAuctionEventView
- `amount`: integer <int32>
- `applicantName`: string
- `at`: string <date-time>
- `message`: string
- `seq`: integer <int64>
- `teamName`: string
- `type`: string

### PublicAuctionHighestBid
- `amount`: integer <int32>
- `teamName`: string

### PublicAuctionLotView
- `highestBid`: PublicAuctionHighestBid
- `name`: string
- `openingPrice`: integer <int32>
- `photoUrl`: string
- `priceGroup`: string
- `role`: string

### PublicAuctionSetProgress
- `left`: integer <int32>
- `role`: string
- `total`: integer <int32>

### PublicAuctionTeamView
- `filled`: integer <int32>
- `logoUrl`: string
- `name`: string
- `pointsLeft`: integer <int32>
- `roleCounts`: map<string,integer <int32>>
- `roleLimits`: map<string,AuctionRoleLimit>
- `squadSize`: integer <int32>

### PublicAuctionView
- `events`: PublicAuctionEventView[]
- `lastBids`: PublicAuctionBid[]
- `latestSeq`: integer <int64>
- `lot`: PublicAuctionLotView
- `round`: integer <int32>
- `setProgress`: PublicAuctionSetProgress
- `status`: string
- `teams`: PublicAuctionTeamView[]

### PublicDeliveryView
- `ballInOver`: integer <int32>
- `control`: string
- `dismissalType`: string
- `dismissedSquadMemberId`: string <uuid>
- `freeHit`: boolean
- `id`: string <uuid>
- `innings`: string
- `isLegal`: boolean
- `overNumber`: integer <int32>
- `runsBatter`: integer <int32>
- `runsExtra`: integer <int32>
- `sequence`: integer <int32>
- `voided`: boolean

### PublicFixturesView
- `matches`: PublicMatchView[]

### PublicMatchScoringView
- `awayTeamName`: string
- `battingCard`: MatchBatterLine[]
- `battingTeamId`: string <uuid>
- `battingTeamName`: string
- `bowler`: string <uuid>
- `bowlerName`: string
- `bowlingCard`: MatchBowlerLine[]
- `bowlingTeamName`: string
- `currentInnings`: string
- `freeHitPending`: boolean
- `homeTeamName`: string
- `lastSixBalls`: string[]
- `matchId`: string <uuid>
- `nonStriker`: string <uuid>
- `nonStrikerName`: string
- `oversLimit`: integer <int32>
- `score`: ScoreView
- `status`: string
- `statusMessage`: string
- `striker`: string <uuid>
- `strikerName`: string
- `target`: integer <int32>
- `topPerformer`: TopPerformer

### PublicMatchTeamRef
- `name`: string

### PublicMatchView
- `awayPlaceholder`: string
- `awayTeam`: PublicMatchTeamRef
- `bye`: boolean
- `court`: string
- `date`: string <date>
- `homePlaceholder`: string
- `homeTeam`: PublicMatchTeamRef
- `id`: string <uuid>
- `lineupSet`: boolean
- `round`: integer <int32>
- `slotLabel`: string
- `stage`: string
- `status`: string
- `time`: string <time-local>
- `walkoverReason`: string
- `winnerTeam`: PublicMatchTeamRef

### PublicSquadMemberView
- `acquiredVia`: string
- `name`: string
- `price`: integer <int32>
- `role`: string
- `shareCardPath`: string
- `status`: string

### PublicSquadView
- `logoUrl`: string
- `members`: PublicSquadMemberView[]
- `teamCardPath`: string
- `teamName`: string

### PublicSummary
- `asOf`: string <date-time>
- `basePrice`: integer <int32>
- `format`: string
- `impact`: Impact
- `minIncrement`: integer <int32>
- `oversPerSide`: integer <int32>
- `playingSide`: integer <int32>
- `playoffFormat`: string
- `purse`: integer <int32>
- `roundRobin`: string
- `squadSize`: integer <int32>
- `stage`: string
- `status`: string
- `teamCount`: integer <int32>
- `teams`: PublicTeam[]
- `tournamentName`: string

### PublicTeam
- `logoUrl`: string
- `name`: string
- `position`: integer <int32>
- `shortCode`: string

### QualificationOutlookView
- `active`: boolean
- `cutoff`: integer <int32>
- `inactiveReason`: string
- `officialMatches`: integer <int32>
- `requiredMatches`: integer <int32>
- `teams`: TeamOutlookView[]
- `totalMatches`: integer <int32>

### Range
- `max`: integer <int32>
- `min`: integer <int32>

### ReasonRequest
- `reason`: string

### RecordDrawRequest
- `orderedTeamIds`: string <uuid>[]
- `reason`: string
- `tiedGroupKey`: string

### RefundRequest
- `reason`: string
- `refundAmount`: integer <int32>

### RefundView
- `applicantId`: string <uuid>
- `applicantName`: string
- `id`: string <uuid>
- `proposedAmount`: integer <int32>
- `reasonCode`: string
- `reasonText`: string
- `recordedAmount`: integer <int32>
- `recordedAt`: string <date-time>

### RegenerateResult
- `added`: integer <int32>
- `matches`: MatchView[]
- `removed`: integer <int32>

### RegisterResult
- `applicantId`: string <uuid>
- `message`: string

### RegistrationInfo
- `photoRequired`: boolean
- `registrationFeeInr`: integer <int32>
- `tournamentName`: string

### RenameRequest
- `name`: string

### RepeatBowlerConfirmationRequest
- `confirmed`: boolean
- `overNumber`: integer <int32>

### ReplaceWinnerRequest
- `newWinnerTeamId`: string <uuid>

### ReplacementCandidate
- `declaredBatting`: boolean
- `declaredBowling`: boolean
- `eligibleRoles`: string[]
- `id`: string <uuid>
- `name`: string

### ResetAuctionRequest
- `confirmText`: string
- `reason`: string

### ResolveRequest
- `code`: string

### Resolved
- `tournamentId`: string <uuid>
- `tournamentName`: string

### RolePool
- `allRounder`: Range
- `batsman`: Range
- `bowler`: Range

### RoleStatus
- `approved`: integer <int32>
- `max`: integer <int32>
- `min`: integer <int32>

### RosterEntry
- `name`: string
- `squadMemberId`: string <uuid>
- `teamId`: string <uuid>

### Rules
- `arMax`: integer <int32>
- `arMin`: integer <int32>
- `basePrice`: integer <int32>
- `batMax`: integer <int32>
- `batMin`: integer <int32>
- `bowlMax`: integer <int32>
- `bowlMin`: integer <int32>
- `bowlingPattern`: integer <int32>[]
- `bowlingPatternType`: string (FRESH_EVERY_OVER, CUSTOM)
- `format`: string (LEAGUE, KNOCKOUT, LEAGUE_PLAYOFFS)
- `freeHit`: boolean
- `lastBatterPlaysAlone`: boolean
- `minIncrement`: integer <int32>
- `mvpPointsDot`: integer <int32>
- `mvpPointsRun`: integer <int32>
- `mvpPointsWicket`: integer <int32>
- `outlookThresholdPct`: integer <int32>
- `oversPerSide`: integer <int32>
- `photoRequired`: boolean
- `playingSide`: integer <int32>
- `playoffFormat`: string (TOP4, IPL, TOP2)
- `pointsLoss`: integer <int32>
- `pointsNoResult`: integer <int32>
- `pointsTie`: integer <int32>
- `pointsWin`: integer <int32>
- `purse`: integer <int32>
- `refundAfterAuctionStart`: string (FULL, NONE)
- `refundBeforeAuction`: string (FULL, NONE)
- `refundReleasedUnapproved`: string (FULL, NONE)
- `registrationFeeInr`: integer <int32>
- `roundRobin`: string (SINGLE, DOUBLE)
- `soloRunCounting`: string (ALL, PAIRS_ONLY)
- `squadSize`: integer <int32>
- `teamCount`: integer <int32>
- `tieBreakers`: string[]
- `tiePolicy`: string (LEAGUE_POINT_KNOCKOUT_SUPER_OVER, SUPER_OVER_ALWAYS)
- `topupFeeInr`: integer <int32>
- `topupMax`: integer <int32>
- `topupPoints`: integer <int32>

### RulesView
- `impact`: Impact
- `locks`: map<string,Lock>
- `rules`: Rules
- `version`: integer <int32>
- `warnings`: Violation[]

### SaveRequest
- `includeTeams`: boolean
- `name`: string

### ScoreView
- `legalBalls`: integer <int32>
- `runs`: integer <int32>
- `wickets`: integer <int32>

### ScorerCreateRequest
- `username`: string

### ScorerHome
- `tournamentId`: string <uuid>
- `tournamentName`: string
- `username`: string
- `viewerCode`: string

### ScorerLoginResponse
- `mustChangePassword`: boolean
- `tournamentId`: string <uuid>
- `tournamentName`: string

### ScorerView
- `status`: string
- `username`: string

### SetPriceGroupRequest
- `priceGroupId`: string <uuid>

### Source
- `id`: string <uuid>
- `type`: string

### SquadAlreadyRecorded
- `alreadyRecorded`: boolean
- `member`: SquadMemberView

### SquadBlockedRole
- `reason`: string
- `role`: string

### SquadMemberView
- `acquiredVia`: string
- `applicantId`: string <uuid>
- `jerseySize`: string
- `memberId`: string <uuid>
- `name`: string
- `price`: integer <int32>
- `replacesMemberId`: string <uuid>
- `role`: string
- `round`: integer <int32>
- `status`: string

### SquadPurseEntryView
- `at`: string <date-time>
- `kind`: string
- `points`: integer <int32>

### SquadReplaceRequest
- `applicantId`: string <uuid>
- `role`: string

### SquadReplaceResult
- `alreadyRecorded`: boolean
- `squad`: SquadView

### SquadReplacementCandidate
- `allowedRoles`: string[]
- `applicantId`: string <uuid>
- `blockedRoles`: SquadBlockedRole[]
- `declaredBatting`: boolean
- `declaredBowling`: boolean
- `name`: string

### SquadView
- `members`: SquadMemberView[]
- `pointsLeft`: integer <int32>
- `pointsStart`: integer <int32>
- `refunded`: integer <int32>
- `spent`: integer <int32>
- `teamId`: string <uuid>
- `teamName`: string
- `topups`: integer <int32>

### SquadWithdrawRequest
- `reason`: string
- `refundAmount`: integer <int32>

### SseEmitter
- `timeout`: integer <int64>

### StandingsDetailView
- `hasUnresolvedCutoffTie`: boolean
- `hasUnresolvedTie`: boolean
- `rows`: StandingsDetailedRowView[]
- `unresolvedTiedGroups`: StandingsTiedGroupView[]

### StandingsDetailedRowView
- `drawApplied`: boolean
- `logoUrl`: string
- `lost`: integer <int32>
- `noResult`: integer <int32>
- `nrr`: number <double>
- `nrrDetails`: StandingsMatchNrrView[]
- `played`: integer <int32>
- `points`: integer <int32>
- `rank`: integer <int32>
- `shortCode`: string
- `soLosses`: integer <int32>
- `soWins`: integer <int32>
- `teamId`: string <uuid>
- `teamName`: string
- `tied`: integer <int32>
- `tiedGroupKey`: string
- `woLosses`: integer <int32>
- `woWins`: integer <int32>
- `won`: integer <int32>

### StandingsMatchNrrView
- `allOutQuotaApplied`: boolean
- `ballsBowled`: number <double>
- `ballsFaced`: number <double>
- `excludedFromNrr`: boolean
- `matchId`: string <uuid>
- `opponentName`: string
- `outcomeCode`: string
- `resultType`: string
- `runsConceded`: integer <int32>
- `runsScored`: integer <int32>

### StandingsRow
- `lost`: integer <int32>
- `noResult`: integer <int32>
- `nrr`: number <double>
- `played`: integer <int32>
- `points`: integer <int32>
- `teamId`: string <uuid>
- `teamName`: string
- `tied`: integer <int32>
- `won`: integer <int32>

### StandingsTiedGroupView
- `teamIds`: string <uuid>[]
- `teamNames`: string[]
- `tiedGroupKey`: string

### SuperOverOutcomeRequest
- `roundNumber`: integer <int32>
- `tiedAgain`: boolean
- `winnerTeamId`: string <uuid>

### SuperOverStartRequest
- `teamABatters`: string <uuid>[]
- `teamABowler`: string <uuid>
- `teamBBatters`: string <uuid>[]
- `teamBBowler`: string <uuid>

### TeamOutlookView
- `currentPoints`: integer <int32>
- `dependencies`: string[]
- `maxPossiblePoints`: integer <int32>
- `mayComeDownToNrr`: boolean
- `nrrMarginHint`: NrrMarginHint
- `remainingMatches`: integer <int32>
- `shortCode`: string
- `status`: string
- `statusLabel`: string
- `summary`: string
- `teamId`: string <uuid>
- `teamName`: string
- `winsNeededToGuarantee`: integer <int32>

### TeamUpdateRequest
- `name`: string
- `shortCode`: string

### TeamView
- `id`: string <uuid>
- `logoUrl`: string
- `name`: string
- `position`: integer <int32>
- `shortCode`: string
- `version`: integer <int32>

### TemplateSummary
- `id`: string <uuid>
- `includesTeams`: boolean
- `name`: string
- `summary`: string
- `updatedAt`: string <date-time>

### TopPerformer
- `dots`: integer <int32>
- `mvpPoints`: integer <int32>
- `playerName`: string
- `runs`: integer <int32>
- `squadMemberId`: string <uuid>
- `teamId`: string <uuid>
- `teamName`: string
- `wickets`: integer <int32>

### TossRequest
- `decision`: string
- `wonByTeamId`: string <uuid>

### TournamentDetail
- `createdAt`: string <date-time>
- `id`: string <uuid>
- `milestones`: Milestones
- `name`: string
- `stage`: string
- `status`: string
- `version`: integer <int32>

### TournamentSummary
- `id`: string <uuid>
- `name`: string
- `nextStep`: NextStep
- `stage`: string
- `status`: string

### UpdateApplicantRequest
- `declaredBatting`: boolean
- `declaredBowling`: boolean
- `jerseySize`: string
- `name`: string
- `phone`: string

### Violation
- `code`: string
- `field`: string
- `message`: string
- `params`: map<string,>

### WalkoverRequest
- `presentTeamId`: string <uuid>
- `reason`: string
