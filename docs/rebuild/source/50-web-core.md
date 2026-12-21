# Frontend source: web/src core (App, api, components, styles, shared)

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/App.tsx` | 105 |
| `web/src/api.ts` | 163 |
| `web/src/shared/ui/components.tsx` | 85 |
| `web/src/main.tsx` | 25 |
| `web/src/shared/labels.ts` | 13 |
| `web/src/shared/useAction.ts` | 28 |
| `web/src/shared/styles.css` | 1094 |
| `web/src/vite-env.d.ts` | 1 |

<!-- FILE: web/src/App.tsx -->
### `web/src/App.tsx`
```tsx
import { lazy, Suspense, type ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { useMe } from './features/auth/useMe';

const lazyNamed = <T extends Record<string, React.ComponentType<any>>, K extends keyof T>(
  loader: () => Promise<T>,
  name: K,
) => lazy(() => loader().then((m) => ({ default: m[name] })));

const LoginPage = lazyNamed(() => import('./features/auth/LoginPage'), 'LoginPage');
const ChangePasswordPage = lazyNamed(() => import('./features/auth/ChangePasswordPage'), 'ChangePasswordPage');
const TournamentsPage = lazyNamed(() => import('./features/tournaments/TournamentsPage'), 'TournamentsPage');
const TournamentLayout = lazyNamed(() => import('./features/tournaments/TournamentLayout'), 'TournamentLayout');
const TemplatesPage = lazyNamed(() => import('./features/tournaments/TemplatesPage'), 'TemplatesPage');
const AdminPage = lazyNamed(() => import('./features/admin/AdminPage'), 'AdminPage');
const SetupPage = lazyNamed(() => import('./features/setup/SetupPage'), 'SetupPage');
const TeamsPage = lazyNamed(() => import('./features/teams/TeamsPage'), 'TeamsPage');
const AccessPage = lazyNamed(() => import('./features/access/AccessPage'), 'AccessPage');
const ApplicantsPage = lazyNamed(() => import('./features/applicants/ApplicantsPage'), 'ApplicantsPage');
const RegistrationFormPage = lazyNamed(() => import('./features/applicants/RegistrationFormPage'), 'RegistrationFormPage');
const ScorerHomePage = lazyNamed(() => import('./features/scoring/ScorerHomePage'), 'ScorerHomePage');
const AuctionControlPage = lazyNamed(() => import('./features/auction/AuctionControlPage'), 'AuctionControlPage');
const AuctionHistoryPage = lazyNamed(() => import('./features/auction/AuctionHistoryPage'), 'AuctionHistoryPage');
const SquadsPage = lazyNamed(() => import('./features/auction/SquadsPage'), 'SquadsPage');
const ViewerAuctionPage = lazyNamed(() => import('./features/auction/ViewerAuctionPage'), 'ViewerAuctionPage');
const BigScreenPage = lazyNamed(() => import('./features/auction/BigScreenPage'), 'BigScreenPage');
const FixturesPage = lazyNamed(() => import('./features/fixtures/FixturesPage'), 'FixturesPage');
const LineupPickerPage = lazyNamed(() => import('./features/fixtures/LineupPickerPage'), 'LineupPickerPage');
const PublicFixturesPage = lazyNamed(() => import('./features/fixtures/PublicFixturesPage'), 'PublicFixturesPage');
const LiveScoringPage = lazyNamed(() => import('./features/scoring/LiveScoringPage'), 'LiveScoringPage');
const CorrectionReviewPage = lazyNamed(() => import('./features/scoring/CorrectionReviewPage'), 'CorrectionReviewPage');
const PublicScorecardPage = lazyNamed(() => import('./features/scoring/PublicScorecardPage'), 'PublicScorecardPage');
const StandingsPage = lazyNamed(() => import('./features/standings/StandingsPage'), 'StandingsPage');
const PublicStandingsPage = lazyNamed(() => import('./features/standings/PublicStandingsPage'), 'PublicStandingsPage');
const LeaderboardsPage = lazyNamed(() => import('./features/standings/LeaderboardsPage'), 'LeaderboardsPage');
const PublicLeaderboardsPage = lazyNamed(() => import('./features/standings/PublicLeaderboardsPage'), 'PublicLeaderboardsPage');
const ExportsPage = lazyNamed(() => import('./features/exports/ExportsPage'), 'ExportsPage');
const PublicExportsPage = lazyNamed(() => import('./features/exports/PublicExportsPage'), 'PublicExportsPage');
const ViewerLayout = lazyNamed(() => import('./features/viewer/ViewerLayout'), 'ViewerLayout');
const ViewerEntryPage = lazyNamed(() => import('./features/viewer/ViewerEntryPage'), 'ViewerEntryPage');
const ViewerOverviewPage = lazyNamed(() => import('./features/viewer/ViewerOverviewPage'), 'ViewerOverviewPage');
const PublicSquadsPage = lazyNamed(() => import('./features/viewer/PublicSquadsPage'), 'PublicSquadsPage');

/** Organizer screens: signed in, password already changed. */
function RequireOrganizer({ children }: { children: ReactNode }) {
  const me = useMe();
  const location = useLocation();
  if (me.isLoading) return <p className="page muted">Loading…</p>;
  if (!me.data) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  if (me.data.mustChangePassword) return <Navigate to="/change-password" replace />;
  if (me.data.roles.includes('SCORER')) return <Navigate to="/scorer" replace />;
  return <>{children}</>;
}

export function App() {
  return (
    <>
      <a className="skip-link" href="#main-content">Skip to main content</a>
      <div id="main-content" tabIndex={-1}>
        <Suspense fallback={<p className="page muted">Loading…</p>}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/change-password" element={<ChangePasswordPage />} />
            <Route path="/v" element={<ViewerEntryPage />} />
            <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
            <Route path="/v/:code" element={<ViewerLayout />}>
              <Route index element={<ViewerOverviewPage />} />
              <Route path="auction" element={<ViewerAuctionPage />} />
              <Route path="squads" element={<PublicSquadsPage />} />
              <Route path="fixtures" element={<PublicFixturesPage />} />
              <Route path="standings" element={<PublicStandingsPage />} />
              <Route path="leaderboards" element={<PublicLeaderboardsPage />} />
              <Route path="exports" element={<PublicExportsPage />} />
              <Route path="matches/:matchId" element={<PublicScorecardPage />} />
            </Route>
            <Route path="/r/:token" element={<RegistrationFormPage />} />
            <Route path="/" element={<RequireOrganizer><TournamentsPage /></RequireOrganizer>} />
            <Route path="/admin" element={<RequireOrganizer><AdminPage /></RequireOrganizer>} />
            <Route path="/templates" element={<RequireOrganizer><TemplatesPage /></RequireOrganizer>} />
            <Route path="/scorer" element={<ScorerHomePage />} />
            <Route path="/scorer/matches/:matchId/scoring" element={<LiveScoringPage scope="scorer" />} />
            <Route path="/t/:tid" element={<RequireOrganizer><TournamentLayout /></RequireOrganizer>}>
              <Route index element={<Navigate to="setup" replace />} />
              <Route path="setup" element={<SetupPage />} />
              <Route path="teams" element={<TeamsPage />} />
              <Route path="applicants" element={<ApplicantsPage />} />
              <Route path="access" element={<AccessPage />} />
              <Route path="auction" element={<AuctionControlPage />} />
              <Route path="auction-history" element={<AuctionHistoryPage />} />
              <Route path="squads" element={<SquadsPage />} />
              <Route path="fixtures" element={<FixturesPage />} />
              <Route path="fixtures/:matchId/lineup/:teamId" element={<LineupPickerPage />} />
              <Route path="matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
              <Route path="matches/:matchId/corrections" element={<CorrectionReviewPage />} />
              <Route path="standings" element={<StandingsPage />} />
              <Route path="leaderboards" element={<LeaderboardsPage />} />
              <Route path="exports" element={<ExportsPage />} />
            </Route>
            <Route path="*" element={<main className="page"><h1>Page not found</h1><a href="/">Go home</a></main>} />
          </Routes>
        </Suspense>
      </div>
    </>
  );
}
```

<!-- FILE: web/src/api.ts -->
### `web/src/api.ts`
```ts
import type { components } from './api-types';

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
  const data = text ? (JSON.parse(text) as Record<string, unknown>) : {};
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

export const newKey = (): string => crypto.randomUUID();

/** Multipart upload with the CSRF header (used for logos and applicant photos). */
export async function upload<T>(path: string, file: File): Promise<T> {
  if (!csrfToken()) await fetch('/api/v1/auth/me', { credentials: 'same-origin' });
  const form = new FormData();
  form.append('file', file);
  const res = await fetch(path, {
    method: 'PUT',
    body: form,
    credentials: 'same-origin',
    headers: { 'X-XSRF-TOKEN': csrfToken() ?? '', Accept: 'application/json' },
  });
  const data = (await res.json()) as Record<string, unknown>;
  if (!res.ok) throw new ApiError(res.status, String(data.code), String(data.detail), [], data);
  return data as T;
}

/** Public multipart POST with text fields and an optional file (module 2's registration form). No session. */
export async function submitMultipart<T>(path: string, fields: Record<string, string>, file?: File | null): Promise<T> {
  const form = new FormData();
  Object.entries(fields).forEach(([k, v]) => form.append(k, v));
  if (file) form.append('photo', file);
  const res = await fetch(path, { method: 'POST', body: form, credentials: 'same-origin', headers: { Accept: 'application/json' } });
  const text = await res.text();
  const data = (text ? JSON.parse(text) : {}) as Record<string, unknown>;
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
export type Rules = Schemas['Rules'];
export type RuleValue = number | string | boolean | number[] | string[] | null;
export type Impact = Schemas['Impact'];
export type Lock = Schemas['Lock'];
export type RulesView = Schemas['RulesView'];
export type Preview = Schemas['Preview'];
export type Team = Schemas['TeamView'];
export type PriceGroup = Schemas['PriceGroup'];
export type TemplateSummary = Schemas['TemplateSummary'];
export type Credentials = Schemas['Credentials'];
export type Access = Schemas['AccessView'];
export type PublicSummary = Schemas['PublicSummary'];
export type OrganizerRow = Schemas['OrganizerRow'];
export type AdminTournament = Schemas['AdminTournament'];

// ---- module 2: registration and payments ----
export type RegistrationInfo = Schemas['RegistrationInfo'];
export type RegisterResult = Schemas['RegisterResult'];
export type Applicant = Schemas['ApplicantView'];
export type BulkApproveResult = Schemas['BulkApproveResult'];
export type AlreadyRecorded = Schemas['AlreadyRecorded'];
export type PoolStatus = Schemas['PoolStatus'];
export type ReplacementCandidate = Schemas['ReplacementCandidate'];
export type RefundView = Schemas['RefundView'];

// ---- module 3: auction and squads ----
export type AuctionStateView = Schemas['AuctionStateView'];
export type AuctionTeamView = Schemas['AuctionTeamView'];
export type AuctionEventView = Schemas['AuctionEventView'];
export type AuctionCloseResult = Schemas['AuctionCloseResult'];
export type PublicAuctionView = Schemas['PublicAuctionView'];
export type PublicSquadView = Schemas['PublicSquadView'];
export type SquadView = Schemas['SquadView'];
export type SquadMemberView = Schemas['SquadMemberView'];
export type SquadPurseEntryView = Schemas['SquadPurseEntryView'];
export type SquadReplacementCandidate = Schemas['SquadReplacementCandidate'];
export type SquadAlreadyRecorded = Schemas['SquadAlreadyRecorded'];
export type SquadReplaceResult = Schemas['SquadReplaceResult'];

// ---- module 4: fixtures and lineups ----
export type MatchView = Schemas['MatchView'];
export type RegenerateResult = Schemas['RegenerateResult'];
export type EligiblePlayerView = Schemas['EligiblePlayerView'];
export type LineupSubmitResult = Schemas['LineupSubmitResult'];
export type PublicMatchView = Schemas['PublicMatchView'];
export type PublicFixturesView = Schemas['PublicFixturesView'];

// ---- module 5: scoring and corrections ----
export type MatchScoringView = Schemas['MatchScoringView'];
export type PublicMatchScoringView = Schemas['PublicMatchScoringView'];
export type CorrectionRequestView = Schemas['CorrectionRequestView'];
export type DeliveryView = Schemas['DeliveryView'];
export type StandingsRow = Schemas['StandingsRow'];

// ---- module 6: viewer portal, standings, outlook, leaderboards ----
export type StandingsDetailView = Schemas['StandingsDetailView'];
export type StandingsDetailedRowView = Schemas['StandingsDetailedRowView'];
export type StandingsTiedGroupView = Schemas['StandingsTiedGroupView'];
export type QualificationOutlookView = Schemas['QualificationOutlookView'];
export type TeamOutlookView = Schemas['TeamOutlookView'];
export type LeaderboardsView = Schemas['LeaderboardsView'];
export type PlayerMatchLine = Schemas['PlayerMatchLine'];
export type TopPerformer = Schemas['TopPerformer'];
```

<!-- FILE: web/src/shared/ui/components.tsx -->
### `web/src/shared/ui/components.tsx`
```tsx
import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { api, type Credentials } from './api';

/** Stadium-broadcast brand crest + wordmark. */
export function BrandMark({ subtitle }: { subtitle?: string }) {
  return (
    <span className="brand-mark">
      <span className="brand-crest" aria-hidden>
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
          <path d="M12 2L4 6v6c0 5 3.4 9.3 8 10 4.6-.7 8-5 8-10V6l-8-4z" />
          <path d="M9 12l2 2 4-4" />
        </svg>
      </span>
      <span>
        <span className="brand-wordmark">Boli<span>Bazz</span></span>
        {subtitle && <span className="muted" style={{ display: 'block', fontSize: '0.72rem', lineHeight: 1.1 }}>{subtitle}</span>}
      </span>
    </span>
  );
}

/** Sign-out button shared between organizer shell and scorer home. */
export function SignOutButton() {
  const qc = useQueryClient();
  const navigate = useNavigate();
  return (
    <button
      className="secondary sm"
      onClick={async () => {
        await api('/api/v1/auth/logout', { method: 'POST' });
        qc.clear();
        navigate('/login');
      }}
    >
      Sign out
    </button>
  );
}

/** A one-time password shown once, with Copy and WhatsApp share (LLD S3, S9). */
export function TempPassword({ creds, onDone }: { creds: Credentials; onDone: () => void }) {
  const [copied, setCopied] = useState(false);
  const share = `BoliBazz sign-in\nUsername: ${creds.username}\nTemporary password: ${creds.temporaryPassword}\n${location.origin}/login`;
  return (
    <div className="card card-elevated" role="dialog" aria-label="Temporary password" style={{ borderColor: 'rgba(251, 191, 36, 0.45)' }}>
      <div className="card-header">
        <div>
          <div className="eyebrow" style={{ color: 'var(--gold)' }}>One-time credentials</div>
          <p style={{ margin: '0.2rem 0 0' }}>
            <strong>{creds.username}</strong>: temporary password (shown once)
          </p>
        </div>
        <span className="status-pill warn">Shown once</span>
      </div>
      <div style={{ marginBottom: '0.85rem' }}>
        <p className="code" style={{ margin: 0 }}>{creds.temporaryPassword}</p>
      </div>
      <div className="btn-row">
        <button
          onClick={() => {
            navigator.clipboard.writeText(share);
            setCopied(true);
            setTimeout(() => setCopied(false), 2000);
          }}
        >
          {copied ? 'Copied!' : 'Copy'}
        </button>
        <a className="button secondary" href={`https://wa.me/?text=${encodeURIComponent(share)}`} target="_blank" rel="noreferrer">
          Share on WhatsApp
        </a>
        <button className="secondary" onClick={onDone}>Done</button>
      </div>
    </div>
  );
}

export function TeamBadge({ shortCode, logoUrl, size = 'md' }: { shortCode: string; logoUrl: string | null; size?: 'sm' | 'md' }) {
  const cls = size === 'sm' ? 'badge sm' : 'badge';
  const dim = size === 'sm' ? 32 : 44;
  return logoUrl
    ? <img className={cls} src={logoUrl} alt="" width={dim} height={dim} />
    : <span className={cls} aria-hidden>{shortCode}</span>;
}
```

<!-- FILE: web/src/main.tsx -->
### `web/src/main.tsx`
```tsx
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import './styles.css';

const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: false, refetchOnWindowFocus: false, staleTime: 30_000 } },
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <App />
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
);

