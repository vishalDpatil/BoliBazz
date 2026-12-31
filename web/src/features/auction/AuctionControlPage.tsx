import { ChitthiDraw } from './ChitthiDraw';
import { useEffect, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { ApiError, api, newKey, submitMultipart, upload, type AuctionCloseResult, type AuctionStateView, type AuctionTeamView, type SquadView, type Team, type TournamentOwner } from '../../api';
import { QueryErrorNotice, TeamBadge } from '../../shared/ui/components';
import { BLOCKED_LABEL, ROLE_LABEL } from './shared';
import { PlayerHeroCard } from './PlayerHeroCard';
import { CategoryPoolPanel, type PoolApplicant, type PoolPriceGroup, type SelectedPoolGroup } from './CategoryPoolPanel';
import './auction.css';

function formatTimer(totalSec: number): string {
  const m = Math.floor(totalSec / 60);
  const s = totalSec % 60;
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

/** S18: auction control, organizer, phone and laptop. "Tap a team": one tap on a team tile records that
 * team's bid at the lot's next valid amount; no amount entry or confirmation for a bid (LLD §B.6). */
export function AuctionControlPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ['auction', tid], queryFn: () => api<AuctionStateView>(`/api/v1/tournaments/${tid}/auction`) });
  const squadsQ = useQuery({ queryKey: ['squads', tid], queryFn: () => api<SquadView[]>(`/api/v1/tournaments/${tid}/squads`), enabled: !!q.data });
  const approvedQ = useQuery({
    queryKey: ['applicants', tid, 'APPROVED'],
    queryFn: () => api<PoolApplicant[]>(`/api/v1/tournaments/${tid}/applicants?status=APPROVED`),
    enabled: !!q.data,
  });
  const priceGroupsQ = useQuery({
    queryKey: ['price-groups', tid],
    queryFn: () => api<PoolPriceGroup[]>(`/api/v1/tournaments/${tid}/price-groups`),
    enabled: !!q.data,
  });
  const rulesQ = useQuery({
    queryKey: ['rules', tid],
    queryFn: () => api<{ rules?: { basePrice?: number } }>(`/api/v1/tournaments/${tid}/rules`),
    enabled: !!q.data,
  });
  const [error, setError] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [sales, setSales] = useState<AuctionCloseResult['automaticSales']>([]);
  const [busy, setBusy] = useState(false);
  const [confirmSold, setConfirmSold] = useState(false);
  const [confirmUnsold, setConfirmUnsold] = useState(false);
  const [selectedSquadTeamId, setSelectedSquadTeamId] = useState<string | null>(null);
  const [selectedPoolGroup, setSelectedPoolGroup] = useState<SelectedPoolGroup | null>(null);
  const [lotSecondsLeft, setLotSecondsLeft] = useState(120);
  const squadsRef = useRef<HTMLDivElement | null>(null);

  const state = q.data;
  const activeLotId = state?.lot?.lotId ?? null;
  const isPaused = state?.status === 'PAUSED';

  useEffect(() => {
    setLotSecondsLeft(120);
    setConfirmUnsold(false);
  }, [activeLotId]);

  useEffect(() => {
    if (!state || state.status === 'FINISHED' || isPaused || !activeLotId) return;
    const id = setInterval(() => setLotSecondsLeft((s) => Math.max(0, s - 1)), 1000);
    return () => clearInterval(id);
  }, [state?.status, isPaused, activeLotId]);

  function setState(s: AuctionStateView) {
    qc.setQueryData(['auction', tid], s);
    setConfirmSold(false);
    setConfirmUnsold(false);
  }

  async function run(fn: () => Promise<AuctionStateView>) {
    setError(null); setToast(null); setBusy(true);
    try {
      setState(await fn());
    } catch (e) {
      if (e instanceof ApiError) {
        // 409 STALE_AUCTION and a blocked bid (422, P-45) both carry the current state in the body; a stale
        // write also gets the "updated elsewhere" toast.
        if (e.body.state) setState(e.body.state as AuctionStateView);
        if (e.status === 409) setToast('Updated by another session.');
        setError(e.message);
      } else {
        setError('Something went wrong. Please try again.');
      }
    } finally {
      setBusy(false);
    }
  }

  if (q.error instanceof ApiError && q.error.status === 404) {
    return <StartAuction tid={tid!} error={error} busy={busy} onError={setError} onStarted={(s) => { setState(s); setError(null); }} setBusy={setBusy} />;
  }
  if (!state) {
    if (q.error) return <QueryErrorNotice error={q.error} fallback="Could not load the auction." retry={q.refetch} />;
    return <p className="muted">Loading auction…</p>;
  }
  if (state.status === 'FINISHED') {
    return (
      <div className="auction-shell match-ops-screen">
        <div className="card lot-stage broadcast-stage">
          <span className="broadcast-pill gold" style={{ marginBottom: '0.6rem' }}>Complete</span>
          <h2 style={{ margin: '0.2rem 0' }}>Auction finished</h2>
          <p className="muted" style={{ margin: 0 }}>Every set has been sold or allocated. See the Squads tab.</p>
        </div>
        <PurchasedPlayersPanel
          teams={state.teams}
          squads={squadsQ.data ?? []}
          selectedTeamId={selectedSquadTeamId ?? state.teams[0]?.teamId ?? null}
          onSelect={setSelectedSquadTeamId}
        />
        <ResetAuctionCard tid={tid!} version={String(state.version)} />
      </div>
    );
  }

  const version = String(state.version);
  const path = (suffix: string) => `/api/v1/tournaments/${tid}/auction${suffix}`;

  const next = (overrideGroup?: SelectedPoolGroup | null) => run(() => {
    const group = overrideGroup === undefined ? selectedPoolGroup : overrideGroup;
    return api<AuctionStateView>(path('/next'), {
      method: 'POST',
      body: group ? { role: group.role, basePrice: group.basePrice } : undefined,
      headers: { 'If-Match': version, 'Idempotency-Key': newKey() },
    });
  });

  const close = () => run(async () => {
    const closingLot = state.lot!;
    const hadBid = !!closingLot.highestBid;
    const r = await api<AuctionCloseResult>(path(`/lots/${closingLot.lotId}/close`), {
      method: 'POST', headers: { 'If-Match': version, 'Idempotency-Key': newKey() },
    });
    setSales(r.automaticSales);
    qc.invalidateQueries({ queryKey: ['squads', tid] });
    if (!hadBid) {
      setToast(
        state.round === 1
          ? `${closingLot.name} marked as Unsold — carried to Round 2.`
          : `${closingLot.name} marked as Unsold — pending final allocation.`,
      );
    }
    return r.state;
  });

  const undo = () => run(() => api<AuctionStateView>(path(`/lots/${state.lot!.lotId}/undo`), {
    method: 'POST', headers: { 'If-Match': version },
  }));

  // One tap records the bid immediately, at the lot's current next valid amount (no amount entry).
  // `busy` (set by run()) disables every tile for the round trip, so a double tap can record at most one bid.
  const bidFrom = (teamId: string) => run(() => api<AuctionStateView>(path(`/lots/${state.lot!.lotId}/bids`), {
    method: 'POST', body: { teamId, amount: state.lot!.nextValidBid },
    headers: { 'If-Match': version, 'Idempotency-Key': newKey() },
  }));

  const topUp = (teamId: string) => run(() => api<AuctionStateView>(path('/topups'), {
    method: 'POST', body: { teamId }, headers: { 'If-Match': version, 'Idempotency-Key': newKey() },
  }));

  const pauseAuction = () => run(() => api<AuctionStateView>(path('/pause'), {
    method: 'POST', headers: { 'If-Match': version },
  }));

  const resumeAuction = () => run(() => api<AuctionStateView>(path('/resume'), {
    method: 'POST', headers: { 'If-Match': version },
  }));

  const lot = state.lot;
  const hasBid = !!lot?.highestBid;
  const setProgress = state.setProgress;
  const pct = setProgress && setProgress.total > 0
    ? Math.round(((setProgress.total - setProgress.left) / setProgress.total) * 100)
    : 0;
  const totalSlots = state.teams.reduce((sum, t) => sum + t.squadSize, 0);
  const totalFilled = state.teams.reduce((sum, t) => sum + t.filled, 0);
  const playersLeft = Math.max(0, totalSlots - totalFilled);
  const activeSquadTeamId = selectedSquadTeamId ?? state.teams[0]?.teamId ?? null;
  const defaultBasePrice = rulesQ.data?.rules?.basePrice ?? lot?.openingPrice ?? 0;
  const timerLow = !isPaused && !!lot && lotSecondsLeft <= 20;

  const controlsAndTeamsSidebar = (
    <>
      <div className="auction-controls-card">
        <h3>Auction Controls</h3>
        {lot && hasBid && (
          confirmSold ? (
            <div className="alert warn" style={{ margin: 0, padding: '0.6rem' }}>
              <p style={{ margin: '0 0 0.45rem', fontSize: '0.84rem' }}>
                Sell <strong>{lot.name}</strong> to <strong>{lot.highestBid!.teamName}</strong> for <strong>{lot.highestBid!.amount}&nbsp;pts</strong>?
              </p>
              <div className="row" style={{ gap: '0.4rem' }}>
                <button className="ctrl-btn" onClick={close} disabled={busy || isPaused}>Confirm sold</button>
                <button className="ctrl-btn secondary" onClick={() => setConfirmSold(false)} disabled={busy}>Cancel</button>
              </div>
            </div>
          ) : (
            <button type="button" className="ctrl-btn" onClick={() => setConfirmSold(true)} disabled={busy || isPaused}>
              Mark sold
            </button>
          )
        )}
        {lot && (
          <button type="button" className="ctrl-btn secondary" onClick={undo} disabled={busy || isPaused || !hasBid}>
            Undo last bid
          </button>
        )}
        {lot && !hasBid && (
          confirmUnsold ? (
            <div className="alert warn" style={{ margin: 0, padding: '0.6rem' }}>
              <p style={{ margin: '0 0 0.45rem', fontSize: '0.84rem' }}>
                Mark <strong>{lot.name}</strong> as Unsold?
              </p>
              <div className="row" style={{ gap: '0.4rem' }}>
                <button type="button" className="ctrl-btn unsold-callout-btn" onClick={close} disabled={busy || isPaused}>
                  Confirm Unsold
                </button>
                <button type="button" className="ctrl-btn secondary" onClick={() => setConfirmUnsold(false)} disabled={busy}>
                  Cancel
                </button>
              </div>
            </div>
          ) : (
            <button type="button" className="ctrl-btn unsold-callout-btn" onClick={() => setConfirmUnsold(true)} disabled={busy || isPaused}>
              Mark as Unsold
            </button>
          )
        )}
        <button
          type="button"
          className="ctrl-btn secondary"
          onClick={isPaused ? resumeAuction : pauseAuction}
          disabled={busy}
        >
          {isPaused ? 'Resume Auction' : 'Pause Auction'}
        </button>
      </div>
    </>
  );

  return (
    <div className="auction-shell match-ops-screen">
      {toast && <div className="alert warn" role="status">{toast}</div>}
      {error && <div className="alert error" role="alert">{error}</div>}
      {isPaused && (
        <div className="alert warn" role="status">
          <strong>Auction paused.</strong> Bidding and the timer are paused for everyone until you click <strong>Resume Auction</strong>.
        </div>
      )}

      {sales.length > 0 && (
        <div className="card">
          <div className="row spread" style={{ marginBottom: '0.4rem' }}>
            <strong>Automatic sales</strong>
            <span className="broadcast-pill gold">{sales.length} Allocated</span>
          </div>
          <ul className="teamlist">
            {sales.map((s) => (
              <li key={s.applicantId}>
                <span className="flex-1">{s.applicantName} → <strong>{s.teamName}</strong></span>
                <span className="mono-num" style={{ color: 'var(--emerald, #10b981)', fontWeight: 700 }}>{s.price} pts</span>
              </li>
            ))}
          </ul>
        </div>
      )}

      <div className="auction-kpi-strip" aria-label="Auction overview">
        <div className="auction-kpi-card">
          <span className="auction-kpi-label">Teams</span>
          <span className="auction-kpi-value">{state.teams.length}</span>
        </div>
        <div className="auction-kpi-card">
          <span className="auction-kpi-label">Players Left</span>
          <span className="auction-kpi-value">{playersLeft}</span>
        </div>
        <div className="auction-kpi-card">
          <span className="auction-kpi-label">
            Round{state.currentRole ? ` · ${ROLE_LABEL[state.currentRole] ?? state.currentRole}` : ''}
          </span>
          <span className="auction-kpi-value">{state.round} / 2</span>
          {setProgress && (
            <div className="progress-track" style={{ marginTop: '0.25rem' }} aria-hidden>
              <div className="progress-fill" style={{ width: `${pct}%` }} />
            </div>
          )}
        </div>
        <div className={`auction-kpi-card timer${isPaused || timerLow ? ' paused' : ''}`}>
          <span className="auction-kpi-label">{isPaused ? 'Paused' : lot ? 'Lot Countdown' : 'Ready'}</span>
          <span className="auction-kpi-value">{lot ? formatTimer(lotSecondsLeft) : '--:--'}</span>
        </div>
      </div>

      {lot ? (
        <div className="tap-team">
          <PlayerHeroCard
            name={lot.name}
            photoUrl={lot.photoUrl}
            role={lot.role}
            priceGroup={lot.priceGroup}
            openingPrice={lot.openingPrice}
            nextValidBid={lot.nextValidBid}
            highestBid={lot.highestBid ? {
              teamName: lot.highestBid.teamName,
              amount: lot.highestBid.amount,
              logoUrl: state.teams.find((t) => t.teamId === lot.highestBid?.teamId)?.logoUrl ?? null,
            } : null}
            bidHistory={(lot.bids ?? [])
              .filter((b) => b.status === 'ACTIVE')
              .slice()
              .reverse()
              .slice(0, 5)
              .map((b) => ({
                key: b.bidId,
                teamName: b.teamName,
                logoUrl: state.teams.find((t) => t.teamId === b.teamId)?.logoUrl ?? null,
                amount: b.amount,
                createdAt: b.createdAt,
              }))}
            sidebarSlot={controlsAndTeamsSidebar}
          />

          <div className="next-bid" style={{ marginTop: '0.5rem' }}>
            <div className="amount">Next bid · {lot.nextValidBid} pts</div>
            <div className="sub">Tap the team that called {lot.nextValidBid}</div>
          </div>

          <TapTeamGrid
            teams={state.teams}
            leaderId={lot.highestBid?.teamId ?? null}
            currentBid={lot.highestBid?.amount ?? null}
            nextValidBid={lot.nextValidBid}
            busy={busy || isPaused}
            onTap={bidFrom}
          />
        </div>
      ) : (
        <div className="auction-idle-stage">
          <div className="card auction-idle-bar">
            <div className="auction-idle-copy">
              <h2 style={{ margin: '0 0 0.15rem' }}>Ready for next lot</h2>
              <p className="muted" style={{ margin: 0 }}>
                {selectedPoolGroup
                  ? <>Drawing only from <strong>{selectedPoolGroup.label}</strong>.</>
                  : 'Between players — finishes the current category & base price group before moving to the next.'}
              </p>
            </div>
            <div className="auction-idle-actions">
              {selectedPoolGroup && (
                <button
                  type="button"
                  className="secondary sm"
                  onClick={() => setSelectedPoolGroup(null)}
                  disabled={busy}
                >
                  Clear filter
                </button>
              )}
              <button onClick={() => next()} disabled={busy || isPaused}>Next player</button>
              <button
                type="button"
                className="secondary"
                onClick={isPaused ? resumeAuction : pauseAuction}
                disabled={busy}
              >
                {isPaused ? 'Resume Auction' : 'Pause Auction'}
              </button>
            </div>
          </div>

          {state.topups.max > 0 && (
            <div className="card" style={{ padding: '0.85rem 1rem' }}>
              <TopUpRow teams={state.teams} used={state.topups.used} max={state.topups.max}
                        pointsPerTeam={state.topups.pointsPerTeam} busy={busy || isPaused} onActivate={topUp} />
            </div>
          )}
        </div>
      )}

      <div ref={squadsRef}>
        <PurchasedPlayersPanel
          teams={state.teams}
          squads={squadsQ.data ?? []}
          selectedTeamId={activeSquadTeamId}
          onSelect={setSelectedSquadTeamId}
        />
      </div>

      <CategoryPoolPanel
        applicants={Array.isArray(approvedQ.data) ? approvedQ.data : []}
        priceGroups={Array.isArray(priceGroupsQ.data) ? priceGroupsQ.data : []}
        defaultBasePrice={defaultBasePrice}
        squads={Array.isArray(squadsQ.data) ? squadsQ.data : []}
        unsoldApplicantIds={state.unsoldApplicantIds ?? []}
        liveApplicantId={lot?.applicantId ?? null}
        selectedPoolGroup={selectedPoolGroup}
        onSelectPoolGroup={setSelectedPoolGroup}
        canDrawNext={!lot && !busy && !isPaused}
        onDrawNext={(group) => {
          setSelectedPoolGroup(group);
          next(group);
        }}
      />

      <ResetAuctionCard tid={tid!} version={version} />
    </div>
  );
}

