import type { components } from './generated/api-types';

// Thin fetch wrapper: sends the CSRF header and turns Problem Details into ApiError.

export type Violation = components['schemas']['Violation'];

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public violations: Violation[] = [],
    public body: Record<string, unknown> = {},
  ) {
    super(message);
  }
}

function csrfToken(): string | undefined {
  const c = document.cookie.split('; ').find((x) => x.startsWith('XSRF-TOKEN='));
  return c ? decodeURIComponent(c.substring('XSRF-TOKEN='.length)) : undefined;
}

function parseJson(text: string): Record<string, unknown> {
  if (!text) return {};
  try {
    return JSON.parse(text) as Record<string, unknown>;
  } catch {
    return {};
  }
}

export async function api<T>(
  path: string,
  options: { method?: string; body?: unknown; headers?: Record<string, string> } = {},
): Promise<T> {
  const method = options.method ?? 'GET';
  const headers: Record<string, string> = { Accept: 'application/json', ...options.headers };
  if (options.body !== undefined) headers['Content-Type'] = 'application/json';
  if (method !== 'GET') {
    if (!csrfToken()) await fetch('/api/v1/auth/me', { credentials: 'same-origin' });
    const token = csrfToken();
    if (token) headers['X-XSRF-TOKEN'] = token;
  }
  const res = await fetch(path, {
    method,
    headers,
    credentials: 'same-origin',
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  });
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  const data = parseJson(text);
  if (res.status === 401 && !path.startsWith('/api/v1/auth/') && !path.startsWith('/api/v1/viewer/')) {
    // Session ended (signed out elsewhere, password reset): go to sign-in instead of showing errors.
    window.location.assign('/login');
  }
  if (!res.ok) {
    throw new ApiError(
      res.status,
      String(data.code ?? 'ERROR'),
      String(data.detail ?? 'Something went wrong. Please try again.'),
      (data.violations as Violation[]) ?? [],
      data,
    );
  }
  return data as T;
}

export const newKey = (): string => {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
    const bytes = crypto.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === 'x' ? r : (r & 0x3) | 0x8).toString(16);
  });
};

/** Multipart upload with the CSRF header (used for logos, applicant photos, and Excel imports). */
export async function upload<T>(path: string, file: File, method: 'PUT' | 'POST' = 'PUT'): Promise<T> {
  if (!csrfToken()) await fetch('/api/v1/auth/me', { credentials: 'same-origin' });
  const form = new FormData();
  form.append('file', file);
  const res = await fetch(path, {
    method,
    body: form,
    credentials: 'same-origin',
    headers: { 'X-XSRF-TOKEN': csrfToken() ?? '', Accept: 'application/json' },
  });
  if (res.status === 401) {
    window.location.assign('/login');
  }
  if (res.status === 204) return undefined as T;
  const data = parseJson(await res.text());
  if (!res.ok) {
    throw new ApiError(
      res.status,
      String(data.code ?? 'ERROR'),
      String(data.detail ?? 'Upload failed. Please try again.'),
      (data.violations as Violation[]) ?? [],
      data,
    );
  }
  return data as T;
}

/** Public multipart POST with text fields and an optional file (module 2's registration form). No session. */
export async function submitMultipart<T>(path: string, fields: Record<string, string>, file?: File | null): Promise<T> {
  const form = new FormData();
  Object.entries(fields).forEach(([k, v]) => form.append(k, v));
  if (file) form.append('photo', file);
  const res = await fetch(path, { method: 'POST', body: form, credentials: 'same-origin', headers: { Accept: 'application/json' } });
  const data = parseJson(await res.text());
  if (!res.ok) throw new ApiError(res.status, String(data.code ?? 'ERROR'), String(data.detail ?? 'Something went wrong.'), [], data);
  return data as T;
}

// ---- API types: generated from the server's OpenAPI contract (web/openapi.json -> src/generated/api-types.ts) ----
// Don't hand-write API shapes here; change the Java records, then regenerate (see ApiContractIT).