// PWA: installable app with an offline shell. Production builds only, so `npm run dev` is never cached.
if ('serviceWorker' in navigator && import.meta.env.PROD) {
  window.addEventListener('load', () => navigator.serviceWorker.register('/sw.js'));
}
```

<!-- FILE: web/src/shared/labels.ts -->
### `web/src/shared/labels.ts`
```ts
/** Shared domain labels used across multiple features. */

export const ROLE_LABEL: Record<string, string> = {
  BATSMAN: 'Batsman',
  BOWLER: 'Bowler',
  ALL_ROUNDER: 'All-rounder',
};

export const FORMAT_LABEL: Record<string, string> = {
  LEAGUE: 'League',
  KNOCKOUT: 'Knockout',
  LEAGUE_PLAYOFFS: 'League plus playoffs',
};
```

<!-- FILE: web/src/shared/useAction.ts -->
### `web/src/shared/useAction.ts`
```ts
import { useCallback, useState } from 'react';
import { ApiError } from '../api';

/**
 * Shared state/error wrapper for imperative API mutations (with optimistic-concurrency
 * `If-Match` / `Idempotency-Key` headers handled by the caller via `api()`).
 */
export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const run = useCallback(async <T>(fn: () => Promise<T>, onOk?: (result: T) => void): Promise<T | null> => {
    setBusy(true);
    setError(null);
    try {
      const result = await fn();
      onOk?.(result);
      return result;
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
      return null;
    } finally {
      setBusy(false);
    }
  }, []);

  return { busy, error, setError, run };
}
```

<!-- FILE: web/src/shared/styles.css -->
### `web/src/shared/styles.css`
```css
/* BoliBazz design system: calm match-day controls, vivid score moments. */