const SHORT_ROLE: Record<string, string> = { BATSMAN: 'Bat', BOWLER: 'Bowl', ALL_ROUNDER: 'AR', FIELDER: 'Fld' };

function RoleFillChips({ counts, limits, leading = false, align = 'center' }: {
  counts: Record<string, number>;
  limits: Record<string, { min: number; max: number }>;
  leading?: boolean;
  align?: 'center' | 'start';
}) {
  return (
    <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.3rem', justifyContent: align === 'start' ? 'flex-start' : 'center', marginTop: '0.35rem' }}>
      {(['BATSMAN', 'BOWLER', 'ALL_ROUNDER', 'FIELDER'] as const).map((r) => {
        const c = counts[r] ?? 0;
        const lim = limits[r];
        const met = lim ? c >= lim.min : false;
        const style = leading
          ? {
              background: met ? 'rgba(110, 231, 183, 0.22)' : 'rgba(255, 255, 255, 0.16)',
              color: '#ffffff',
              border: '1px solid rgba(255, 255, 255, 0.35)',
            }
          : {
              background: met ? 'rgba(16, 185, 129, 0.14)' : 'rgba(148, 163, 184, 0.12)',
              color: met ? 'var(--emerald, #10b981)' : '#cbd5e1',
              border: met ? '1px solid rgba(16, 185, 129, 0.35)' : '1px solid rgba(148, 163, 184, 0.2)',
            };
        return (
          <span
            key={r}
            style={{
              fontSize: '0.7rem',
              fontWeight: 600,
              padding: '0.1rem 0.38rem',
              borderRadius: 6,
              fontFamily: "'JetBrains Mono', ui-monospace, monospace",
              ...style,
            }}
          >
            {SHORT_ROLE[r]} {c}/{lim ? `${lim.min}–${lim.max}` : '–'}
          </span>
        );
      })}
    </div>
  );
}