type Schemas = components['schemas'];

export type Me = Schemas['Me'];
export type NextStep = Schemas['NextStep'];
export type TournamentSummary = Schemas['TournamentSummary'];
export type TournamentDetail = Schemas['TournamentDetail'];
export type Rules = Schemas['Rules'] & { requireOrganizerResultApproval?: boolean };
export type RuleValue = number | string | boolean | number[] | string[] | null;
export type Impact = Schemas['Impact'];
export type Lock = Schemas['Lock'];
export type RulesView = Schemas['RulesView'];
export type Preview = Schemas['Preview'];
export type Team = Schemas['TeamView'] & { ownerName?: string | null; ownerPhotoUrl?: string | null };
export type PriceGroup = Schemas['PriceGroup'];
export type TemplateSummary = Schemas['TemplateSummary'];
export type Credentials = Schemas['Credentials'];
export type ActionLink = Schemas['ActionLink'];
export type ActionInfo = Schemas['ActionInfo'];
export type ResetRequestRow = Schemas['ResetRequestRow'];
export type Access = Schemas['AccessView'];
export type PublicSummary = Schemas['PublicSummary'];
export type OrganizerRow = Schemas['OrganizerRow'];
export type AdminTournament = Schemas['AdminTournament'];

// ---- module 2: registration and payments ----
export type RegistrationInfo = Schemas['RegistrationInfo'];
export type RegisterResult = Schemas['RegisterResult'] & { statusToken?: string };
export type RegistrationStatus = {
  playerName: string;
  status: string;
  statusLabel: string;
  message: string;
  registrationFeeInr: number;
  declaredBatting: boolean;
  declaredBowling: boolean;
  jerseySize: string;
  submittedAt: string;
  paymentVerifiedAt?: string | null;
  approvedAt?: string | null;
};
export type Applicant = Schemas['ApplicantView'];
export type BulkApproveResult = Schemas['BulkApproveResult'];
export type AlreadyRecorded = Schemas['AlreadyRecorded'];
export type PoolStatus = Schemas['PoolStatus'];
export type ReplacementCandidate = Schemas['ReplacementCandidate'];
export type RefundView = Schemas['RefundView'];

// ---- module 3: auction and squads ----
export type AuctionStateView = Schemas['AuctionStateView'] & { unsoldApplicantIds?: string[] };
export type AuctionTeamView = Schemas['AuctionTeamView'];
export type AuctionEventView = Schemas['AuctionEventView'];
export type AuctionCloseResult = Schemas['AuctionCloseResult'];
export type PublicAuctionView = Schemas['PublicAuctionView'];
export type PublicSquadMemberView = Schemas['PublicSquadMemberView'] & { photoUrl?: string | null };
export type PublicSquadView = Omit<Schemas['PublicSquadView'], 'members'> & { members: PublicSquadMemberView[] };
export type SquadMemberView = Schemas['SquadMemberView'] & { photoUrl?: string | null };
export type SquadView = Omit<Schemas['SquadView'], 'members'> & { members: SquadMemberView[] };
export type SquadPurseEntryView = Schemas['SquadPurseEntryView'];
export type SquadReplacementCandidate = Schemas['SquadReplacementCandidate'];
export type SquadAlreadyRecorded = Schemas['SquadAlreadyRecorded'];
export type SquadReplaceResult = Schemas['SquadReplaceResult'];