:root {
  --bg: #09120f;
  --card: #101c18;
  --card-2: #17251f;
  --card-elevated: #1c2d25;
  --glass-blur: blur(10px);
  --ink: #f2f7f3;
  --muted: #a8b8af;
  --line: rgba(176, 201, 185, 0.15);
  --line-strong: rgba(69, 190, 131, 0.34);

  --green: #168657;
  --green-2: #43c889;
  --emerald: #70d6a1;
  --cyan: #78c4c2;
  --cyan-bg: rgba(120, 196, 194, 0.12);
  --green-bg: rgba(67, 200, 137, 0.14);

  --red: #ef4444;
  --red-bg: rgba(239, 68, 68, 0.14);

  --amber: #d99b36;
  --gold: #f0c467;
  --amber-bg: rgba(217, 155, 54, 0.14);

  --ring: #f0c467;
  --glow: rgba(67, 200, 137, 0.2);
  --glow-cyan: rgba(120, 196, 194, 0.16);
  --glow-gold: rgba(240, 196, 103, 0.18);
  --on-accent: #07150e;

  --space-1: 0.35rem;
  --space-2: 0.65rem;
  --space-3: 1rem;
  --space-4: 1.5rem;
  --content-width: 1200px;
  --page-gutter: clamp(1rem, 3vw, 2.25rem);
  --surface-shadow: 0 8px 24px rgba(0, 0, 0, 0.22);

  --font-sans: 'Inter', system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;
  --font-display: 'Barlow Condensed', 'Inter', system-ui, sans-serif;
  --font-mono: 'JetBrains Mono', ui-monospace, Menlo, Consolas, monospace;

  font-family: var(--font-sans);
  color: var(--ink);
  background: var(--bg);
  line-height: 1.5;
  -webkit-font-smoothing: antialiased;
  color-scheme: dark;
}