/** 2 columns on mobile, large tap targets, teams kept in server (position) order so the organizer can tap
 * from memory. The leading team's tile is disabled (BR-AUC-04 doesn't forbid it; it's organizer UX only);
 * any other `blockedCode` tile is disabled with the same short reason the real bid would fail with. */
function TapTeamGrid({ teams, leaderId, currentBid, nextValidBid, busy, onTap }: {
  teams: AuctionTeamView[];
  leaderId: string | null;
  currentBid: number | null;
  nextValidBid: number;
  busy: boolean;
  onTap: (teamId: string) => void;
}) {
  return (
    <div className="tap-grid">
      {teams.map((t) => {
        const leading = t.teamId === leaderId;
        const isBlocked = !!t.blockedCode;
        const disabled = busy || leading || isBlocked;
        const rawReason = leading
          ? 'Leading'
          : isBlocked
            ? (t.blockedMessage ?? BLOCKED_LABEL[t.blockedCode!] ?? t.blockedCode)
            : null;
        const reason = rawReason && rawReason.includes('could then go to no team')
          ? `Reserved — another team needs this role to complete its ${t.squadSize}-player squad`
          : rawReason;
        const afterAmount = leading && currentBid != null ? t.pointsLeft - currentBid : t.pointsLeft - nextValidBid;
        const remainingSlots = Math.max(0, t.squadSize - t.filled);
        return (
          <button
            key={t.teamId}
            className={`tap-tile ${leading ? 'leading' : 'secondary'}`}
            disabled={disabled}
            onClick={() => onTap(t.teamId)}
            title={rawReason ?? undefined}
            style={isBlocked ? { background: 'rgba(127, 29, 29, 0.28)', borderColor: 'rgba(248, 113, 113, 0.55)', opacity: 0.9 } : undefined}
          >
            {t.logoUrl ? (
              <img
                src={t.logoUrl}
                alt=""
                width={40}
                height={40}
                className="badge"
                style={{
                  objectFit: 'cover',
                  opacity: isBlocked ? 0.35 : 1,
                  filter: isBlocked ? 'grayscale(100%)' : undefined,
                }}
              />
            ) : (
              <span
                className="badge"
                aria-hidden
                style={isBlocked ? { opacity: 0.35, filter: 'grayscale(100%)' } : undefined}
              >
                {t.name.charAt(0).toUpperCase()}
              </span>
            )}
            <strong>{t.name}</strong>
            <span
              style={{
                fontSize: '0.8rem',
                fontWeight: 600,
                color: leading ? 'rgba(255, 255, 255, 0.95)' : '#cbd5e1',
              }}
            >
              {t.pointsLeft.toLocaleString('en-IN')} pts · Bought {t.filled} · Left {remainingSlots}
            </span>
            {!isBlocked && afterAmount >= 0 && (
              <span
                style={{
                  fontSize: '0.76rem',
                  fontWeight: 700,
                  color: leading ? '#6ee7b7' : '#fbbf24',
                }}
              >
                {leading
                  ? `If sold: ${afterAmount.toLocaleString('en-IN')} pts left`
                  : `If bid ${nextValidBid.toLocaleString('en-IN')}: ${afterAmount.toLocaleString('en-IN')} left`}
              </span>
            )}
            <RoleFillChips counts={t.roleCounts} limits={t.roleLimits} leading={leading} />
            {reason && (
              <span
                className="reason"
                style={isBlocked ? { color: '#fca5a5', fontWeight: 700, fontSize: '0.75rem', lineHeight: 1.25 } : undefined}
              >
                {reason}
              </span>
            )}
          </button>
        );
      })}
    </div>
  );
}