// ---- module 4: fixtures and lineups ----
export type MatchView = Omit<Schemas['MatchView'], 'manOfTheMatch'> & {
  matchOrder?: number | null;
  rescheduled?: boolean;
  rescheduleReason?: string | null;
  manOfTheMatch?: PublicManOfTheMatch | null;
};
export type RegenerateResult = Schemas['RegenerateResult'];
export type EligiblePlayerView = Schemas['EligiblePlayerView'];
export type LineupSubmitResult = Schemas['LineupSubmitResult'];
export type PublicManOfTheMatch = {
  playerName: string;
  teamName: string;
  mvpPoints: number;
  runs: number;
  wickets: number;
  dots: number;
  manual?: boolean;
  photoUrl?: string | null;
};
export type PublicMatchView = Schemas['PublicMatchView'] & {
  manOfTheMatch?: PublicManOfTheMatch | null;
};
export type PublicFixturesView = Omit<Schemas['PublicFixturesView'], 'matches'> & {
  matches: PublicMatchView[];
};

// ---- module 5: scoring and corrections ----
export type TopPerformer = Schemas['TopPerformer'] & { manual?: boolean; photoUrl?: string | null };
export type MatchScoringView = Omit<Schemas['MatchScoringView'], 'topPerformer' | 'battingCard' | 'bowlingCard'> & {
  manOfTheMatchOverrideId?: string | null;
  topPerformer?: TopPerformer | null;
  battingCard?: PublicMatchScoringView['battingCard'];
  bowlingCard?: PublicMatchScoringView['bowlingCard'];
  tossWonByTeamName?: string | null;
  tossDecision?: string | null;
};
export type PublicMatchScoringView = Omit<Schemas['PublicMatchScoringView'], 'topPerformer'> & {
  topPerformer?: TopPerformer | null;
  tossWonByTeamName?: string | null;
  tossDecision?: string | null;
};
export type CorrectionRequestView = Schemas['CorrectionRequestView'];
export type DeliveryView = Omit<Schemas['DeliveryView'], 'fielderSquadMemberId' | 'strikerSquadMemberId'> & {
  fielderSquadMemberId?: string | null;
  strikerSquadMemberId?: string | null;
};
export type StandingsRow = Schemas['StandingsRow'];

// ---- module 6: viewer portal, standings, outlook, leaderboards ----
export type StandingsDetailView = Schemas['StandingsDetailView'];
export type StandingsDetailedRowView = Schemas['StandingsDetailedRowView'];
export type StandingsTiedGroupView = Schemas['StandingsTiedGroupView'];
export type QualificationOutlookView = Schemas['QualificationOutlookView'];
export type TeamOutlookView = Schemas['TeamOutlookView'];
export type LeaderboardsView = Omit<Schemas['LeaderboardsView'], 'fielding' | 'mostRuns' | 'mostWickets' | 'mvp'> & {
  mostRuns: Array<Omit<Schemas['LeaderboardsView']['mostRuns'][number], 'photoUrl'> & { fours?: number; runningFours?: number; photoUrl?: string | null }>;
  mostWickets: Array<Omit<Schemas['LeaderboardsView']['mostWickets'][number], 'photoUrl'> & { photoUrl?: string | null }>;
  mvp: Array<Omit<Schemas['LeaderboardsView']['mvp'][number], 'photoUrl'> & { photoUrl?: string | null }>;
  fielding?: Array<{ playerName: string; teamName: string; catches: number; stumpings: number; caughtAndBowled: number; dismissals: number; photoUrl?: string | null }>;
};
export type PlayerMatchLine = Schemas['PlayerMatchLine'];

export type TournamentOwner = {
  id: string;
  name: string;
  photoUrl: string | null;
};

export type PublicCaptainDrawPick = {
  owner: string;
  ownerPhotoUrl?: string | null;
  teamName: string | null;
  shortCode: string | null;
  logoUrl: string | null;
  captainName: string | null;
  captainPhotoUrl: string | null;
};

export type PublicCaptainDraw = {
  version: number;
  stage: 'SETUP' | 'OWNER' | 'TEAM' | 'CAPTAIN' | 'REVEAL' | 'COMPLETE';
  manual: boolean;
  remainingOwners: number;
  remainingTeams: number;
  remainingCaptains: number;
  current: PublicCaptainDrawPick | null;
  saved: PublicCaptainDrawPick[];
};