* { box-sizing: border-box; }

body {
  margin: 0;
  min-height: 100vh;
  background-color: var(--bg);
  background-image:
    radial-gradient(80% 360px at 50% -160px, rgba(67, 200, 137, 0.12), transparent 72%),
    radial-gradient(55% 300px at 100% 18%, rgba(217, 155, 54, 0.045), transparent 70%);
  background-attachment: fixed;
}

a {
  color: var(--green-2);
  text-underline-offset: 3px;
  transition: color 150ms ease;
}
a:hover { color: var(--emerald); }

h1, h2, h3 {
  font-family: var(--font-display);
  letter-spacing: 0.01em;
  line-height: 1.15;
}

h1 {
  font-size: clamp(1.7rem, 2.7vw, 2.35rem);
  font-weight: 800;
  margin: 0.2rem 0 1rem;
  text-transform: uppercase;
}

h2 {
  font-size: 1.35rem;
  font-weight: 700;
  margin: 1.4rem 0 0.75rem;
  letter-spacing: 0.02em;
}

h3 {
  font-size: 1.1rem;
  font-weight: 700;
  margin: 0 0 0.4rem;
}

.page {
  width: min(calc(100% - var(--page-gutter) * 2), var(--content-width));
  max-width: none;
  margin: 0 auto;
  padding: 1.5rem 0 3rem;
  animation: hud-enter 180ms ease-out;
}
.page.auction-shell {
  width: calc(100% - var(--page-gutter) * 2);
  max-width: none;
}
.narrow { max-width: 440px; width: calc(100% - 2rem); }
.muted { color: var(--muted); }
.mono { font-family: var(--font-mono); font-variant-numeric: tabular-nums; }

.eyebrow {
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--emerald);
}

.divider {
  height: 1px;
  border: 0;
  background: var(--line);
  margin: 1rem 0;
}

/* Surfaces */
.card {
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 14px;
  padding: 1.15rem 1.25rem;
  margin-bottom: 0.9rem;
  box-shadow: var(--surface-shadow);
  transition: border-color 160ms ease, background-color 160ms ease;
}
.card:hover {
  border-color: var(--line-strong);
}

.card-elevated {
  background: var(--card-elevated);
  border-color: var(--line-strong);
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.28);
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding-bottom: 0.75rem;
  margin-bottom: 0.85rem;
  border-bottom: 1px solid var(--line);
}
.card-header h2, .card-header h3 { margin: 0; }

/* Broadcast Hero Banner */
.hero-banner {
  position: relative;
  overflow: hidden;
  background:
    linear-gradient(125deg, rgba(35, 111, 75, 0.28), transparent 72%),
    var(--card);
  border: 1px solid var(--line);
  border-top: 2px solid var(--green-2);
  border-radius: 14px;
  padding: 1.45rem 1.5rem;
  margin-bottom: 1.1rem;
  box-shadow: var(--surface-shadow);
}
.hero-banner h1 { margin: 0.2rem 0 0.35rem; }

/* Broadcast Live Ticker */
.broadcast-ticker {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  padding: 0.55rem 0.9rem;
  margin-bottom: 0.9rem;
  border-radius: 12px;
  background: linear-gradient(90deg, rgba(34, 211, 238, 0.12), rgba(16, 185, 129, 0.08), rgba(12, 18, 32, 0.82));
  border: 1px solid rgba(34, 211, 238, 0.28);
  backdrop-filter: blur(12px);
  font-size: 0.86rem;
  font-weight: 600;
  color: var(--ink);
  overflow: hidden;
}
.broadcast-ticker-tag {
  font-family: var(--font-display);
  font-size: 0.78rem;
  font-weight: 800;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  padding: 0.15rem 0.5rem;
  border-radius: 6px;
  background: rgba(34, 211, 238, 0.18);
  color: var(--cyan);
  border: 1px solid rgba(34, 211, 238, 0.4);
  flex-shrink: 0;
}

.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 1rem;
  flex-wrap: wrap;
  margin-bottom: 1rem;
}
.page-header h1 { margin: 0; }

/* KPI & Stat Grids */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 0.75rem;
  margin-bottom: 1rem;
}

.stat-card {
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 0.85rem 1rem;
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
}

.kpi-value {
  font-family: var(--font-display);
  font-size: 1.85rem;
  font-weight: 800;
  line-height: 1.05;
  font-variant-numeric: tabular-nums;
  color: var(--ink);
}
.kpi-value.accent { color: var(--green-2); }
.kpi-value.gold { color: var(--gold); }

/* Layout Helpers */
.row { display: flex; gap: 0.6rem; align-items: center; flex-wrap: wrap; }
.spread { justify-content: space-between; }
.btn-row { display: flex; gap: 0.6rem; align-items: center; flex-wrap: wrap; margin-top: 0.5rem; }
.flex-1 { flex: 1; }
.sr-only { position: absolute; left: -9999px; width: 1px; height: 1px; overflow: hidden; }