function OwnerRegistrationCard({ tid, targetCount, owners }: { tid: string; targetCount: number; owners: TournamentOwner[] }) {
  const qc = useQueryClient();
  const [name, setName] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const complete = targetCount > 0 && owners.length >= targetCount;

  async function addOwner(e: React.FormEvent) {
    e.preventDefault();
    const clean = name.trim();
    if (!clean) {
      setError('Enter an owner name.');
      return;
    }
    if (file && file.size > 5 * 1024 * 1024) {
      setError('The image is bigger than 5 MB. Choose a smaller one.');
      return;
    }
    setError(null);
    setBusy(true);
    try {
      const form = new FormData();
      form.append('name', clean);
      if (file) form.append('photo', file);
      const csrf = document.cookie.split('; ').find((x) => x.startsWith('XSRF-TOKEN='))?.substring('XSRF-TOKEN='.length);
      const res = await fetch(`/api/v1/tournaments/${tid}/owners`, {
        method: 'POST',
        body: form,
        credentials: 'same-origin',
        headers: { Accept: 'application/json', 'X-XSRF-TOKEN': csrf ? decodeURIComponent(csrf) : '' },
      });
      if (!res.ok) {
        const body = await res.json().catch(() => ({})) as { detail?: string };
        throw new Error(body.detail ?? 'Could not register owner.');
      }
      setName('');
      setFile(null);
      qc.invalidateQueries({ queryKey: ['owners', tid] });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not register owner.');
    } finally {
      setBusy(false);
    }
  }

  // Keep unused import referenced cleanly without changing api.ts signature
  void submitMultipart;

  return (
    <details className="card" style={{ textAlign: 'left' }} open={!complete}>
      <summary>
        Step 1 · Register team owners ({owners.length}{targetCount > 0 ? `/${targetCount}` : ''})
      </summary>
      <p className="muted" style={{ marginTop: '0.4rem', fontSize: '0.88rem' }}>
        Register owner names and photos here (without choosing a team). Teams, owners, and captains are paired next in the Chitthi draw.
      </p>
      {error && <div className="alert error" role="alert">{error}</div>}
      <form onSubmit={addOwner} className="row" style={{ gap: '0.6rem', flexWrap: 'wrap', alignItems: 'flex-end', marginBottom: '0.8rem' }}>
        <div style={{ flex: 1, minWidth: 170 }}>
          <label htmlFor="new-owner-name" className="muted" style={{ fontWeight: 500, fontSize: '0.8rem' }}>Owner name</label>
          <input
            id="new-owner-name"
            value={name}
            maxLength={80}
            placeholder="Enter owner name"
            onChange={(e) => setName(e.target.value)}
          />
        </div>
        <label className="button secondary sm" style={{ margin: 0, fontWeight: 500 }}>
          {file ? `Photo: ${file.name.slice(0, 16)}` : 'Choose pic'}
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            style={{ position: 'absolute', left: -9999 }}
            onChange={(e) => {
              const f = e.target.files?.[0] ?? null;
              e.target.value = '';
              setFile(f);
            }}
          />
        </label>
        <button type="submit" className="sm" disabled={busy || !name.trim()}>
          {busy ? 'Adding…' : 'Add owner'}
        </button>
      </form>
      {owners.length > 0 && (
        <ul className="teamlist" style={{ margin: 0, display: 'grid', gap: '0.45rem' }}>
          {owners.map((o) => <RegisteredOwnerRow key={o.id} tid={tid} owner={o} />)}
        </ul>
      )}
    </details>
  );
}