/* Buttons */
button, .button {
  min-height: 44px;
  min-width: 44px;
  padding: 0 1.15rem;
  border-radius: 10px;
  border: 1px solid var(--green);
  background: linear-gradient(180deg, var(--green-2) 0%, var(--green) 100%);
  color: #03130a;
  font-family: var(--font-sans);
  font-size: 0.95rem;
  font-weight: 700;
  cursor: pointer;
  text-decoration: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.45rem;
  box-shadow: 0 2px 10px rgba(22, 163, 74, 0.28);
  transition: filter 150ms ease, border-color 150ms ease, background-color 150ms ease, transform 120ms ease, box-shadow 150ms ease;
}
button:hover, .button:hover {
  filter: brightness(1.08);
  border-color: var(--green-2);
  color: #03130a;
  box-shadow: 0 4px 16px rgba(34, 197, 94, 0.35);
}
button:active, .button:active { transform: scale(0.97); }

button.secondary, .button.secondary {
  background: var(--card-2);
  color: var(--ink);
  border-color: var(--line-strong);
  box-shadow: none;
}
button.secondary:hover, .button.secondary:hover {
  background: var(--card-elevated);
  border-color: var(--muted);
  color: var(--ink);
  filter: none;
  box-shadow: none;
}

button.gold, .button.gold {
  background: linear-gradient(180deg, var(--gold) 0%, var(--amber) 100%);
  border-color: var(--gold);
  color: #1c1102;
  box-shadow: 0 2px 10px var(--glow-gold);
}

button.danger, .button.danger {
  background: var(--red-bg);
  border-color: rgba(239, 68, 68, 0.45);
  color: #fca5a5;
  box-shadow: none;
}
button.danger:hover, .button.danger:hover {
  background: rgba(239, 68, 68, 0.24);
  border-color: var(--red);
  color: #fecaca;
  filter: none;
}

button:disabled { opacity: 0.48; cursor: not-allowed; transform: none; filter: none; box-shadow: none; }
button:focus-visible, input:focus-visible, select:focus-visible, textarea:focus-visible, a:focus-visible, summary:focus-visible {
  outline: 2px solid var(--ring);
  outline-offset: 2px;
}

.button.sm, button.sm { min-height: 36px; font-size: 0.85rem; padding: 0 0.85rem; border-radius: 8px; }

/* Form Controls */
label {
  display: block;
  font-weight: 600;
  font-size: 0.9rem;
  color: #e2e8f0;
  margin-bottom: 0.35rem;
}

input, select, textarea {
  width: 100%;
  min-width: 0;
  min-height: 44px;
  padding: 0 0.8rem;
  border: 1px solid var(--line-strong);
  border-radius: 10px;
  font-family: var(--font-sans);
  font-size: 0.98rem;
  background: var(--card-2);
  color: var(--ink);
  transition: border-color 150ms ease, box-shadow 150ms ease, background-color 150ms ease;
}
input:focus, select:focus, textarea:focus {
  border-color: var(--emerald);
  background: var(--card-elevated);
}
input::placeholder, textarea::placeholder { color: #64748b; }

.field { margin-bottom: 1rem; }
.field.invalid input, .field.invalid select, .field.invalid textarea {
  border-color: var(--red);
  border-width: 2px;
}
.field .error { color: #fca5a5; font-size: 0.88rem; margin-top: 0.3rem; }
.field .error::before { content: '⚠ '; }
.field .lock { color: var(--muted); font-size: 0.84rem; margin-top: 0.3rem; }

.stepper { display: flex; gap: 0.35rem; }
.stepper input { text-align: center; font-family: var(--font-mono); }
.grid2 { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 0.9rem; }
@media (max-width: 560px) { .grid2 { grid-template-columns: 1fr; } }

/* Alerts */
.alert {
  border-radius: 12px;
  padding: 0.75rem 1rem;
  margin-bottom: 0.9rem;
  font-size: 0.94rem;
}
.alert.ok { background: var(--green-bg); border: 1px solid rgba(34, 197, 94, 0.45); color: #86efac; }
.alert.error { background: var(--red-bg); border: 1px solid rgba(239, 68, 68, 0.45); color: #fca5a5; }
.alert.warn { background: var(--amber-bg); border: 1px solid rgba(245, 158, 11, 0.45); color: #fcd34d; }
.alert ul { margin: 0.35rem 0 0; padding-left: 1.2rem; }

/* Broadcast Topbar */
.topbar {
  position: sticky;
  top: 0;
  z-index: 40;
  background: rgba(9, 18, 15, 0.97);
  border-bottom: 1px solid var(--line);
  box-shadow: 0 3px 14px rgba(0, 0, 0, 0.2);
  color: var(--ink);
  padding: 0.6rem 1rem;
}
.topbar::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 2px;
  background: linear-gradient(90deg, var(--green), var(--gold));
}
.topbar .inner {
  max-width: var(--content-width);
  margin: 0 auto;
  display: flex;
  gap: 0.75rem;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
}
.topbar a { color: var(--ink); text-decoration: none; }
.topbar a:hover { color: var(--green-2); }
.topbar select {
  width: auto;
  max-width: 56vw;
  min-height: 38px;
  padding: 0 0.7rem;
  font-size: 0.9rem;
  font-weight: 600;
  background: var(--card-2);
  border-color: var(--line-strong);
  border-radius: 999px;
}

/* Brand Mark */
.brand-mark {
  display: inline-flex;
  align-items: center;
  gap: 0.55rem;
  text-decoration: none;
  color: var(--ink);
}
.brand-crest {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, var(--green-2) 0%, var(--emerald) 100%);
  color: #03130a;
  box-shadow: 0 0 14px rgba(16, 185, 129, 0.35);
  flex-shrink: 0;
}
.brand-wordmark {
  font-family: var(--font-display);
  font-size: 1.3rem;
  font-weight: 800;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  line-height: 1;
}
.brand-wordmark span { color: var(--gold); }

/* Broadcast Navigation Tabs */
.tabs {
  display: flex;
  gap: 0.25rem;
  border-bottom: 1px solid var(--line);
  margin-bottom: 1.15rem;
  overflow-x: auto;
  scrollbar-width: thin;
  scrollbar-color: var(--line-strong) transparent;
}
.tabs::-webkit-scrollbar { height: 3px; }
.tabs::-webkit-scrollbar-thumb { background: var(--line-strong); border-radius: 999px; }

.tabs a, .tabs button {
  padding: 0.7rem 0.9rem;
  text-decoration: none;
  color: var(--muted);
  border-bottom: 2px solid transparent;
  white-space: nowrap;
  background: none;
  border-left: none;
  border-right: none;
  border-top: none;
  border-radius: 8px 8px 0 0;
  margin: 0;
  font-size: 0.92rem;
  font-weight: 600;
  flex-shrink: 0;
  min-width: auto;
  min-height: 42px;
  box-shadow: none;
  transition: color 150ms ease, border-color 150ms ease, background-color 150ms ease;
}
.tabs a:hover, .tabs button:hover {
  color: var(--ink);
  background: rgba(255, 255, 255, 0.04);
  filter: none;
  box-shadow: none;
}
.tabs a.active, .tabs button.active {
  color: var(--green-2);
  border-bottom-color: var(--green-2);
  background: rgba(34, 197, 94, 0.08);
  font-weight: 700;
}
.sign-in-mode { display: grid; grid-template-columns: 1fr 1fr; }
.sign-in-mode button { min-width: 0; padding-inline: 0.45rem; }

/* Sticky Impact Bar */
.impact {
  position: sticky;
  bottom: 0;
  z-index: 30;
  background: rgba(16, 28, 24, 0.98);
  border: 1px solid var(--line-strong);
  border-radius: 14px 14px 0 0;
  padding: 0.55rem 1.1rem;
  margin-top: 1rem;
  box-shadow: 0 -8px 28px rgba(0, 0, 0, 0.6);
  backdrop-filter: blur(12px);
}
.impact summary {
  display: flex;
  gap: 1rem;
  align-items: center;
  min-height: 44px;
  cursor: pointer;
  flex-wrap: wrap;
  font-weight: 600;
}
.impact summary .muted { margin-left: auto; text-decoration: underline; font-weight: 500; }
.impact details[open] dl { max-height: 45vh; overflow-y: auto; margin: 0.4rem 0 0.6rem; }
.impact dl { display: grid; grid-template-columns: 1fr auto; gap: 0.2rem 1rem; margin: 0; }
.impact dt { color: var(--muted); }
.impact dd { margin: 0; text-align: right; font-family: var(--font-mono); }
.impact .changed { color: var(--green-2); font-weight: 700; }

/* Code & Monospace Blocks */
.code {
  font-family: var(--font-mono);
  font-size: 1.65rem;
  letter-spacing: 0.16em;
  font-weight: 700;
  color: var(--gold);
  background: var(--card-2);
  border: 1px solid var(--line-strong);
  border-radius: 10px;
  padding: 0.6rem 0.9rem;
  display: inline-block;
}

/* Team List & Badges */
.teamlist { list-style: none; padding: 0; margin: 0; }
.teamlist li {
  display: flex;
  gap: 0.75rem;
  align-items: center;
  padding: 0.75rem 0.25rem;
  border-bottom: 1px solid var(--line);
}
.teamlist li:last-child { border-bottom: none; }

.badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 44px;
  height: 44px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--green) 0%, #0d9488 100%);
  border: 2px solid rgba(255, 255, 255, 0.16);
  color: #fff;
  font-family: var(--font-display);
  font-weight: 800;
  font-size: 0.95rem;
  letter-spacing: 0.04em;
  overflow: hidden;
  object-fit: cover;
  flex-shrink: 0;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.35);
}
.badge.sm { min-width: 32px; width: 32px; height: 32px; font-size: 0.75rem; }
.tick { color: var(--green-2); font-weight: 700; }