function RegisteredOwnerRow({ tid, owner }: { tid: string; owner: TournamentOwner }) {
  const qc = useQueryClient();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  return (
    <li className="row" style={{ gap: '0.6rem', alignItems: 'center', justifyContent: 'space-between', padding: '0.45rem 0', borderBottom: '1px solid var(--line)' }}>
      <div className="row" style={{ gap: '0.55rem', alignItems: 'center' }}>
        {owner.photoUrl
          ? <img src={owner.photoUrl} alt={owner.name} style={{ width: 36, height: 36, borderRadius: '50%', objectFit: 'cover', border: '1px solid var(--line)' }} />
          : <div style={{ width: 36, height: 36, borderRadius: '50%', background: 'var(--surface-2, #e5e7eb)', display: 'grid', placeItems: 'center', fontWeight: 700, fontSize: '0.9rem' }}>{owner.name.charAt(0).toUpperCase()}</div>}
        <strong>{owner.name}</strong>
      </div>
      <div className="btn-row" style={{ alignItems: 'center' }}>
        <label className="button secondary sm" style={{ margin: 0, fontWeight: 500 }}>
          {owner.photoUrl ? 'Change pic' : 'Add pic'}
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            style={{ position: 'absolute', left: -9999 }}
            onChange={async (e) => {
              const f = e.target.files?.[0];
              e.target.value = '';
              if (!f) return;
              if (f.size > 5 * 1024 * 1024) { setError('The image is bigger than 5 MB.'); return; }
              setError(null); setBusy(true);
              try {
                await upload<TournamentOwner>(`/api/v1/tournaments/${tid}/owners/${owner.id}/photo`, f);
                qc.invalidateQueries({ queryKey: ['owners', tid] });
              } catch (err) {
                setError(err instanceof ApiError ? err.message : 'Upload failed.');
              } finally {
                setBusy(false);
              }
            }}
          />
        </label>
        {owner.photoUrl && (
          <button type="button" className="secondary sm" disabled={busy} onClick={async () => {
            setError(null); setBusy(true);
            try {
              await api(`/api/v1/tournaments/${tid}/owners/${owner.id}/photo`, { method: 'DELETE' });
              qc.invalidateQueries({ queryKey: ['owners', tid] });
            } catch (err) {
              setError(err instanceof ApiError ? err.message : 'Could not remove pic.');
            } finally {
              setBusy(false);
            }
          }}>Remove pic</button>
        )}
        <button type="button" className="danger sm" disabled={busy} onClick={async () => {
          setError(null); setBusy(true);
          try {
            await api(`/api/v1/tournaments/${tid}/owners/${owner.id}`, { method: 'DELETE' });
            qc.invalidateQueries({ queryKey: ['owners', tid] });
          } catch (err) {
            setError(err instanceof ApiError ? err.message : 'Could not remove owner.');
          } finally {
            setBusy(false);
          }
        }}>Remove</button>
      </div>
      {error && <div className="alert error" role="alert" style={{ width: '100%', marginBottom: 0 }}>{error}</div>}
    </li>
  );
}

function PurchasedPlayersPanel({ teams, squads, selectedTeamId, onSelect }: {
  teams: AuctionTeamView[];
  squads: SquadView[];
  selectedTeamId: string | null;
  onSelect: (teamId: string) => void;
}) {
  if (teams.length === 0) return null;
  const activeId = selectedTeamId ?? teams[0].teamId;
  const selectedTeam = teams.find((t) => t.teamId === activeId) ?? teams[0];
  const selectedSquad = squads.find((s) => s.teamId === selectedTeam.teamId);
  const activeMembers = (selectedSquad?.members ?? []).filter((m) => m.status === 'ACTIVE');

  return (
    <section className="card" style={{ marginTop: '0.25rem' }}>
      <div className="row spread" style={{ marginBottom: '0.75rem', flexWrap: 'wrap', gap: '0.5rem' }}>
        <div>
          <h2 style={{ margin: 0 }}>Purchased players &amp; squads</h2>
          <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.85rem' }}>
            Tap a team to inspect bought players, buy prices, and category fills.
          </p>
        </div>
        <span className="status-pill ok">
          {teams.reduce((sum, t) => sum + t.filled, 0)}/{teams.reduce((sum, t) => sum + t.squadSize, 0)} filled
        </span>
      </div>

      <div className="team-status-mini-grid idle-grid" style={{ marginBottom: '0.9rem' }}>
        {teams.map((t) => {
          const active = t.teamId === selectedTeam.teamId;
          const left = Math.max(0, t.squadSize - t.filled);
          return (
            <button
              key={t.teamId}
              type="button"
              className={`team-status-mini${active ? ' active' : ''}`}
              onClick={() => onSelect(t.teamId)}
              title={`${t.name}: ${t.pointsLeft.toLocaleString('en-IN')} pts left, ${t.filled}/${t.squadSize} filled`}
            >
              <TeamBadge shortCode={t.name.slice(0, 3).toUpperCase()} logoUrl={t.logoUrl ?? null} size="sm" />
              <span className="team-status-mini-name">{t.name}</span>
              <span className="team-status-mini-meta" style={{ color: 'var(--emerald, #10b981)', fontWeight: 700, whiteSpace: 'nowrap' }}>
                {t.pointsLeft.toLocaleString('en-IN')}&nbsp;pts
              </span>
              <span className="team-status-mini-meta">
                {t.filled} bought · {left} left
              </span>
            </button>
          );
        })}
      </div>

      <div style={{ background: 'var(--bg)', border: '1px solid var(--line)', borderRadius: 12, padding: '0.85rem 1rem' }}>
        <div className="row spread" style={{ flexWrap: 'wrap', gap: '0.5rem', marginBottom: '0.6rem' }}>
          <div className="row" style={{ gap: '0.5rem', alignItems: 'center' }}>
            {selectedTeam.logoUrl
              ? <img src={selectedTeam.logoUrl} alt="" width={28} height={28} className="badge sm" style={{ objectFit: 'cover' }} />
              : <span className="badge sm" aria-hidden>{selectedTeam.name.charAt(0).toUpperCase()}</span>}
            <strong>{selectedTeam.name}</strong>
            <span className="status-pill ok" style={{ fontSize: '0.75rem' }}>
              Bought {selectedTeam.filled} · Remaining {Math.max(0, selectedTeam.squadSize - selectedTeam.filled)}
            </span>
          </div>
          <div style={{ fontSize: '0.85rem', fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>
            <span className="muted">Remaining: </span>
            <strong style={{ color: 'var(--emerald, #10b981)', whiteSpace: 'nowrap' }}>{selectedTeam.pointsLeft.toLocaleString('en-IN')}&nbsp;pts</strong>
            {selectedSquad && (
              <>
                <span className="muted"> · Spent: </span>
                <strong style={{ whiteSpace: 'nowrap' }}>{selectedSquad.spent.toLocaleString('en-IN')}&nbsp;pts</strong>
              </>
            )}
          </div>
        </div>
        <RoleFillChips counts={selectedTeam.roleCounts} limits={selectedTeam.roleLimits} align="start" />

        {activeMembers.length === 0 ? (
          <p className="muted" style={{ margin: '0.8rem 0 0', fontSize: '0.9rem' }}>No players purchased yet.</p>
        ) : (
          <ul className="teamlist" style={{ marginTop: '0.75rem' }}>
            {activeMembers.map((m) => (
              <li key={m.memberId} className="squad-player-row">
                {m.photoUrl ? (
                  <img
                    src={m.photoUrl}
                    alt={m.name}
                    width={36}
                    height={36}
                    style={{ width: 36, height: 36, borderRadius: '50%', objectFit: 'cover', flexShrink: 0, border: '1px solid var(--line)' }}
                  />
                ) : (
                  <span
                    className="badge sm"
                    aria-hidden
                    style={{ width: 36, height: 36, borderRadius: '50%', flexShrink: 0 }}
                  >
                    {m.name.charAt(0).toUpperCase()}
                  </span>
                )}
                <span className="squad-player-name">{m.name}</span>
                <span className="role-pill">{ROLE_LABEL[m.role] ?? m.role}</span>
                <span className="mono-num squad-player-price">
                  {m.price.toLocaleString('en-IN')}&nbsp;pts
                </span>
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}

function TopUpRow({ teams, used, max, pointsPerTeam, busy, onActivate }: {
  teams: AuctionTeamView[]; used: number; max: number; pointsPerTeam: number; busy: boolean; onActivate: (teamId: string) => void;
}) {
  const [teamId, setTeamId] = useState('');
  if (used >= max) return <p className="muted" style={{ margin: 0 }}>All {max} top-ups used.</p>;
  return (
    <div className="row">
      <div className="field" style={{ margin: 0, flex: 1, minWidth: 200 }}>
        <label htmlFor="topup-team">Top-up ({used} of {max} used, +{pointsPerTeam} pts)</label>
        <select id="topup-team" value={teamId} onChange={(e) => setTeamId(e.target.value)}>
          <option value="">Choose a team</option>
          {teams.map((t) => <option key={t.teamId} value={t.teamId}>{t.name}</option>)}
        </select>
      </div>
      <button className="secondary" disabled={busy || !teamId} onClick={() => onActivate(teamId)} style={{ alignSelf: 'flex-end' }}>
        Activate top-up
      </button>
    </div>
  );
}

function ResetAuctionCard({ tid, version, openSignal = 0 }: { tid: string; version: string; openSignal?: number }) {
  const qc = useQueryClient();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [confirmText, setConfirmText] = useState('');
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);
  const cardRef = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (openSignal > 0) {
      setOpen(true);
      setErr(null);
      cardRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'center' });
    }
  }, [openSignal]);

  const canConfirm = reason.trim().length >= 5 && confirmText.trim() === 'RESET AUCTION';

  async function reset() {
    setErr(null);
    setBusy(true);
    try {
      await api<void>(`/api/v1/tournaments/${tid}/auction/reset`, {
        method: 'POST',
        headers: { 'If-Match': version },
        body: { reason: reason.trim(), confirmText: confirmText.trim() },
      });
      setOpen(false);
      setReason('');
      setConfirmText('');
      qc.removeQueries({ queryKey: ['auction', tid] });
      qc.invalidateQueries({ queryKey: ['auction', tid] });
      qc.invalidateQueries({ queryKey: ['squads', tid] });
      qc.invalidateQueries({ queryKey: ['tournament', tid] });
      qc.invalidateQueries({ queryKey: ['tournaments'] });
      qc.invalidateQueries({ queryKey: ['rules', tid] });
      qc.invalidateQueries({ queryKey: ['fixtures', tid] });
    } catch (e) {
      setErr(e instanceof ApiError ? e.message : 'Could not stop & reset the auction.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <section ref={cardRef} className="card" style={{ borderColor: 'rgba(239, 68, 68, 0.35)' }}>
      <div className="row spread" style={{ flexWrap: 'wrap', gap: '0.6rem' }}>
        <div>
          <strong style={{ color: '#fca5a5' }}>Stop &amp; start a new auction</strong>
          <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.85rem' }}>
            Clears all current bids, sold players, and team purses so you can start a fresh auction (blocked once lineups or matches start).
          </p>
        </div>
        {!open && (
          <button type="button" className="secondary sm" style={{ borderColor: 'rgba(239, 68, 68, 0.45)', color: '#fca5a5' }}
                  onClick={() => { setOpen(true); setErr(null); }}>
            Stop auction &amp; start new
          </button>
        )}
      </div>

      {open && (
        <div className="alert warn" style={{ marginTop: '0.85rem', marginBottom: 0 }}>
          <p style={{ marginTop: 0 }}>
            <strong>Dual confirmation required:</strong> This will erase all sold lots, bids, and purse entries from this auction.
          </p>
          {err && <div className="alert error" role="alert">{err}</div>}
          <div className="grid2">
            <div className="field">
              <label htmlFor="reset-reason">Reason (min 5 characters)</label>
              <input id="reset-reason" value={reason} onChange={(e) => setReason(e.target.value)}
                     placeholder="e.g. Wrong base price set" />
            </div>
            <div className="field">
              <label htmlFor="reset-confirm">Type RESET AUCTION to confirm</label>
              <input id="reset-confirm" value={confirmText} onChange={(e) => setConfirmText(e.target.value)}
                     placeholder="RESET AUCTION" />
            </div>
          </div>
          <div className="btn-row">
            <button type="button" disabled={busy || !canConfirm} onClick={reset}
                    style={{ background: '#dc2626', borderColor: '#dc2626' }}>
              {busy ? 'Resetting…' : 'Confirm Stop & Reset'}
            </button>
            <button type="button" className="secondary" disabled={busy}
                    onClick={() => { setOpen(false); setReason(''); setConfirmText(''); setErr(null); }}>
              Cancel
            </button>
          </div>
        </div>
      )}
    </section>
  );
}

function StartAuction({ tid, error, busy, onError, onStarted, setBusy }: {
  tid: string; error: string | null; busy: boolean; onError: (e: string | null) => void;
  onStarted: (s: AuctionStateView) => void; setBusy: (b: boolean) => void;
}) {
  const qc = useQueryClient();
  const [search, setSearch] = useState('');
  const [selectedTeamId, setSelectedTeamId] = useState('');
  const [captainBusy, setCaptainBusy] = useState(false);
  const [captainNotice, setCaptainNotice] = useState<string | null>(null);
  const [captainErr, setCaptainErr] = useState<string | null>(null);

  const squadsQ = useQuery({
    queryKey: ['squads', tid],
    queryFn: () => api<SquadView[]>(`/api/v1/tournaments/${tid}/squads`),
  });
  const approvedQ = useQuery({
    queryKey: ['applicants', tid, 'APPROVED'],
    queryFn: () => api<{ id: string; name: string; approvedRole: string | null; isCaptain?: boolean }[]>(`/api/v1/tournaments/${tid}/applicants?status=APPROVED`),
  });
  const teamsQ = useQuery({
    queryKey: ['teams', tid],
    queryFn: () => api<Team[]>(`/api/v1/tournaments/${tid}/teams`),
  });
  const ownersQ = useQuery({
    queryKey: ['owners', tid],
    queryFn: () => api<TournamentOwner[]>(`/api/v1/tournaments/${tid}/owners`),
  });
  const registeredOwners = Array.isArray(ownersQ.data) ? ownersQ.data : [];
  const teams = Array.isArray(squadsQ.data) ? squadsQ.data : [];
  const savedOwnerNames = registeredOwners.length > 0
    ? registeredOwners.map((o) => o.name)
    : (Array.isArray(teamsQ.data) ? teamsQ.data : [])
        .filter((t) => teams.some((s) => s.teamId === t.id && !s.members.some((m) => m.status === 'ACTIVE')) && t.ownerName?.trim())
        .map((t) => t.ownerName!.trim());
  const openTeams = teams.filter(t => !t.members.some(m => m.status === 'ACTIVE' && m.acquiredVia === 'CAPTAIN'));
  const captainTeam = openTeams.find(t => t.teamId === selectedTeamId) ?? openTeams[0];
  const assignedIds = new Set(
    teams.flatMap((s) => s.members.filter((m) => m.status === 'ACTIVE').map((m) => m.applicantId)),
  );
  const captains = teams.flatMap((s) =>
    s.members.filter((m) => m.status === 'ACTIVE' && m.acquiredVia === 'CAPTAIN').map((m) => ({
      teamName: s.teamName,
      playerName: m.name,
      role: m.role,
      price: m.price,
    })),
  );
  const eligiblePlayers = (Array.isArray(approvedQ.data) ? approvedQ.data : [])
    .filter((p) => !assignedIds.has(p.id));
  const captainOnlyPlayers = eligiblePlayers.filter((p) => p.isCaptain);
  const hasDesignatedCaptains = captainOnlyPlayers.length > 0;
  const candidatePlayers = hasDesignatedCaptains ? captainOnlyPlayers : eligiblePlayers;
  const availablePlayers = candidatePlayers
    .filter((p) => !search.trim() || p.name.toLowerCase().includes(search.trim().toLowerCase()));

  async function assignCaptain(applicantId: string, playerName: string) {
    const teamId = captainTeam?.teamId;
    if (!teamId) {
      setCaptainErr('Select a team first.');
      return;
    }
    setCaptainErr(null);
    setCaptainNotice(null);
    setCaptainBusy(true);
    try {
      await api(`/api/v1/tournaments/${tid}/squads/assign-captain`, {
        method: 'POST',
        headers: { 'Idempotency-Key': newKey() },
        body: { teamId, applicantId },
      });
      const teamName = teams.find((t) => t.teamId === teamId)?.teamName ?? 'team';
      setCaptainNotice(`Assigned ${playerName} as captain of ${teamName} at their base price.`);
      qc.invalidateQueries({ queryKey: ['squads', tid] });
    } catch (e) {
      setCaptainErr(e instanceof ApiError ? e.message : 'Could not assign captain.');
    } finally {
      setCaptainBusy(false);
    }
  }

  async function start() {
    onError(null); setBusy(true);
    try {
      onStarted(await api<AuctionStateView>(`/api/v1/tournaments/${tid}/auction/start`, { method: 'POST' }));
    } catch (e) {
      onError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }
  return (
    <div style={{ display: 'grid', gap: '1rem' }}>
      <div className="card lot-stage broadcast-stage" style={{ textAlign: 'left' }}>
        <span className="broadcast-pill gold" style={{ marginBottom: '0.7rem' }}>Pre-Auction</span>
        <h2 style={{ margin: '0 0 0.4rem' }}>Start the auction</h2>
        {error && <div className="alert error" role="alert">{error}</div>}
        <p className="muted" style={{ marginBottom: '1rem' }}>This locks the settings and the approved pool.</p>
        <button onClick={start} disabled={busy}>Start auction</button>
      </div>

      <OwnerRegistrationCard tid={tid} targetCount={teams.length} owners={registeredOwners} />

      <ChitthiDraw key={tid} tid={tid} teams={teams}
        players={Array.isArray(approvedQ.data) ? approvedQ.data : []}
        savedOwnerNames={savedOwnerNames}
        registeredOwners={registeredOwners} />
      <section className="card" style={{ textAlign: 'left' }}>
        <h3 style={{ marginTop: 0, marginBottom: '0.25rem' }}>Assign team captains (optional)</h3>
        <p className="muted" style={{ marginTop: 0, fontSize: '0.88rem' }}>
          Search an approved captain and assign them to a team (deducted at their base price). They will be skipped in the live auction and deducted from the team purse.
        </p>
        {captainErr && <div className="alert error" role="alert">{captainErr}</div>}
        {captainNotice && <p className="tick" style={{ marginTop: 0 }}>✓ {captainNotice}</p>}

        <div className="grid2" style={{ gap: '0.75rem 0.9rem', marginBottom: '0.75rem' }}>
          <div className="field" style={{ marginBottom: 0 }}>
            <label htmlFor="captain-team">Team</label>
            <select
              id="captain-team"
              value={captainTeam?.teamId || ''}
              onChange={(e) => setSelectedTeamId(e.target.value)}
            >
              {openTeams.map((t) => (
                <option key={t.teamId} value={t.teamId}>{t.teamName}</option>
              ))}
            </select>
          </div>
          <div className="field" style={{ marginBottom: 0 }}>
            <label htmlFor="captain-search">Search approved player</label>
            <input
              id="captain-search"
              placeholder="Type player name…"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        </div>

        {hasDesignatedCaptains && (
          <p className="muted" style={{ marginTop: 0, marginBottom: '0.6rem', fontSize: '0.85rem' }}>
            Showing captains uploaded from Excel — other players are not required here.
          </p>
        )}

        {availablePlayers.length === 0 ? (
          <p className="muted" style={{ fontSize: '0.88rem' }}>No unassigned approved players match your search.</p>
        ) : (
          <ul className="teamlist" style={{ maxHeight: 240, overflowY: 'auto', margin: 0 }}>
            {availablePlayers.slice(0, 20).map((p) => (
              <li key={p.id} className="row spread" style={{ padding: '0.45rem 0', borderBottom: '1px solid var(--line)' }}>
                <div>
                  <strong>{p.name}</strong>
                  {(p.isCaptain || p.approvedRole) && (
                    <span className="muted" style={{ marginLeft: '0.5rem', fontSize: '0.82rem' }}>
                      {p.isCaptain ? 'Captain' : (ROLE_LABEL[p.approvedRole!] ?? p.approvedRole)}
                    </span>
                  )}
                </div>
                <button
                  type="button"
                  className="secondary sm"
                  disabled={captainBusy || openTeams.length === 0}
                  onClick={() => assignCaptain(p.id, p.name)}
                >
                  Assign as captain
                </button>
              </li>
            ))}
          </ul>
        )}

        {captains.length > 0 && (
          <div style={{ marginTop: '0.9rem' }}>
            <strong style={{ fontSize: '0.88rem' }}>Assigned captains ({captains.length})</strong>
            <ul style={{ margin: '0.35rem 0 0', paddingLeft: '1.2rem', fontSize: '0.88rem' }}>
              {captains.map((c, idx) => (
                <li key={idx}>
                  {c.playerName} → <strong>{c.teamName}</strong> ({ROLE_LABEL[c.role] ?? c.role}, base price {c.price})
                </li>
              ))}
            </ul>
          </div>
        )}
      </section>
    </div>
  );
}