/* Empty States & Dialogs */
.empty-state {
  text-align: center;
  padding: 2rem 1.25rem;
  border: 1px dashed var(--line-strong);
  border-radius: 14px;
  background: rgba(19, 28, 49, 0.35);
  color: var(--muted);
}
.empty-state strong { color: var(--ink); display: block; margin-bottom: 0.25rem; }

.dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  background: rgba(2, 6, 23, 0.75);
  backdrop-filter: blur(6px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 1rem;
  overscroll-behavior: contain;
}

/* ==========================================================================
   Live Auction Stage (IPL-style broadcast lot card)
   ========================================================================== */
.lot-stage {
  text-align: center;
  background:
    radial-gradient(100% 120% at 50% -15%, rgba(16, 185, 129, 0.22) 0%, transparent 58%),
    radial-gradient(80% 90% at 50% 100%, rgba(245, 158, 11, 0.08) 0%, transparent 60%),
    var(--card);
  border: 1px solid var(--line-strong);
  padding: 1.65rem 1.25rem;
  box-shadow: 0 16px 40px rgba(0, 0, 0, 0.5);
}
.lot-photo {
  width: 144px;
  height: 144px;
  border-radius: 18px;
  object-fit: cover;
  border: 3px solid var(--green-2);
  box-shadow: 0 0 0 6px var(--glow), 0 10px 24px rgba(0, 0, 0, 0.5);
  margin: 0 auto 0.9rem;
}
.lot-photo.sm { width: 96px; height: 96px; font-size: 1.6rem; }
.lot-photo.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--card-2);
  color: var(--muted);
  font-family: var(--font-display);
  font-weight: 800;
  font-size: 2.75rem;
}
.lot-name {
  font-family: var(--font-display);
  font-size: 2.15rem;
  font-weight: 800;
  letter-spacing: 0.02em;
  text-transform: uppercase;
  margin: 0.2rem 0 0.5rem;
}
.role-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.3rem;
  background: var(--card-2);
  border: 1px solid var(--line-strong);
  color: #cbd5e1;
  border-radius: 999px;
  padding: 0.25rem 0.85rem;
  font-size: 0.82rem;
  font-weight: 600;
  margin: 0 0.2rem;
}
.bid-amount {
  font-family: var(--font-display);
  font-size: 3rem;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
  color: var(--gold);
  margin: 0.65rem 0 0.1rem;
  line-height: 1.05;
  text-shadow: 0 2px 18px rgba(251, 191, 36, 0.25);
}
.bid-amount .unit { font-size: 1.15rem; color: var(--muted); font-weight: 600; margin-left: 0.3rem; }
.bid-team { font-size: 1.15rem; font-weight: 700; color: var(--ink); }
.bid-amount.no-bid { color: var(--muted); font-size: 1.35rem; font-weight: 600; text-shadow: none; }

.auction-banner {
  text-align: center;
  font-family: var(--font-display);
  font-size: 1.75rem;
  font-weight: 800;
  letter-spacing: 0.03em;
  text-transform: uppercase;
  color: #03130a;
  background: linear-gradient(90deg, var(--green-2) 0%, var(--emerald) 100%);
  border: none;
  border-radius: 14px;
  padding: 1rem;
  margin-bottom: 1rem;
  box-shadow: 0 0 0 4px var(--glow), 0 8px 24px rgba(0, 0, 0, 0.4);
}

.purse-strip { display: flex; gap: 0.65rem; overflow-x: auto; padding-bottom: 0.25rem; margin-top: 1rem; }
.purse-card {
  flex: 0 0 auto;
  min-width: 136px;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 0.65rem 0.85rem;
  transition: border-color 150ms ease, box-shadow 150ms ease;
}
.purse-card .name { font-weight: 700; font-size: 0.92rem; }
.purse-card .pts {
  font-family: var(--font-display);
  color: var(--green-2);
  font-weight: 800;
  font-size: 1.25rem;
  font-variant-numeric: tabular-nums;
}

/* ==========================================================================
   "Tap a team" organizer screen: scoped light/navy theme (preserved)
   ========================================================================== */
.tap-team {
  background: var(--card);
  color: var(--ink);
  padding: 1.15rem;
  border-radius: 16px;
  border: 1px solid var(--line-strong);
  box-shadow: 0 16px 40px rgba(0, 0, 0, 0.5);
}
.tap-team button, .tap-team .button {
  background: var(--green);
  border-color: var(--green);
  color: #fff;
  box-shadow: none;
}
.tap-team button.secondary, .tap-team .button.secondary {
  background: var(--card-2);
  border-color: var(--line-strong);
  color: var(--ink);
}

.leader-line { font-size: 1.1rem; font-weight: 600; text-align: center; margin: 0.4rem 0 1rem; color: var(--ink); }
.leader-line strong { color: var(--gold); }

.next-bid {
  text-align: center;
  background: rgba(16, 185, 129, 0.1);
  border: 2px solid var(--green-2);
  border-radius: 14px;
  padding: 1rem;
  margin-bottom: 1rem;
}
.next-bid .amount { font-size: 2.2rem; font-weight: 800; color: var(--green); line-height: 1.1; }
.next-bid .sub { color: var(--muted); font-size: 0.95rem; margin-top: 0.2rem; }

.tap-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0.7rem; margin: 0.8rem 0; }
@media (min-width: 700px) { .tap-grid { grid-template-columns: repeat(3, 1fr); } }

.tap-tile {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.3rem;
  min-height: 96px;
  height: auto;
  text-align: center;
  white-space: normal;
  padding: 0.8rem 0.5rem;
}
.tap-tile .reason { font-size: 0.72rem; line-height: 1.2; }
.tap-tile.leading {
  background: linear-gradient(180deg, rgba(16, 185, 129, 0.28), rgba(16, 185, 129, 0.14));
  border-color: var(--green-2);
  color: #fff;
}
.tap-tile.leading .muted { color: rgba(255, 255, 255, 0.85); }

.sold-confirm { border: 2px solid var(--gold); background: rgba(245, 158, 11, 0.1); }

/* ==========================================================================
   Broadcast Tables, Status Pills & Ball-by-Ball Strip
   ========================================================================== */
.data-table { width: 100%; border-collapse: collapse; font-size: 0.92rem; }
.data-table th {
  font-size: 0.74rem;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.06em;
  color: var(--muted);
  padding: 0.55rem 0.5rem;
  border-bottom: 1px solid var(--line-strong);
  text-align: left;
}
.data-table td {
  padding: 0.6rem 0.5rem;
  border-bottom: 1px solid var(--line);
  text-align: left;
}
.data-table tbody tr:hover { background: rgba(255, 255, 255, 0.025); }
.data-table th.num, .data-table td.num {
  text-align: right;
  font-family: var(--font-mono);
  font-variant-numeric: tabular-nums;
}
.table-scroll {
  overflow-x: auto;
  overscroll-behavior-x: contain;
  scrollbar-width: thin;
  scrollbar-color: var(--line-strong) transparent;
  -webkit-overflow-scrolling: touch;
}

.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.22rem 0.7rem;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
  letter-spacing: 0.03em;
  border: 1px solid var(--line-strong);
  background: var(--card-2);
  color: var(--muted);
}
.status-pill.ok { background: var(--green-bg); color: var(--green-2); border-color: rgba(34, 197, 94, 0.45); }
.status-pill.warn { background: var(--amber-bg); color: var(--gold); border-color: rgba(245, 158, 11, 0.45); }
.status-pill.bad { background: var(--red-bg); color: #fca5a5; border-color: rgba(239, 68, 68, 0.45); }
.status-pill.live {
  background: rgba(16, 185, 129, 0.16);
  color: var(--green-2);
  border-color: rgba(34, 197, 94, 0.55);
}

.ball-strip { display: flex; gap: 0.45rem; flex-wrap: wrap; justify-content: center; margin-top: 0.7rem; }
.ball-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 40px;
  height: 40px;
  padding: 0 0.55rem;
  border-radius: 999px;
  font-family: var(--font-mono);
  font-weight: 700;
  font-size: 0.95rem;
  background: var(--card-2);
  border: 1px solid var(--line-strong);
  color: var(--ink);
  animation: chip-pop 240ms cubic-bezier(0.22, 1, 0.36, 1);
  transition: transform 150ms ease, box-shadow 150ms ease;
}
.ball-chip:hover {
  transform: translateY(-2px);
  box-shadow: 0 4px 14px rgba(56, 189, 248, 0.18);
}
.ball-chip.wicket { background: var(--red-bg); border-color: var(--red); color: #fca5a5; }
.ball-chip.extra { background: var(--amber-bg); border-color: var(--amber); color: #fcd34d; }

.live-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--green-2);
  box-shadow: 0 0 8px var(--green-2);
  animation: pulse-live 1.8s ease-in-out infinite;
}
.live-dot.reconnecting {
  background: var(--amber);
  box-shadow: 0 0 8px var(--amber);
  animation: none;
}

@keyframes pulse-live {
  0%, 100% { opacity: 1; transform: scale(1); box-shadow: 0 0 8px var(--green-2), 0 0 0 0 rgba(34, 197, 94, 0.55); }
  50% { opacity: 0.7; transform: scale(0.9); box-shadow: 0 0 12px var(--green-2), 0 0 0 6px rgba(34, 197, 94, 0); }
}

@keyframes hud-enter {
  from { opacity: 0; transform: translateY(8px); }
  to { opacity: 1; transform: translateY(0); }
}

@keyframes card-reveal {
  from { opacity: 0; transform: translateY(10px) scale(0.99); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}

@keyframes neon-sweep {
  0%, 100% { transform: translateX(-35%); }
  50% { transform: translateX(35%); }
}

@keyframes topbar-glow {
  0% { background-position: 0% 50%; }
  100% { background-position: 200% 50%; }
}

@keyframes chip-pop {
  from { opacity: 0; transform: scale(0.82); }
  to { opacity: 1; transform: scale(1); }
}

@media (prefers-reduced-motion: reduce) {
  * { transition: none !important; animation: none !important; }
}

.skip-link {
  position: fixed;
  top: 0.75rem;
  left: 0.75rem;
  z-index: 100;
  transform: translateY(-180%);
  padding: 0.65rem 0.9rem;
  border-radius: 8px;
  background: var(--gold);
  color: var(--on-accent);
  font-weight: 700;
}
.skip-link:focus { transform: translateY(0); color: var(--on-accent); }
#main-content { scroll-margin-top: 5rem; }

button, a, input, select, textarea { touch-action: manipulation; }
button, a { -webkit-tap-highlight-color: rgba(67, 200, 137, 0.16); }

/* ==========================================================================
   Mobile-First Responsive System (90% Mobile Phone / 10% Laptop)
   ========================================================================== */
html, body {
  overflow-x: clip;
}

.mobile-dock {
  display: none;
}

@media (max-width: 720px) {
  body {
    background-attachment: scroll;
  }

  .topbar {
    padding: 0.45rem 0.75rem;
  }

  .topbar .inner {
    gap: 0.45rem;
    flex-wrap: nowrap;
  }

  .brand-crest {
    width: 26px;
    height: 26px;
    border-radius: 7px;
  }

  .brand-wordmark {
    font-size: 1.08rem;
  }

  .topbar select {
    max-width: 42vw;
    min-height: 36px;
    font-size: 0.82rem;
    padding: 0 0.55rem;
  }

  .page {
    padding: 0.8rem 0 calc(5.5rem + env(safe-area-inset-bottom, 0px));
  }
  .page.auction-shell { padding-bottom: 1rem; }

  .page-header {
    gap: 0.55rem;
    margin-bottom: 0.7rem;
  }

  h1 {
    font-size: 1.48rem;
    margin: 0.1rem 0 0.55rem;
  }

  h2 {
    font-size: 1.18rem;
    margin: 1rem 0 0.55rem;
  }

  .card {
    padding: 0.85rem 0.9rem;
    border-radius: 14px;
    margin-bottom: 0.75rem;
  }

  .hero-banner {
    padding: 1rem 0.95rem;
    border-radius: 16px;
    margin-bottom: 0.85rem;
  }

  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0.55rem;
    margin-bottom: 0.8rem;
  }

  .stat-card {
    padding: 0.7rem 0.8rem;
  }

  .kpi-value {
    font-size: 1.45rem;
  }

  .tabs {
    margin-bottom: 0.85rem;
    gap: 0.15rem;
  }

  .tabs a, .tabs button {
    padding: 0.55rem 0.72rem;
    font-size: 0.85rem;
    min-height: 38px;
  }

  input, select, textarea {
    font-size: 16px;
  }

  .data-table {
    font-size: 0.84rem;
  }

  .data-table th, .data-table td {
    padding: 0.45rem 0.38rem;
  }

  .table-scroll {
    -webkit-overflow-scrolling: touch;
  }

  /* Fixed bottom navigation sized for thumb use. */
  .mobile-dock {
    position: fixed;
    left: max(0px, env(safe-area-inset-left, 0px));
    right: max(0px, env(safe-area-inset-right, 0px));
    bottom: 0;
    z-index: 55;
    display: grid;
    grid-template-columns: repeat(5, minmax(0, 1fr));
    gap: 0.2rem;
    padding: 0.35rem 0.45rem calc(0.4rem + env(safe-area-inset-bottom, 0px));
    background: rgba(16, 28, 24, 0.98);
    border-top: 1px solid var(--line-strong);
    box-shadow: 0 -6px 20px rgba(0, 0, 0, 0.32);
  }

  .mobile-dock a {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 0.16rem;
    min-height: 50px;
    padding: 0.25rem 0.15rem;
    border-radius: 10px;
    text-decoration: none;
    color: var(--muted);
    font-size: 0.68rem;
    font-weight: 600;
    letter-spacing: 0.01em;
    transition: color 140ms ease, background-color 140ms ease, transform 120ms ease;
  }

  .mobile-dock a svg {
    width: 18px;
    height: 18px;
    flex-shrink: 0;
  }

  .mobile-dock a.active {
    color: var(--emerald);
    background: rgba(67, 200, 137, 0.12);
    font-weight: 700;
  }

  .mobile-dock a:active {
    transform: scale(0.95);
  }
}

@media (min-width: 721px) {
  .topbar { padding-inline: var(--page-gutter); }
  .page { padding-top: clamp(1.5rem, 3vw, 2.5rem); }
}

@media (min-width: 1440px) {
  :root { --content-width: 1320px; --page-gutter: clamp(2rem, 4vw, 4rem); }
  .page.auction-shell { padding-top: 2rem; padding-bottom: 3rem; }
  .lot-stage.broadcast-stage.big-screen { padding: clamp(2.5rem, 4vw, 4rem); }
  .lot-stage.broadcast-stage.big-screen .match-score-hero { font-size: clamp(5rem, 8vw, 8rem); }
  .mc-keypad { grid-template-columns: repeat(4, minmax(0, 1fr)); }
}

@media (max-width: 380px) {
  .mobile-dock { gap: 0; padding-inline: 0.2rem; }
  .mobile-dock a { font-size: 0.62rem; }
  .mobile-dock a svg { width: 17px; height: 17px; }
  .topbar .row { gap: 0.35rem; }
  .topbar select { max-width: 36vw; }
  .topbar .button, .topbar button { padding-inline: 0.6rem; }
}
```

<!-- FILE: web/src/vite-env.d.ts -->
### `web/src/vite-env.d.ts`
```ts
/// <reference types="vite/client" />
```
