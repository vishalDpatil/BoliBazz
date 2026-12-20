# Frontend source: web/src/features/auction

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/src/features/auction/AuctionControlPage.tsx` | 595 |
| `web/src/features/auction/AuctionHistoryPage.tsx` | 150 |
| `web/src/features/auction/BigScreenMatchView.tsx` | 124 |
| `web/src/features/auction/BigScreenPage.tsx` | 176 |
| `web/src/features/auction/FinishedSquadCycle.tsx` | 65 |
| `web/src/features/auction/ReplacementDialog.tsx` | 94 |
| `web/src/features/auction/SquadsPage.tsx` | 232 |
| `web/src/features/auction/ViewerAuctionPage.tsx` | 191 |
| `web/src/features/auction/auction.css` | 507 |
| `web/src/features/auction/shared.test.ts` | 15 |
| `web/src/features/auction/shared.ts` | 80 |

<!-- FILE: web/src/features/auction/AuctionControlPage.tsx -->
### `web/src/features/auction/AuctionControlPage.tsx`
```tsx
import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { ApiError, api, newKey, type AuctionCloseResult, type AuctionStateView, type AuctionTeamView, type SquadView } from '../../api';
import { BLOCKED_LABEL, ROLE_LABEL } from './shared';
import './auction.css';

/** S18: auction control, organizer, phone and laptop. "Tap a team": one tap on a team tile records that
 * team's bid at the lot's next valid amount; no amount entry or confirmation for a bid (LLD §B.6). */
export function AuctionControlPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ['auction', tid], queryFn: () => api<AuctionStateView>(`/api/v1/tournaments/${tid}/auction`) });
  const squadsQ = useQuery({ queryKey: ['squads', tid], queryFn: () => api<SquadView[]>(`/api/v1/tournaments/${tid}/squads`), enabled: !!q.data });
  const [error, setError] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [sales, setSales] = useState<AuctionCloseResult['automaticSales']>([]);
  const [busy, setBusy] = useState(false);
  const [confirmSold, setConfirmSold] = useState(false);
  const [selectedSquadTeamId, setSelectedSquadTeamId] = useState<string | null>(null);

  const state = q.data;

  function setState(s: AuctionStateView) {
    qc.setQueryData(['auction', tid], s);
    setConfirmSold(false);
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
  if (!state) return <p className="muted">Loading auction…</p>;
  if (state.status === 'FINISHED') {
    return (
      <div className="auction-shell">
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

  const next = () => run(() => api<AuctionStateView>(path('/next'), {
    method: 'POST', headers: { 'If-Match': version, 'Idempotency-Key': newKey() },
  }));

  const close = () => run(async () => {
    const r = await api<AuctionCloseResult>(path(`/lots/${state.lot!.lotId}/close`), {
      method: 'POST', headers: { 'If-Match': version, 'Idempotency-Key': newKey() },
    });
    setSales(r.automaticSales);
    qc.invalidateQueries({ queryKey: ['squads', tid] });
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

  const lot = state.lot;
  const hasBid = !!lot?.highestBid;
  const setProgress = state.setProgress;
  const pct = setProgress && setProgress.total > 0
    ? Math.round(((setProgress.total - setProgress.left) / setProgress.total) * 100)
    : 0;

  return (
    <div className="auction-shell">
      {toast && <div className="alert warn">{toast}</div>}
      {error && <div className="alert error" role="alert">{error}</div>}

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

      <div className="control-header-card">
        <div className="row spread">
          <span className="broadcast-pill">
            <span className="live-pulse" aria-hidden />
            Organizer Console
          </span>
          <p className="muted" style={{ margin: 0, fontSize: '0.92rem', fontWeight: 600 }}>
            Round {state.round}{state.currentRole ? ` · ${ROLE_LABEL[state.currentRole] ?? state.currentRole}` : ''}
            {setProgress && ` (${setProgress.left} of ${setProgress.total} left)`}
          </p>
        </div>
        {setProgress && (
          <div className="progress-track" aria-hidden>
            <div className="progress-fill" style={{ width: `${pct}%` }} />
          </div>
        )}
      </div>

      {lot ? (
        <div className="tap-team">
          <div className="card lot-stage">
            {lot.photoUrl
              ? <img src={lot.photoUrl} alt="" className="lot-photo" style={{ width: 96, height: 96 }} />
              : <div className="lot-photo placeholder" style={{ width: 96, height: 96, fontSize: '1.6rem' }} aria-hidden>{lot.name.charAt(0).toUpperCase()}</div>}
            <h2 className="lot-name" style={{ fontSize: '1.4rem', margin: '0.2rem 0 0.5rem' }}>{lot.name}</h2>
            <span className="role-pill">{ROLE_LABEL[lot.role] ?? lot.role}</span>
            {lot.priceGroup && <span className="role-pill">{lot.priceGroup}</span>}
            <span className="role-pill">Opening {lot.openingPrice}</span>
          </div>

          <p className="leader-line">
            {lot.highestBid ? <><strong>{lot.highestBid.teamName}</strong> leads · {lot.highestBid.amount} pts</> : 'No bids yet'}
          </p>

          <div className="next-bid">
            <div className="amount">Next bid · {lot.nextValidBid} pts</div>
            <div className="sub">Tap the team that called {lot.nextValidBid}</div>
          </div>

          <TapTeamGrid
            teams={state.teams}
            leaderId={lot.highestBid?.teamId ?? null}
            currentBid={lot.highestBid?.amount ?? null}
            nextValidBid={lot.nextValidBid}
            busy={busy}
            onTap={bidFrom}
          />

          <div className="row" style={{ marginTop: '0.8rem' }}>
            <button className="secondary" onClick={undo} disabled={busy || !hasBid}>Undo last bid</button>
          </div>

          {confirmSold ? (
            <div className="card sold-confirm" style={{ marginTop: '0.8rem' }}>
              <p>Sell <strong>{lot.name}</strong> to <strong>{lot.highestBid!.teamName}</strong> for <strong>{lot.highestBid!.amount} pts</strong>?</p>
              <div className="row">
                <button onClick={close} disabled={busy}>Confirm sold</button>
                <button className="secondary" onClick={() => setConfirmSold(false)} disabled={busy}>Cancel</button>
              </div>
            </div>
          ) : (
            <div className="row" style={{ marginTop: '0.6rem' }}>
              {hasBid
                ? <button onClick={() => setConfirmSold(true)} disabled={busy}>Mark sold</button>
                : <>
                    <button disabled>Mark sold</button>
                    <button className="secondary" onClick={close} disabled={busy}>Pass (no bid)</button>
                  </>}
            </div>
          )}
        </div>
      ) : (
        <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: '0.85rem' }}>
          <div className="row spread">
            <div>
              <h2 style={{ margin: '0 0 0.2rem' }}>Ready for next lot</h2>
              <p className="muted" style={{ margin: 0 }}>Between players.</p>
            </div>
            <button onClick={next} disabled={busy}>Next player</button>
          </div>
          {state.topups.max > 0 && (
            <div style={{ borderTop: '1px solid var(--line, rgba(148,163,184,0.14))', paddingTop: '0.85rem' }}>
              <TopUpRow teams={state.teams} used={state.topups.used} max={state.topups.max}
                        pointsPerTeam={state.topups.pointsPerTeam} busy={busy} onActivate={topUp} />
            </div>
          )}
        </div>
      )}

      <PurchasedPlayersPanel
        teams={state.teams}
        squads={squadsQ.data ?? []}
        selectedTeamId={selectedSquadTeamId ?? state.teams[0]?.teamId ?? null}
        onSelect={setSelectedSquadTeamId}
      />

      <ResetAuctionCard tid={tid!} version={version} />
    </div>
  );
}

const SHORT_ROLE: Record<string, string> = { BATSMAN: 'Bat', BOWLER: 'Bowl', ALL_ROUNDER: 'AR' };

function RoleFillChips({ counts, limits, leading = false }: {
  counts: Record<string, number>;
  limits: Record<string, { min: number; max: number }>;
  leading?: boolean;
}) {
  return (
    <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.25rem', justifyContent: 'center', marginTop: '0.25rem' }}>
      {(['BATSMAN', 'BOWLER', 'ALL_ROUNDER'] as const).map((r) => {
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

      <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.45rem', marginBottom: '0.9rem' }}>
        {teams.map((t) => {
          const active = t.teamId === selectedTeam.teamId;
          const left = Math.max(0, t.squadSize - t.filled);
          return (
            <button
              key={t.teamId}
              type="button"
              className={active ? 'sm' : 'secondary sm'}
              onClick={() => onSelect(t.teamId)}
              style={{ display: 'inline-flex', alignItems: 'center', gap: '0.4rem' }}
            >
              <span>{t.name}</span>
              <span style={{ fontFamily: "'JetBrains Mono', ui-monospace, monospace", opacity: 0.9, fontSize: '0.78rem' }}>
                Bought {t.filled} · Left {left}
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
            <strong style={{ color: 'var(--emerald, #10b981)' }}>{selectedTeam.pointsLeft.toLocaleString('en-IN')} pts</strong>
            {selectedSquad && (
              <>
                <span className="muted"> · Spent: </span>
                <strong>{selectedSquad.spent.toLocaleString('en-IN')} pts</strong>
              </>
            )}
          </div>
        </div>
        <RoleFillChips counts={selectedTeam.roleCounts} limits={selectedTeam.roleLimits} />

        {activeMembers.length === 0 ? (
          <p className="muted" style={{ margin: '0.8rem 0 0', fontSize: '0.9rem' }}>No players purchased yet.</p>
        ) : (
          <ul className="teamlist" style={{ marginTop: '0.75rem' }}>
            {activeMembers.map((m) => (
              <li key={m.memberId} style={{ padding: '0.5rem 0.65rem' }}>
                <span className="flex-1" style={{ fontWeight: 600 }}>{m.name}</span>
                <span className="role-pill" style={{ marginRight: '0.4rem' }}>{ROLE_LABEL[m.role] ?? m.role}</span>
                <span className="mono-num" style={{ color: 'var(--emerald, #10b981)', fontWeight: 700 }}>
                  {m.price.toLocaleString('en-IN')} pts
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

function ResetAuctionCard({ tid, version }: { tid: string; version: string }) {
  const qc = useQueryClient();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [confirmText, setConfirmText] = useState('');
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);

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
    <section className="card" style={{ borderColor: 'rgba(239, 68, 68, 0.35)' }}>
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
    <div className="card lot-stage broadcast-stage" style={{ textAlign: 'left' }}>
      <span className="broadcast-pill gold" style={{ marginBottom: '0.7rem' }}>Pre-Auction</span>
      <h2 style={{ margin: '0 0 0.4rem' }}>Start the auction</h2>
      {error && <div className="alert error" role="alert">{error}</div>}
      <p className="muted" style={{ marginBottom: '1rem' }}>This locks the settings and the approved pool (C-38).</p>
      <button onClick={start} disabled={busy}>Start auction</button>
    </div>
  );
}
```

<!-- FILE: web/src/features/auction/AuctionHistoryPage.tsx -->
### `web/src/features/auction/AuctionHistoryPage.tsx`
```tsx
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { api, type AuctionEventView } from '../../api';
import { EVENT_LABEL } from './shared';
import './auction.css';

const PAGE_SIZE = 500;

function eventTone(type: string): string {
  if (type === 'SOLD' || type === 'AUTOMATIC_SALE' || type === 'AUCTION_FINISHED') return 'ok';
  if (type === 'BID_BLOCKED' || type === 'PLAYER_WITHDRAWN' || type === 'UNSOLD') return 'bad';
  if (type === 'BID_UNDONE' || type === 'TOPUP' || type === 'REPLACEMENT') return 'warn';
  return '';
}

/** S19: auction history, organizer. Filterable by type, team, amount, actor, time (AC-RND-06). LLD §B.6.
 * Pages through `afterSeq` (same cursor the viewer screens use) so a large tournament's full history loads,
 * instead of silently stopping at the first page. */
export function AuctionHistoryPage() {
  const { tid } = useParams();
  const [events, setEvents] = useState<AuctionEventView[]>([]);
  const [loading, setLoading] = useState(false);
  const [hasMore, setHasMore] = useState(true);
  const seqRef = useRef(0);

  const loadMore = useCallback(async () => {
    if (!tid) return;
    setLoading(true);
    try {
      const page = await api<AuctionEventView[]>(`/api/v1/tournaments/${tid}/auction/history?afterSeq=${seqRef.current}&limit=${PAGE_SIZE}`);
      if (page.length > 0) seqRef.current = page[page.length - 1].seq;
      setEvents((prev) => [...prev, ...page]);
      setHasMore(page.length === PAGE_SIZE);
    } finally {
      setLoading(false);
    }
  }, [tid]);

  useEffect(() => {
    seqRef.current = 0;
    setEvents([]);
    setHasMore(true);
    loadMore();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tid]);

  const [type, setType] = useState('');
  const [team, setTeam] = useState('');
  const [actor, setActor] = useState('');
  const [minAmount, setMinAmount] = useState('');

  const types = useMemo(() => [...new Set(events.map((e) => e.type))].sort(), [events]);
  const teams = useMemo(() => [...new Set(events.map((e) => e.teamName).filter(Boolean))].sort(), [events]);
  const actors = useMemo(() => [...new Set(events.map((e) => e.actorType))].sort(), [events]);

  const filtered = events.filter((e) =>
    (!type || e.type === type) &&
    (!team || e.teamName === team) &&
    (!actor || e.actorType === actor) &&
    (!minAmount || (e.amount ?? 0) >= Number(minAmount)));

  return (
    <div className="auction-shell">
      <div className="card">
        <div className="row spread" style={{ marginBottom: '0.8rem' }}>
          <h2 style={{ margin: 0 }}>Auction Event Log</h2>
          <span className="broadcast-pill neutral">{filtered.length} events</span>
        </div>
        <div className="filter-bar" style={{ marginBottom: 0 }}>
          <div className="field" style={{ margin: 0 }}>
            <label htmlFor="f-type">Type</label>
            <select id="f-type" value={type} onChange={(e) => setType(e.target.value)}>
              <option value="">All</option>
              {types.map((t) => <option key={t} value={t}>{EVENT_LABEL[t] ?? t}</option>)}
            </select>
          </div>
          <div className="field" style={{ margin: 0 }}>
            <label htmlFor="f-team">Team</label>
            <select id="f-team" value={team} onChange={(e) => setTeam(e.target.value)}>
              <option value="">All</option>
              {teams.map((t) => <option key={t} value={t}>{t}</option>)}
            </select>
          </div>
          <div className="field" style={{ margin: 0 }}>
            <label htmlFor="f-actor">Actor</label>
            <select id="f-actor" value={actor} onChange={(e) => setActor(e.target.value)}>
              <option value="">All</option>
              {actors.map((a) => <option key={a} value={a}>{a}</option>)}
            </select>
          </div>
          <div className="field" style={{ margin: 0 }}>
            <label htmlFor="f-amount">Min amount</label>
            <input id="f-amount" type="number" value={minAmount} onChange={(e) => setMinAmount(e.target.value)} />
          </div>
        </div>
      </div>

      {filtered.length === 0 ? (
        <div className="card">
          <p className="muted" style={{ margin: 0 }}>No events match this filter.</p>
        </div>
      ) : (
        <div className="card" style={{ padding: '0.5rem 1rem' }}>
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Event</th>
                  <th>Details</th>
                  <th className="num">Amount</th>
                  <th className="num">Time</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((e) => {
                  const tone = eventTone(e.type);
                  const details = [e.applicantName, e.teamName, e.message].filter(Boolean).join(' · ');
                  return (
                    <tr key={e.seq}>
                      <td>
                        <span className={`status-pill${tone ? ` ${tone}` : ''}`}>
                          {EVENT_LABEL[e.type] ?? e.type}
                        </span>
                      </td>
                      <td>{details || <span className="muted">—</span>}</td>
                      <td className="num mono-num">
                        {e.amount != null ? `₹${e.amount}` : <span className="muted">—</span>}
                      </td>
                      <td className="num muted" style={{ fontSize: '0.8rem', whiteSpace: 'nowrap' }}>
                        {new Date(e.at).toLocaleString('en-IN')}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {hasMore && (
        <div>
          <button type="button" onClick={loadMore} disabled={loading}>
            {loading ? 'Loading…' : 'Load more'}
          </button>
        </div>
      )}
    </div>
  );
}
```

<!-- FILE: web/src/features/auction/BigScreenMatchView.tsx -->
### `web/src/features/auction/BigScreenMatchView.tsx`
```tsx
import { useQuery } from '@tanstack/react-query';
import { api, type PublicMatchScoringView } from '../../api';
import { inningsLabel, MATCH_STATUS_LABEL, oversDisplay } from '../scoring/shared';
import './auction.css';

/** P-15 / BR-DSP-05: 1080p-readable match scoreboard Big Screen mode with zero controls. */
export function BigScreenMatchView({ code, matchId, reconnecting }: { code: string; matchId: string; reconnecting: boolean }) {
  const base = `/api/v1/viewer/${encodeURIComponent(code)}/matches/${matchId}/scoring`;
  const q = useQuery({
    queryKey: ['public-scoring', base],
    queryFn: () => api<PublicMatchScoringView>(base),
    refetchInterval: reconnecting ? 3_000 : false,
  });

  if (!q.data) {
    return (
      <main className="page auction-shell">
        {reconnecting && <div className="alert warn">Reconnecting…</div>}
        <div className="card lot-stage broadcast-stage big-screen">
          <p className="muted" style={{ fontSize: '1.2rem', margin: 0 }}>Loading match scoreboard…</p>
        </div>
      </main>
    );
  }

  const m = q.data;
  const score = m.score;
  const maxBalls = m.oversLimit > 0 ? m.oversLimit * 6 : 0;
  const runsNeeded = m.target != null && score ? Math.max(0, m.target - score.runs) : null;
  const ballsLeft = maxBalls > 0 && score ? Math.max(0, maxBalls - score.legalBalls) : null;
  const batterStats = (id: string | undefined) =>
    id ? m.battingCard.find((b) => b.squadMemberId === id) : undefined;
  const bowlerStats = m.bowler ? m.bowlingCard.find((b) => b.squadMemberId === m.bowler) : undefined;
  const strikerCard = batterStats(m.striker);
  const nonStrikerCard = batterStats(m.nonStriker);

  return (
    <main className="page auction-shell">
      {reconnecting && <div className="alert warn" style={{ fontSize: '1.2rem', textAlign: 'center' }}>Reconnecting…</div>}
      {m.statusMessage && <div className="auction-banner broadcast-banner amber">{m.statusMessage}</div>}
      {m.freeHitPending && <div className="auction-banner broadcast-banner">FREE HIT</div>}

      <div className="broadcast-kicker">
        <span className="broadcast-pill">
          <span className="live-pulse" aria-hidden />
          {MATCH_STATUS_LABEL[m.status] ?? m.status}
        </span>
        <p className="muted" style={{ fontSize: '1.15rem', fontWeight: 700, margin: 0 }}>
          {m.homeTeamName} v {m.awayTeamName}
        </p>
        {inningsLabel(m.currentInnings)
          ? <span className="broadcast-pill gold">{inningsLabel(m.currentInnings)}</span>
          : <span className="broadcast-pill neutral">{m.oversLimit} Overs</span>}
      </div>

      <div className="card lot-stage broadcast-stage big-screen">
        {m.battingTeamName && (
          <h1 className="lot-name" style={{ fontSize: '2.4rem', margin: '0 0 0.3rem' }}>{m.battingTeamName}</h1>
        )}
        <p className="bid-amount match-score-hero">
          {score ? `${score.runs}/${score.wickets}` : '—'}
          <span className="unit">
            {score ? ` (${oversDisplay(score.legalBalls)} / ${m.oversLimit} ov)` : ''}
          </span>
        </p>
        {runsNeeded != null && (
          <div className="match-chase-bar">
            <span>Target {m.target}</span>
            <span>·</span>
            <span>
              Need {runsNeeded} run{runsNeeded === 1 ? '' : 's'}
              {ballsLeft != null ? ` off ${ballsLeft} ball${ballsLeft === 1 ? '' : 's'}` : ''}
            </span>
          </div>
        )}
        {m.lastSixBalls.length > 0 && (
          <div className="ball-strip" style={{ marginTop: '1.6rem' }}>
            {m.lastSixBalls.map((b, i) => (
              <span
                key={i}
                className={`ball-chip${b === 'W' ? ' wicket' : (b.startsWith('NB') || b.startsWith('WD') ? ' extra' : '')}`}
                style={{ minWidth: 56, height: 56, fontSize: '1.35rem' }}
              >
                {b}
              </span>
            ))}
          </div>
        )}
      </div>

      <div className="grid2" style={{ gap: '1rem', fontSize: '1.35rem' }}>
        <section className="card match-player-card">
          <div className="match-player-label">BATTERS</div>
          {m.strikerName ? (
            <div className="row spread" style={{ margin: '0.4rem 0' }}>
              <strong>* {m.strikerName}</strong>
              {strikerCard && <span className="mono-num" style={{ color: 'var(--gold, #fbbf24)', fontWeight: 700 }}>{strikerCard.runs} ({strikerCard.ballsFaced})</span>}
            </div>
          ) : <p className="muted">—</p>}
          {m.nonStrikerName && (
            <div className="row spread" style={{ margin: '0.5rem 0 0' }}>
              <span>{m.nonStrikerName}</span>
              {nonStrikerCard && <span className="mono-num muted">{nonStrikerCard.runs} ({nonStrikerCard.ballsFaced})</span>}
            </div>
          )}
        </section>

        <section className="card match-player-card">
          <div className="match-player-label">BOWLER ({m.bowlingTeamName ?? 'Bowling'})</div>
          {m.bowlerName ? (
            <div className="row spread" style={{ margin: '0.4rem 0' }}>
              <strong>{m.bowlerName}</strong>
              {bowlerStats && (
                <span className="mono-num" style={{ color: 'var(--emerald, #10b981)', fontWeight: 700 }}>
                  {oversDisplay(bowlerStats.legalBalls)}-{bowlerStats.runsConceded}-{bowlerStats.wickets}
                </span>
              )}
            </div>
          ) : <p className="muted">—</p>}
        </section>
      </div>
    </main>
  );
}
```

<!-- FILE: web/src/features/auction/BigScreenPage.tsx -->
### `web/src/features/auction/BigScreenPage.tsx`
```tsx
import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useParams, useSearchParams } from 'react-router-dom';
import { api, type PublicAuctionView, type PublicFixturesView } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import { useTournamentStream } from '../viewer/useTournamentStream';
import { BigScreenMatchView } from './BigScreenMatchView';
import { FinishedSquadCycle } from './FinishedSquadCycle';
import { BANNER_TYPES, bannerText, setProgressText, usePolling } from './shared';
import './auction.css';

/**
 * S23 (enhanced for Module 6): big screen `/v/{code}/big-screen`.
 * Read-only, zero controls (AC-DSP-03), Wake Lock when supported, "Reconnecting..." banner on SSE drop (E-46).
 */
export function BigScreenPage() {
  const { code } = useParams();
  const [search] = useSearchParams();
  const explicitMatchId = search.get('matchId');
  const streamStatus = useTournamentStream(code);

  // Keep TV/projector screen awake while Big Screen is open (PRD §6).
  useEffect(() => {
    let lock: { release: () => Promise<void> } | null = null;
    const nav = navigator as Navigator & { wakeLock?: { request: (t: 'screen') => Promise<{ release: () => Promise<void> }> } };
    nav.wakeLock?.request('screen').then((s) => { lock = s; }).catch(() => {});
    return () => { lock?.release().catch(() => {}); };
  }, []);

  if (explicitMatchId) {
    return <BigScreenMatchView code={code ?? ''} matchId={explicitMatchId} reconnecting={streamStatus === 'reconnecting'} />;
  }

  return <BigScreenAutoView code={code ?? ''} reconnecting={streamStatus === 'reconnecting'} />;
}

function BigScreenAutoView({ code, reconnecting }: { code: string; reconnecting: boolean }) {
  const { data, newEvents } = usePolling<PublicAuctionView, PublicAuctionView['events'][number]>((afterSeq) =>
    api<PublicAuctionView>(`/api/v1/viewer/${encodeURIComponent(code)}/auction?afterSeq=${afterSeq}`));
  const fixtures = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${encodeURIComponent(code)}/fixtures`),
    enabled: data?.status === 'FINISHED',
    refetchInterval: reconnecting ? 10_000 : false,
  });

  const [queue, setQueue] = useState<string[]>([]);
  const [banner, setBanner] = useState<string | null>(null);

  useEffect(() => {
    const matches = newEvents.filter((ev) => BANNER_TYPES.has(ev.type))
      .map(bannerText);
    if (matches.length > 0) setQueue((q) => [...q, ...matches]);
  }, [newEvents]);

  useEffect(() => {
    if (banner !== null || queue.length === 0) return;
    setBanner(queue[0]);
    setQueue((q) => q.slice(1));
    const t = setTimeout(() => setBanner(null), 3000);
    return () => clearTimeout(t);
  }, [queue, banner]);

  if (!data) {
    return (
      <main className="page auction-shell">
        {reconnecting && <div className="alert warn">Reconnecting…</div>}
        <div className="card lot-stage broadcast-stage big-screen">
          <p className="muted" style={{ fontSize: '1.2rem', margin: 0 }}>Loading…</p>
        </div>
      </main>
    );
  }

  if (data.status === 'FINISHED') {
    const liveMatch = fixtures.data?.matches.find(
      (m) => m.id && (m.status === 'LIVE' || m.status === 'SUPER_OVER' || m.status === 'AWAITING_CONFIRMATION' || m.status === 'SUSPENDED'),
    );
    if (liveMatch?.id) {
      return <BigScreenMatchView code={code} matchId={liveMatch.id} reconnecting={reconnecting} />;
    }
    return <FinishedSquadCycle code={code} reconnecting={reconnecting} />;
  }

  const lot = data.lot;
  const setProgress = data.setProgress;
  const pct = setProgress && setProgress.total > 0
    ? Math.round(((setProgress.total - setProgress.left) / setProgress.total) * 100)
    : 0;
  const leadingTeamName = lot?.highestBid?.teamName ?? null;

  return (
    <main className="page auction-shell">
      {reconnecting && <div className="alert warn" style={{ textAlign: 'center', fontSize: '1.1rem' }}>Reconnecting…</div>}
      {banner && <div className="auction-banner broadcast-banner">{banner}</div>}

      <div className="broadcast-kicker">
        <span className="broadcast-pill">
          <span className="live-pulse" aria-hidden />
          Live Auction
        </span>
        <p className="muted" style={{ margin: 0, fontSize: '1.1rem', fontWeight: 600 }}>
          {setProgressText(data.round, setProgress)}
        </p>
        <span className="broadcast-pill gold">Round {data.round}</span>
      </div>

      {setProgress && (
        <div className="progress-track" aria-hidden>
          <div className="progress-fill" style={{ width: `${pct}%` }} />
        </div>
      )}

      {lot ? (
        <div className="card lot-stage broadcast-stage big-screen">
          {lot.photoUrl
            ? <img src={lot.photoUrl} alt="" className="lot-photo" />
            : <div className="lot-photo placeholder" aria-hidden>{lot.name.charAt(0).toUpperCase()}</div>}
          <h1 className="lot-name">{lot.name}</h1>
          <div className="lot-pills">
            <span className="role-pill">{ROLE_LABEL[lot.role] ?? lot.role}</span>
            {lot.priceGroup && <span className="role-pill">{lot.priceGroup}</span>}
            <span className="role-pill opening">Opening {lot.openingPrice}</span>
          </div>

          <div className={`bid-ticker${lot.highestBid ? '' : ' empty'}`}>
            <div className="bid-ticker-label">{lot.highestBid ? 'Current Highest Bid' : 'Awaiting Opening Bid'}</div>
            {lot.highestBid ? (
              <>
                <p className="bid-amount">{lot.highestBid.amount}<span className="unit">pts</span></p>
                <p className="bid-team">{lot.highestBid.teamName}</p>
              </>
            ) : (
              <p className="bid-amount no-bid">Opening at {lot.openingPrice}</p>
            )}
          </div>
          {data.lastBids.length > 0 && (
            <p className="muted" style={{ fontSize: '1.1rem', margin: '0.8rem 0 0' }}>
              Last bids: {data.lastBids.map((b) => `${b.teamName} ${b.amount}`).join(' · ')}
            </p>
          )}
        </div>
      ) : (
        <div className="card lot-stage broadcast-stage big-screen">
          <span className="broadcast-pill neutral" style={{ marginBottom: '0.8rem' }}>Standby</span>
          <h1 className="lot-name">Next up</h1>
          <p className="muted" style={{ fontSize: '1.2rem' }}>All teams</p>
        </div>
      )}

      <div className="purse-strip broadcast-strip">
        {data.teams.map((t) => {
          const isLeading = leadingTeamName === t.name;
          const fillPct = t.squadSize > 0 ? Math.min(100, Math.round((t.filled / t.squadSize) * 100)) : 0;
          return (
            <div key={t.name} className={`purse-card broadcast-purse${isLeading ? ' leading' : ''}`}>
              <div className="row spread" style={{ gap: '0.4rem' }}>
                <div className="name">{t.name}</div>
                {isLeading && <span className="broadcast-pill gold" style={{ padding: '0.1rem 0.45rem', fontSize: '0.65rem' }}>Leading</span>}
              </div>
              <div className="pts">{t.pointsLeft} pts</div>
              <div className="muted" style={{ fontSize: '0.82rem' }}>{t.filled}/{t.squadSize} players</div>
              <div className="muted mono-num" style={{ fontSize: '0.78rem' }}>
                {(['BATSMAN', 'BOWLER', 'ALL_ROUNDER'] as const).map((r) =>
                  `${ROLE_LABEL[r].slice(0, 3)} ${t.roleCounts[r] ?? 0}/${t.roleLimits[r]?.min ?? '–'}–${t.roleLimits[r]?.max ?? '–'}`).join(' · ')}
              </div>
              <div className="purse-meter" aria-hidden>
                <div className="purse-meter-fill" style={{ width: `${fillPct}%` }} />
              </div>
            </div>
          );
        })}
      </div>
    </main>
  );
}
```

<!-- FILE: web/src/features/auction/FinishedSquadCycle.tsx -->
### `web/src/features/auction/FinishedSquadCycle.tsx`
```tsx
import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { api, type PublicSquadView } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import './auction.css';

/** BR-DSP-04: after the auction finishes, cycle each team's squad every 10 s. */
export function FinishedSquadCycle({ code, reconnecting }: { code: string; reconnecting: boolean }) {
  const q = useQuery({
    queryKey: ['public-squads', code],
    queryFn: () => api<PublicSquadView[]>(`/api/v1/viewer/${encodeURIComponent(code)}/squads`),
  });
  const [index, setIndex] = useState(0);

  useEffect(() => {
    const id = setInterval(() => setIndex((i) => i + 1), 10_000);
    return () => clearInterval(id);
  }, []);

  if (!q.data || q.data.length === 0) {
    return (
      <main className="page" style={{ maxWidth: 'none', padding: '1.5rem 2rem' }}>
        <div className="card lot-stage broadcast-stage big-screen">
          <h1 className="lot-name">Auction finished</h1>
        </div>
      </main>
    );
  }
  const team = q.data[index % q.data.length];
  const activeCount = team.members.filter((m) => m.status !== 'WITHDRAWN').length;

  return (
    <main className="page auction-shell" style={{ maxWidth: 'none', padding: '1.5rem 2rem', fontSize: '1.25rem' }}>
      {reconnecting && <div className="alert warn" style={{ textAlign: 'center' }}>Reconnecting…</div>}
      <div className="broadcast-kicker">
        <span className="broadcast-pill gold">Final Squad Showcase</span>
        <span className="muted" style={{ fontWeight: 600 }}>
          Team {(index % q.data.length) + 1} of {q.data.length}
        </span>
        <span className="broadcast-pill neutral">{activeCount} Active</span>
      </div>

      <div className="card lot-stage broadcast-stage" style={{ textAlign: 'left', padding: '1.8rem 2rem' }}>
        <div className="row spread" style={{ marginBottom: '1rem' }}>
          <h1 className="lot-name" style={{ margin: 0 }}>{team.teamName}</h1>
          <span className="broadcast-pill">{team.members.length} Players</span>
        </div>
        <ul className="teamlist">
          {team.members.map((m, i) => (
            <li key={i} style={{ padding: '0.75rem 0' }}>
              <div className="flex-1">
                <strong>{m.name}</strong> {m.status === 'WITHDRAWN' && <span className="muted">(withdrawn)</span>}
                <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.95rem' }}>
                  <span className="role-pill" style={{ marginLeft: 0 }}>{ROLE_LABEL[m.role] ?? m.role}</span>
                  <span> · {m.acquiredVia.toLowerCase()}</span>
                </p>
              </div>
              <span className="mono-num" style={{ fontWeight: 700, color: 'var(--gold, #fbbf24)', fontSize: '1.2rem' }}>{m.price} pts</span>
            </li>
          ))}
        </ul>
      </div>
    </main>
  );
}
```

<!-- FILE: web/src/features/auction/ReplacementDialog.tsx -->
### `web/src/features/auction/ReplacementDialog.tsx`
```tsx
import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ApiError, api, newKey, type RulesView, type SquadReplaceResult, type SquadReplacementCandidate } from '../../api';
import { ROLE_LABEL } from './shared';
import './auction.css';

/** S21: replacement dialog. Candidate list with allowed/blocked roles and reasons; confirm shows the
 * refund/charge amounts (BR-WDR-03: refund = the withdrawn member's sale price, charge = the default base
 * price, per SquadService.replace). LLD §B.6. */
export function ReplacementDialog({ tid, memberId, refundAmount, onDone, onCancel }: {
  tid: string; memberId: string; refundAmount: number; onDone: () => void; onCancel: () => void;
}) {
  const candidates = useQuery({
    queryKey: ['replacement-candidates', tid, memberId],
    queryFn: () => api<SquadReplacementCandidate[]>(`/api/v1/tournaments/${tid}/squads/members/${memberId}/replacement-candidates`),
  });
  // Rules carries the default base price charged for the replacement (BR-WDR-03); already fetched
  // elsewhere in the app (e.g. SetupPage). The refund is the withdrawn member's own sale price.
  const rules = useQuery({ queryKey: ['rules', tid], queryFn: () => api<RulesView>(`/api/v1/tournaments/${tid}/rules`) });
  const [picked, setPicked] = useState<{ applicantId: string; role: string } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function confirm() {
    if (!picked) return;
    setBusy(true); setError(null);
    try {
      await api<SquadReplaceResult>(`/api/v1/tournaments/${tid}/squads/members/${memberId}/replace`, {
        method: 'POST', body: { applicantId: picked.applicantId, role: picked.role }, headers: { 'Idempotency-Key': newKey() },
      });
      onDone();
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  const basePrice = rules.data?.rules.basePrice ?? 0;

  return (
    <div className="auction-dialog-backdrop">
      <div className="card auction-dialog-card" role="dialog" aria-label="Find a replacement">
        <div className="squad-card-header">
          <h3 style={{ margin: 0 }}>Find a replacement</h3>
          <button className="secondary sm" onClick={onCancel}>Cancel</button>
        </div>
        {error && <div className="alert error" role="alert">{error}</div>}

        {picked ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '0.85rem' }}>
            <div className="purse-summary-pills" style={{ marginBottom: 0 }}>
              <span className="purse-stat-chip highlight">
                +{refundAmount.toLocaleString('en-IN')} refunded, −{basePrice.toLocaleString('en-IN')} charged
              </span>
            </div>
            <div className="row">
              <button onClick={confirm} disabled={busy}>Confirm replacement</button>
              <button className="secondary" onClick={() => setPicked(null)} disabled={busy}>Back</button>
            </div>
          </div>
        ) : (
          <ul className="teamlist">
            {(candidates.data ?? []).map((c) => (
              <CandidateRow key={c.applicantId} candidate={c} onPick={(role) => setPicked({ applicantId: c.applicantId, role })} />
            ))}
            {candidates.data?.length === 0 && <p className="muted">No paid, eligible applicants are waiting.</p>}
          </ul>
        )}
      </div>
    </div>
  );
}

function CandidateRow({ candidate, onPick }: { candidate: SquadReplacementCandidate; onPick: (role: string) => void }) {
  return (
    <li>
      <div style={{ flex: 1 }}>
        <strong>{candidate.name}</strong>
        <p className="muted" style={{ margin: '0.15rem 0 0', fontSize: '0.85rem' }}>
          {candidate.allowedRoles.map((r) => ROLE_LABEL[r] ?? r).join(', ') || 'No role available'}
          {candidate.blockedRoles.length > 0 && (
            <> · {candidate.blockedRoles.map((b) => `${ROLE_LABEL[b.role] ?? b.role}: ${b.reason}`).join('; ')}</>
          )}
        </p>
      </div>
      <div className="row">
        {candidate.allowedRoles.map((r) => (
          <button key={r} className="secondary sm" onClick={() => onPick(r)}>{ROLE_LABEL[r] ?? r}</button>
        ))}
      </div>
    </li>
  );
}
```

<!-- FILE: web/src/features/auction/SquadsPage.tsx -->
### `web/src/features/auction/SquadsPage.tsx`
```tsx
import { useState } from 'react';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import {
  ApiError, api,
  type AuctionStateView, type SquadAlreadyRecorded, type SquadMemberView, type SquadPurseEntryView, type SquadView,
} from '../../api';
import { ROLE_LABEL } from './shared';
import { ReplacementDialog } from './ReplacementDialog';
import './auction.css';

/** S20: squads, organizer. Per-team cards, purse history drawer, withdraw / find replacement. LLD §B.6. */
export function SquadsPage() {
  const { tid } = useParams();
  const qc = useQueryClient();
  const auction = useQuery({
    queryKey: ['auction', tid],
    queryFn: () => api<AuctionStateView>(`/api/v1/tournaments/${tid}/auction`),
    placeholderData: keepPreviousData,
  });
  const squads = useQuery({
    queryKey: ['squads', tid],
    queryFn: () => api<SquadView[]>(`/api/v1/tournaments/${tid}/squads`),
    placeholderData: keepPreviousData,
  });
  const [selectedTeam, setSelectedTeam] = useState<string>('ALL');
  const [purseTeam, setPurseTeam] = useState<{ id: string; name: string } | null>(null);
  const [replaceMember, setReplaceMember] = useState<{ id: string; price: number } | null>(null);
  const [withdrawMember, setWithdrawMember] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const finished = auction.data?.status === 'FINISHED';

  function refresh() {
    qc.invalidateQueries({ queryKey: ['squads', tid] });
  }

  async function withdraw(member: SquadMemberView, reason: string, refundAmount: string) {
    setError(null); setNotice(null);
    try {
      const r = await api<SquadAlreadyRecorded>(`/api/v1/tournaments/${tid}/squads/members/${member.memberId}/withdraw`, {
        method: 'POST', body: { reason: reason || null, refundAmount: refundAmount === '' ? null : Number(refundAmount) },
      });
      setNotice(r.alreadyRecorded ? 'Already withdrawn.' : `${member.name} withdrawn.`);
      setWithdrawMember(null);
      refresh();
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    }
  }

  if (!squads.data) return <p className="muted">Loading squads…</p>;

  return (
    <div className="auction-shell">
      {!finished && <div className="alert warn">Withdraw and Find replacement are enabled once the auction finishes.</div>}
      {notice && <p className="tick">✓ {notice}</p>}
      {error && <div className="alert error" role="alert">{error}</div>}

      {squads.data.length > 1 && (
        <div className="row" style={{ gap: '0.4rem', overflowX: 'auto', flexWrap: 'nowrap', scrollbarWidth: 'none', paddingBottom: '0.15rem' }}>
          <button type="button" className={selectedTeam === 'ALL' ? 'sm' : 'secondary sm'} style={{ flexShrink: 0 }} onClick={() => setSelectedTeam('ALL')}>
            All teams ({squads.data.length})
          </button>
          {squads.data.map((t) => (
            <button
              key={t.teamId}
              type="button"
              className={selectedTeam === t.teamId ? 'sm' : 'secondary sm'}
              style={{ flexShrink: 0 }}
              onClick={() => setSelectedTeam(t.teamId)}
            >
              {t.teamName} ({t.members.filter((m) => m.status === 'ACTIVE').length})
            </button>
          ))}
        </div>
      )}

      {squads.data
        .filter((s) => selectedTeam === 'ALL' || s.teamId === selectedTeam)
        .map((s) => {
        const totalAvailable = s.pointsStart + s.topups + s.refunded;
        const pursePct = totalAvailable > 0 ? Math.min(100, Math.round((s.pointsLeft / totalAvailable) * 100)) : 0;
        return (
          <div className="card" key={s.teamId}>
            <div className="squad-card-header">
              <div className="row" style={{ gap: '0.65rem' }}>
                <span className="badge sm" aria-hidden>{s.teamName.charAt(0).toUpperCase()}</span>
                <h2 style={{ margin: 0 }}>{s.teamName}</h2>
              </div>
              <div className="row">
                <a className="button secondary sm" href={`/api/v1/tournaments/${tid}/exports/cards/teams/${s.teamId}.png`}
                   download={`${s.teamName}-squad-card.png`}>Team card</a>
                <button className="secondary sm" onClick={() => setPurseTeam({ id: s.teamId, name: s.teamName })}>Purse history</button>
              </div>
            </div>

            <div className="purse-summary-pills">
              <span className="purse-stat-chip">Start <strong>{s.pointsStart}</strong></span>
              <span className="purse-stat-chip">Top-ups <strong>+{s.topups}</strong></span>
              <span className="purse-stat-chip">Spent <strong>{s.spent}</strong></span>
              <span className="purse-stat-chip">Refunded <strong>+{s.refunded}</strong></span>
              <span className="purse-stat-chip highlight">Left <strong>{s.pointsLeft}</strong></span>
            </div>

            <div className="purse-meter" style={{ marginBottom: '0.85rem' }} aria-hidden>
              <div className="purse-meter-fill" style={{ width: `${pursePct}%` }} />
            </div>

            <ul className="teamlist">
              {s.members.map((m) => (
                <li key={m.memberId}>
                  <div style={{ flex: 1 }}>
                    <div className="row" style={{ gap: '0.45rem' }}>
                      <strong>{m.name}</strong>
                      <span className="role-pill" style={{ margin: 0, padding: '0.15rem 0.6rem', fontSize: '0.75rem' }}>
                        {ROLE_LABEL[m.role] ?? m.role}
                      </span>
                      {m.status === 'WITHDRAWN' && <span className="status-pill bad">Withdrawn</span>}
                    </div>
                    <p className="muted mono-num" style={{ margin: '0.2rem 0 0', fontSize: '0.84rem' }}>
                      {m.price} pts · {m.acquiredVia.toLowerCase()}
                      {m.round != null ? ` · round ${m.round}` : ''}
                    </p>
                  </div>
                  {m.status === 'ACTIVE' && (
                    <div className="row">
                      <a className="button secondary sm"
                         href={`/api/v1/tournaments/${tid}/exports/cards/players/${m.memberId}.png`}
                         download={`${m.name}-card.png`}>
                        Share card
                      </a>
                      <button className="secondary sm" disabled={!finished}
                              onClick={() => setWithdrawMember(withdrawMember === m.memberId ? null : m.memberId)}>
                        Withdraw
                      </button>
                    </div>
                  )}
                  {m.status === 'WITHDRAWN' && (
                    <button className="secondary sm" disabled={!finished} onClick={() => setReplaceMember({ id: m.memberId, price: m.price })}>
                      Find replacement
                    </button>
                  )}
                </li>
              ))}
              {s.members.filter((m) => m.memberId === withdrawMember).map((m) => (
                <WithdrawForm key={m.memberId} member={m} onConfirm={(reason, refund) => withdraw(m, reason, refund)}
                              onCancel={() => setWithdrawMember(null)} />
              ))}
            </ul>
          </div>
        );
      })}

      {purseTeam && <PurseHistoryDrawer tid={tid!} team={purseTeam} onClose={() => setPurseTeam(null)} />}
      {replaceMember && (
        <ReplacementDialog tid={tid!} memberId={replaceMember.id} refundAmount={replaceMember.price}
                           onDone={() => { setReplaceMember(null); refresh(); }} onCancel={() => setReplaceMember(null)} />
      )}
    </div>
  );
}

function WithdrawForm({ member, onConfirm, onCancel }: {
  member: SquadMemberView; onConfirm: (reason: string, refundAmount: string) => void; onCancel: () => void;
}) {
  const [reason, setReason] = useState('');
  const [refundAmount, setRefundAmount] = useState('');
  return (
    <li className="card" style={{ width: '100%', flexDirection: 'column', alignItems: 'stretch', background: 'var(--card-2, #131c31)' }}>
      <p className="muted" style={{ margin: '0 0 0.6rem' }}>Withdraw {member.name}. A different refund amount needs a reason (BR-FEE-02).</p>
      <div className="row">
        <div className="field" style={{ flex: 2, minWidth: 200 }}>
          <label htmlFor={`wd-reason-${member.memberId}`}>Reason</label>
          <input id={`wd-reason-${member.memberId}`} value={reason} onChange={(e) => setReason(e.target.value)}
                 placeholder="Optional unless overriding the refund" />
        </div>
        <div className="field" style={{ minWidth: 160 }}>
          <label htmlFor={`wd-refund-${member.memberId}`}>Refund override (pts)</label>
          <input id={`wd-refund-${member.memberId}`} type="number" min={0} value={refundAmount}
                 onChange={(e) => setRefundAmount(e.target.value)} placeholder="Default amount" />
        </div>
      </div>
      <div className="row">
        <button onClick={() => onConfirm(reason, refundAmount)}>Confirm withdrawal</button>
        <button className="secondary" onClick={onCancel}>Cancel</button>
      </div>
    </li>
  );
}

function PurseHistoryDrawer({ tid, team, onClose }: { tid: string; team: { id: string; name: string }; onClose: () => void }) {
  const q = useQuery({
    queryKey: ['purse-history', tid, team.id],
    queryFn: () => api<SquadPurseEntryView[]>(`/api/v1/tournaments/${tid}/squads/teams/${team.id}/purse-history`),
  });
  return (
    <div className="auction-dialog-backdrop">
      <div className="card auction-dialog-card" role="dialog" aria-label={`${team.name} purse history`}>
        <div className="squad-card-header">
          <h3 style={{ margin: 0 }}>{team.name}: purse history</h3>
          <button className="secondary sm" onClick={onClose}>Close</button>
        </div>
        <div className="table-scroll">
          <table className="data-table">
            <thead>
              <tr>
                <th>Entry</th>
                <th className="num">Points</th>
                <th className="num">Time</th>
              </tr>
            </thead>
            <tbody>
              {(q.data ?? []).map((e, i) => (
                <tr key={i}>
                  <td>{e.kind}</td>
                  <td className="num mono-num" style={{ fontWeight: 700, color: e.points >= 0 ? 'var(--emerald, #10b981)' : 'var(--gold, #fbbf24)' }}>
                    {e.points > 0 ? '+' : ''}{e.points}
                  </td>
                  <td className="num muted" style={{ fontSize: '0.8rem', whiteSpace: 'nowrap' }}>
                    {new Date(e.at).toLocaleString('en-IN')}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
```

<!-- FILE: web/src/features/auction/ViewerAuctionPage.tsx -->
### `web/src/features/auction/ViewerAuctionPage.tsx`
```tsx
import { useState } from 'react';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api, ApiError, type PublicAuctionView, type PublicSquadView } from '../../api';
import { ROLE_LABEL } from '../../shared/labels';
import './auction.css';

const SHORT_ROLE: Record<string, string> = { BATSMAN: 'Bat', BOWLER: 'Bowl', ALL_ROUNDER: 'AR' };

/** S22: viewer auction, phone, public/no-auth. Live-updated via ViewerLayout SSE stream (`public-auction`). */
export function ViewerAuctionPage() {
  const { code } = useParams();
  const query = useQuery({
    queryKey: ['public-auction', code],
    queryFn: () => api<PublicAuctionView>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/auction?afterSeq=0`),
    refetchInterval: 15000,
    staleTime: 10_000,
    placeholderData: keepPreviousData,
  });
  const squadsQ = useQuery({
    queryKey: ['public-squads', code],
    queryFn: () => api<PublicSquadView[]>(`/api/v1/viewer/${encodeURIComponent(code ?? '')}/squads`),
    refetchInterval: 15000,
    staleTime: 30_000,
    placeholderData: keepPreviousData,
  });
  const [selectedTeam, setSelectedTeam] = useState<string | null>(null);
  const data = query.data;
  const error = query.error
    ? (query.error instanceof ApiError ? query.error.message : 'Lost connection to the server. Retrying…')
    : null;

  if (!data) return <p className="muted">Loading auction…</p>;
  if (data.status === 'FINISHED') {
    return (
      <div className="card lot-stage broadcast-stage">
        <span className="broadcast-pill gold" style={{ marginBottom: '0.6rem' }}>Complete</span>
        <h1 style={{ margin: '0.2rem 0' }}>Auction finished</h1>
        <p className="muted" style={{ margin: 0 }}>See the Squads tab for the final rosters.</p>
      </div>
    );
  }
  const lot = data.lot;
  const setProgress = data.setProgress;
  const pct = setProgress && setProgress.total > 0
    ? Math.round(((setProgress.total - setProgress.left) / setProgress.total) * 100)
    : 0;
  const leadingTeamName = lot?.highestBid?.teamName ?? null;

  return (
    <div className="auction-shell">
      <div className="broadcast-kicker">
        <span className="broadcast-pill">
          <span className="live-pulse" aria-hidden />
          Viewing (read-only){error && ` · ${error}`}
        </span>
        <span className="muted" style={{ fontSize: '0.9rem', fontWeight: 600 }}>
          Round {data.round}{setProgress && ` · ${setProgress.left} of ${setProgress.total} left`}
        </span>
      </div>

      {setProgress && (
        <div className="progress-track" aria-hidden>
          <div className="progress-fill" style={{ width: `${pct}%` }} />
        </div>
      )}

      {lot ? (
        <div className="card lot-stage broadcast-stage">
          {lot.photoUrl
            ? <img src={lot.photoUrl} alt="" className="lot-photo sm" />
            : <div className="lot-photo placeholder sm" aria-hidden>{lot.name.charAt(0).toUpperCase()}</div>}
          <h2 className="lot-name" style={{ fontSize: '1.7rem', margin: '0.25rem 0 0.5rem' }}>{lot.name}</h2>
          <div className="lot-pills">
            <span className="role-pill">{ROLE_LABEL[lot.role] ?? lot.role}</span>
            {lot.priceGroup && <span className="role-pill">{lot.priceGroup}</span>}
            <span className="role-pill opening">Opening {lot.openingPrice}</span>
          </div>

          <div className={`bid-ticker${lot.highestBid ? '' : ' empty'}`}>
            <div className="bid-ticker-label">{lot.highestBid ? 'Current Highest Bid' : 'Awaiting Opening Bid'}</div>
            {lot.highestBid ? (
              <>
                <p className="bid-amount" style={{ fontSize: '2.3rem' }}>{lot.highestBid.amount}<span className="unit">pts</span></p>
                <p className="bid-team">{lot.highestBid.teamName}</p>
              </>
            ) : (
              <p className="bid-amount no-bid">No bid yet</p>
            )}
          </div>

          {data.lastBids.length > 0 && (
            <div className="bid-feed">
              <div className="bid-feed-title">Recent Bids</div>
              <ul className="teamlist">
                {data.lastBids.map((b, i) => (
                  <li key={i}>
                    <span className="flex-1">{b.teamName}</span>
                    <span className="bid-feed-pts">{b.amount} pts</span>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      ) : (
        <div className="card lot-stage broadcast-stage">
          <span className="broadcast-pill neutral" style={{ marginBottom: '0.5rem' }}>Standby</span>
          <p className="muted" style={{ margin: 0 }}>Between players.</p>
        </div>
      )}

      <div>
        <h2 style={{ marginTop: '0.4rem' }}>Teams &amp; purchased players</h2>
        <p className="muted" style={{ marginTop: 0, fontSize: '0.85rem' }}>Tap any team card to see its purchased players and buy prices.</p>
        <div className="purse-strip broadcast-strip">
          {data.teams.map((t) => {
            const isLeading = leadingTeamName === t.name;
            const isSelected = (selectedTeam ?? data.teams[0]?.name) === t.name;
            const fillPct = t.squadSize > 0 ? Math.min(100, Math.round((t.filled / t.squadSize) * 100)) : 0;
            return (
              <button
                key={t.name}
                type="button"
                onClick={() => setSelectedTeam(t.name)}
                className={`purse-card broadcast-purse${isLeading ? ' leading' : ''}`}
                style={{
                  textAlign: 'left',
                  cursor: 'pointer',
                  outline: isSelected ? '2px solid var(--emerald, #10b981)' : undefined,
                }}
              >
                <div className="row" style={{ gap: '0.5rem' }}>
                  {t.logoUrl ? <img src={t.logoUrl} alt="" width={32} height={32} className="badge sm" />
                             : <span className="badge sm" aria-hidden>{t.name.charAt(0).toUpperCase()}</span>}
                  <div className="name">{t.name}</div>
                </div>
                <div className="pts">{t.pointsLeft.toLocaleString('en-IN')} pts</div>
                <div className="muted" style={{ fontSize: '0.8rem' }}>{t.filled}/{t.squadSize} players</div>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '0.2rem', marginTop: '0.25rem' }}>
                  {(['BATSMAN', 'BOWLER', 'ALL_ROUNDER'] as const).map((r) => {
                    const c = t.roleCounts[r] ?? 0;
                    const lim = t.roleLimits[r];
                    return (
                      <span key={r} className="muted" style={{ fontSize: '0.68rem', fontFamily: "'JetBrains Mono', ui-monospace, monospace" }}>
                        {SHORT_ROLE[r]} {c}/{lim ? lim.min : '–'}
                      </span>
                    );
                  })}
                </div>
                <div className="purse-meter" aria-hidden>
                  <div className="purse-meter-fill" style={{ width: `${fillPct}%` }} />
                </div>
              </button>
            );
          })}
        </div>

        {(() => {
          const teamName = selectedTeam ?? data.teams[0]?.name;
          const sq = (squadsQ.data ?? []).find((s) => s.teamName === teamName);
          const activeMembers = (sq?.members ?? []).filter((m) => m.status === 'ACTIVE');
          if (!teamName) return null;
          return (
            <div className="card" style={{ marginTop: '0.75rem' }}>
              <div className="row spread" style={{ marginBottom: '0.5rem' }}>
                <strong>{teamName} — Purchased players</strong>
                <span className="status-pill ok">{activeMembers.length} bought</span>
              </div>
              {activeMembers.length === 0 ? (
                <p className="muted" style={{ margin: 0, fontSize: '0.9rem' }}>No players purchased yet.</p>
              ) : (
                <ul className="teamlist">
                  {activeMembers.map((m, i) => (
                    <li key={`${m.name}-${i}`} style={{ padding: '0.45rem 0.6rem' }}>
                      <span className="flex-1" style={{ fontWeight: 600 }}>{m.name}</span>
                      <span className="role-pill" style={{ marginRight: '0.4rem' }}>{ROLE_LABEL[m.role] ?? m.role}</span>
                      <span className="mono-num" style={{ color: 'var(--emerald, #10b981)', fontWeight: 700 }}>
                        {m.price.toLocaleString('en-IN')} pts
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          );
        })()}
      </div>
    </div>
  );
}
```

<!-- FILE: web/src/features/auction/auction.css -->
### `web/src/features/auction/auction.css`
```css
/* Stadium Broadcast Dark — Auction & Squads styles */

.auction-shell {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.broadcast-kicker {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  padding: 0.65rem 1rem;
  border-radius: 12px;
  background: var(--card, #0c1220);
  border: 1px solid var(--line, rgba(148, 163, 184, 0.14));
}

.broadcast-kicker-center {
  justify-content: center;
}

.broadcast-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  padding: 0.25rem 0.7rem;
  border-radius: 999px;
  font-size: 0.75rem;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  background: rgba(16, 185, 129, 0.14);
  color: var(--emerald, #10b981);
  border: 1px solid rgba(16, 185, 129, 0.35);
}

.broadcast-pill.gold {
  background: rgba(245, 158, 11, 0.14);
  color: var(--gold, #fbbf24);
  border-color: rgba(245, 158, 11, 0.35);
}

.broadcast-pill.neutral {
  background: var(--card-2, #131c31);
  color: var(--muted, #94a3b8);
  border-color: var(--line, rgba(148, 163, 184, 0.14));
}

.live-pulse {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--green-2, #22c55e);
  box-shadow: 0 0 0 0 rgba(34, 197, 94, 0.65);
  animation: auction-pulse 1.8s infinite;
}

@keyframes auction-pulse {
  0% { box-shadow: 0 0 0 0 rgba(34, 197, 94, 0.65); }
  70% { box-shadow: 0 0 0 8px rgba(34, 197, 94, 0); }
  100% { box-shadow: 0 0 0 0 rgba(34, 197, 94, 0); }
}

.progress-track {
  width: 100%;
  height: 6px;
  border-radius: 999px;
  background: var(--card-2, #131c31);
  overflow: hidden;
  border: 1px solid rgba(148, 163, 184, 0.1);
}

.progress-fill {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, var(--green, #168657), var(--green-2, #43c889), var(--gold, #f0c467));
  transition: width 300ms ease;
}

/* Dramatic Stadium Floodlight Stage */
.lot-stage.broadcast-stage {
  position: relative;
  overflow: hidden;
  background:
    radial-gradient(100% 120% at 50% -25%, rgba(67, 200, 137, 0.16) 0%, transparent 66%),
    var(--card, #101c18);
  border: 1px solid var(--line-strong, rgba(69, 190, 131, 0.34));
  box-shadow: var(--surface-shadow, 0 8px 24px rgba(0, 0, 0, 0.22));
  padding: 2rem 1.5rem;
}

.lot-stage.broadcast-stage.big-screen {
  padding: 2.5rem 2rem;
}

.lot-stage.broadcast-stage .lot-name {
  font-family: 'Barlow Condensed', 'Inter', system-ui, sans-serif;
  font-size: clamp(2rem, 4vw, 3.2rem);
  font-weight: 800;
  letter-spacing: 0.02em;
  text-transform: uppercase;
  line-height: 1.05;
  margin: 0.4rem 0 0.7rem;
}

.lot-stage.broadcast-stage .lot-photo {
  border-width: 3px;
  border-color: var(--emerald, #10b981);
  box-shadow: 0 0 0 6px rgba(16, 185, 129, 0.2), 0 14px 32px rgba(0, 0, 0, 0.6);
}

.lot-stage.broadcast-stage.big-screen .lot-photo {
  width: 176px;
  height: 176px;
  border-radius: 22px;
}

@media (max-width: 720px) {
  .lot-stage.broadcast-stage { padding: 1.25rem 0.9rem; }
  .lot-stage.broadcast-stage.big-screen { padding: 1.5rem 1rem; }
  .lot-stage.broadcast-stage.big-screen .lot-photo { width: 112px; height: 112px; }
  .lot-stage.broadcast-stage .bid-ticker { padding: 0.8rem 0.9rem; }
  .auction-banner.broadcast-banner { font-size: clamp(1.2rem, 6vw, 1.75rem); padding: 0.75rem; }
  .broadcast-kicker { padding: 0.55rem 0.7rem; }
}

.lot-stage.broadcast-stage.big-screen .lot-photo.placeholder {
  font-size: 3.4rem;
}

.lot-pills {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 0.45rem;
  margin-bottom: 1.1rem;
}

.role-pill.opening {
  color: var(--gold, #fbbf24);
  border-color: rgba(245, 158, 11, 0.35);
  background: rgba(245, 158, 11, 0.1);
}

.bid-ticker {
  margin: 0.6rem auto 0;
  max-width: 520px;
  padding: 1rem 1.4rem;
  border-radius: 16px;
  background: linear-gradient(180deg, rgba(19, 28, 49, 0.92), rgba(12, 18, 32, 0.96));
  border: 1px solid rgba(251, 191, 36, 0.3);
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.45);
}

.bid-ticker.empty {
  border-color: var(--line, rgba(148, 163, 184, 0.14));
}

.bid-ticker-label {
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--gold, #fbbf24);
  margin-bottom: 0.2rem;
}

.bid-ticker.empty .bid-ticker-label {
  color: var(--muted, #94a3b8);
}

.bid-ticker .bid-amount {
  font-family: 'Barlow Condensed', 'JetBrains Mono', monospace;
  font-variant-numeric: tabular-nums;
  font-size: clamp(2.6rem, 5vw, 4.2rem);
  color: var(--gold, #fbbf24);
  margin: 0.15rem 0;
  text-shadow: 0 2px 18px rgba(251, 191, 36, 0.25);
}

.lot-stage.broadcast-stage.big-screen .bid-ticker .bid-amount {
  font-size: clamp(3.4rem, 6vw, 5.2rem);
}

.bid-ticker .bid-amount.no-bid {
  font-size: 1.5rem;
  color: var(--muted, #94a3b8);
  text-shadow: none;
}

.bid-ticker .bid-team {
  font-size: 1.25rem;
  font-weight: 800;
  color: var(--ink, #f8fafc);
  letter-spacing: 0.01em;
  margin: 0.25rem 0 0;
}

/* Broadcast Banner */
.auction-banner.broadcast-banner {
  background: linear-gradient(90deg, var(--emerald, #10b981), var(--gold, #fbbf24));
  color: #04101f;
  font-family: 'Barlow Condensed', 'Inter', sans-serif;
  font-size: 1.9rem;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  box-shadow: 0 0 0 4px rgba(16, 185, 129, 0.25), 0 12px 30px rgba(0, 0, 0, 0.45);
}

.auction-banner.broadcast-banner.amber {
  background: linear-gradient(90deg, #f59e0b, #fbbf24);
  box-shadow: 0 0 0 4px rgba(245, 158, 11, 0.25), 0 12px 30px rgba(0, 0, 0, 0.45);
}

/* Purse Strip & Cards */
.purse-strip.broadcast-strip {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(165px, 1fr));
  gap: 0.75rem;
  overflow-x: visible;
  margin-top: 1.1rem;
}

.purse-card.broadcast-purse {
  min-width: 0;
  background: var(--card, #0c1220);
  border: 1px solid var(--line, rgba(148, 163, 184, 0.16));
  border-radius: 14px;
  padding: 0.85rem 0.95rem;
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
}

.purse-card.broadcast-purse.leading {
  border-color: var(--gold, #fbbf24);
  background: linear-gradient(180deg, rgba(245, 158, 11, 0.12), var(--card, #0c1220));
  box-shadow: 0 0 0 1px rgba(251, 191, 36, 0.35);
}

.purse-card.broadcast-purse .pts {
  font-family: 'JetBrains Mono', monospace;
  font-variant-numeric: tabular-nums;
  font-size: 1.2rem;
  color: var(--emerald, #10b981);
}

.purse-card.broadcast-purse.leading .pts {
  color: var(--gold, #fbbf24);
}

.purse-meter {
  width: 100%;
  height: 5px;
  border-radius: 999px;
  background: var(--card-2, #131c31);
  overflow: hidden;
  margin-top: 0.15rem;
}

.purse-meter-fill {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, var(--green, #16a34a), var(--emerald, #10b981));
  transition: width 250ms ease;
}

/* Recent Bid Feed (ViewerAuctionPage) */
.bid-feed {
  margin-top: 1rem;
  text-align: left;
  background: rgba(6, 9, 19, 0.55);
  border: 1px solid var(--line, rgba(148, 163, 184, 0.14));
  border-radius: 12px;
  padding: 0.6rem 0.9rem;
}

.bid-feed-title {
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: var(--muted, #94a3b8);
  margin-bottom: 0.35rem;
}

.bid-feed .teamlist li {
  padding: 0.4rem 0;
  font-size: 0.92rem;
}

.bid-feed .bid-feed-pts {
  font-family: 'JetBrains Mono', monospace;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  color: var(--gold, #fbbf24);
}

/* Match Big Screen */
.match-score-hero {
  font-family: 'Barlow Condensed', 'Inter', sans-serif;
  font-variant-numeric: tabular-nums;
  font-size: clamp(3.6rem, 7vw, 5.8rem);
  font-weight: 800;
  color: var(--ink, #f8fafc);
  line-height: 1;
  margin: 0.35rem 0;
}

.match-score-hero .unit {
  font-family: 'JetBrains Mono', monospace;
  font-size: clamp(1.2rem, 2.2vw, 1.9rem);
  color: var(--emerald, #10b981);
  margin-left: 0.6rem;
}

.match-chase-bar {
  display: inline-flex;
  align-items: center;
  gap: 0.6rem;
  padding: 0.45rem 1rem;
  border-radius: 999px;
  background: rgba(245, 158, 11, 0.14);
  border: 1px solid rgba(245, 158, 11, 0.35);
  color: var(--gold, #fbbf24);
  font-size: 1.25rem;
  font-weight: 700;
  margin-top: 0.5rem;
}

.match-player-card {
  background: var(--card, #0c1220);
  border: 1px solid var(--line, rgba(148, 163, 184, 0.18));
  border-radius: 16px;
  padding: 1.25rem 1.4rem;
}

.match-player-label {
  font-size: 0.78rem;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--muted, #94a3b8);
  margin-bottom: 0.5rem;
}

/* Organizer Control Shell */
.control-header-card {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  padding: 0.9rem 1.1rem;
  background: var(--card, #0c1220);
  border: 1px solid var(--line, rgba(148, 163, 184, 0.16));
  border-radius: 14px;
  margin-bottom: 0.9rem;
}

.tap-team {
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.45);
  border: 1px solid rgba(148, 163, 184, 0.25);
}

.tap-team .lot-stage {
  background:
    radial-gradient(90% 110% at 50% -15%, rgba(16, 185, 129, 0.18) 0%, transparent 60%),
    var(--bg, #060913);
  border-color: rgba(56, 189, 248, 0.22);
  padding: 1.1rem;
}

.tap-team .tap-tile:not(:disabled):hover {
  box-shadow: 0 6px 18px rgba(16, 185, 129, 0.2);
  border-color: rgba(16, 185, 129, 0.55);
  transform: translateY(-1px);
}

/* Filter Bar & Tables / Lists */
.filter-bar {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 0.75rem;
  margin-bottom: 1rem;
}

.mono-num {
  font-family: 'JetBrains Mono', monospace;
  font-variant-numeric: tabular-nums;
}

/* Squads & Dialog Backdrop */
.squad-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 0.75rem;
  flex-wrap: wrap;
  padding-bottom: 0.75rem;
  border-bottom: 1px solid var(--line, rgba(148, 163, 184, 0.14));
  margin-bottom: 0.75rem;
}

.purse-summary-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 0.45rem;
  margin-bottom: 0.75rem;
}

.purse-stat-chip {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.25rem 0.65rem;
  border-radius: 8px;
  background: var(--card-2, #131c31);
  border: 1px solid var(--line, rgba(148, 163, 184, 0.14));
  font-size: 0.82rem;
  color: var(--muted, #94a3b8);
}

.purse-stat-chip strong {
  color: var(--ink, #f8fafc);
  font-family: 'JetBrains Mono', monospace;
  font-variant-numeric: tabular-nums;
}

.purse-stat-chip.highlight {
  border-color: rgba(16, 185, 129, 0.35);
  background: rgba(16, 185, 129, 0.1);
}

.purse-stat-chip.highlight strong {
  color: var(--emerald, #10b981);
}

.auction-dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  background: rgba(2, 6, 23, 0.78);
  backdrop-filter: blur(6px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 1rem;
}

.auction-dialog-card {
  width: 100%;
  max-width: 580px;
  max-height: 85vh;
  overflow-y: auto;
  background: var(--card, #0c1220);
  border: 1px solid rgba(148, 163, 184, 0.25);
  box-shadow: 0 24px 60px rgba(0, 0, 0, 0.7);
}

@media (max-width: 640px) {
  .auction-shell {
    gap: 0.7rem;
  }

  .broadcast-kicker {
    padding: 0.5rem 0.7rem;
    gap: 0.45rem;
  }

  .lot-stage.broadcast-stage {
    padding: 1.1rem 0.9rem;
  }

  .lot-stage.broadcast-stage .lot-name {
    font-size: 1.55rem;
    margin: 0.3rem 0 0.45rem;
  }

  .bid-ticker {
    padding: 0.7rem 0.85rem;
  }

  .match-score-hero { font-size: clamp(2.45rem, 13vw, 3.6rem); }
  .match-score-hero .unit { font-size: clamp(0.9rem, 4vw, 1.2rem); margin-left: 0.25rem; }

  .purse-strip.broadcast-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0.5rem;
    margin-top: 0.65rem;
  }

  .purse-card.broadcast-purse {
    padding: 0.6rem 0.7rem;
  }

  .auction-dialog-backdrop {
    padding: 0.65rem;
    align-items: flex-end;
  }

  .auction-dialog-card {
    max-height: 88vh;
    border-radius: 16px;
  }
}
```

<!-- FILE: web/src/features/auction/shared.test.ts -->
### `web/src/features/auction/shared.test.ts`
```ts
import { describe, expect, it } from 'vitest';
import { bannerText, setProgressText } from './shared';

describe('big screen text', () => {
  it('AC_DSP_01_setProgressText', () => {
    expect(setProgressText(1, { role: 'BOWLER', left: 9, total: 16 })).toBe('Round 1 · Bowlers · 9 of 16 left');
  });
  it('AC_DSP_02_soldAndUndoBanners', () => {
    expect(bannerText({ type: 'SOLD', teamName: 'Kings', amount: 950 })).toBe('Sold – Kings – 950');
    expect(bannerText({ type: 'BID_UNDONE', teamName: 'Kings', amount: 950 })).toBe('Bid undone');
  });
  it('AC_DSP_04_automaticSaleBanner', () => {
    expect(bannerText({ type: 'AUTOMATIC_SALE', teamName: 'Titans', amount: 500 })).toBe('Automatic sale – Titans – 500');
  });
});
```

<!-- FILE: web/src/features/auction/shared.ts -->
### `web/src/features/auction/shared.ts`
```ts
import { useEffect, useRef, useState } from 'react';

/** Shared bits for the module-3 screens (S18-S23), LLD §B.6. */

export const ROLE_LABEL: Record<string, string> = { BATSMAN: 'Batsman', BOWLER: 'Bowler', ALL_ROUNDER: 'All-rounder' };

export const EVENT_LABEL: Record<string, string> = {
  AUCTION_STARTED: 'Auction started', SET_DRAWN: 'Set drawn', PLAYER_DRAWN: 'Player drawn', BID: 'Bid',
  BID_BLOCKED: 'Bid blocked', BID_UNDONE: 'Bid undone', SOLD: 'Sold', UNSOLD: 'Unsold', PENDING: 'Pending',
  AUTOMATIC_SALE: 'Automatic sale', RANDOM_DRAW: 'Random draw', TOPUP: 'Top-up', ROUND_2_STARTED: 'Round 2 started',
  AUCTION_FINISHED: 'Auction finished', PLAYER_WITHDRAWN: 'Player withdrawn', REPLACEMENT: 'Replacement',
};

/** Banner-worthy public event types for the big screen (BR-DSP-02). */
export const BANNER_TYPES = new Set(['SOLD', 'UNSOLD', 'AUTOMATIC_SALE', 'BID_UNDONE', 'TOPUP']);

/** Short tile reason for `AuctionTeamView.blockedCode` (BR-AUC-04/AC-AUC-05), for the "tap a team" screen. */
export const BLOCKED_LABEL: Record<string, string> = {
  TEAM_FULL: 'Squad full', ROLE_MAXIMUM: 'Role limit reached', PURSE_EXCEEDED: 'Insufficient purse',
};

/**
 * Polls a GET endpoint every `intervalMs` using `afterSeq` for incremental fetches (LLD §B.5, P-41: polling
 * now, upgrade to SSE later). `data` is the latest snapshot; `newEvents` is only the events that arrived on
 * the most recent tick (seq > the previous afterSeq), for one-shot banners. Used by the public/viewer screens
 * only (S22, S23); organizer screens refresh on action instead.
 */
export function usePolling<T extends { latestSeq: number; events?: E[] }, E>(
  fetcher: (afterSeq: number) => Promise<T>, intervalMs = 2000,
) {
  const [data, setData] = useState<T | null>(null);
  const [newEvents, setNewEvents] = useState<E[]>([]);
  const [error, setError] = useState<string | null>(null);
  const seqRef = useRef(0);

  useEffect(() => {
    let cancelled = false;
    async function tick() {
      try {
        const firstFetch = seqRef.current === 0;
        const r = await fetcher(seqRef.current);
        if (cancelled) return;
        seqRef.current = r.latestSeq;
        setError(null);
        setData(r);
        setNewEvents(firstFetch ? [] : (r.events ?? []));
      } catch {
        if (!cancelled) setError('Lost connection to the server. Retrying…');
      }
    }
    tick();
    const id = setInterval(tick, intervalMs);
    return () => { cancelled = true; clearInterval(id); };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return { data, newEvents, error };
}

const ROLE_PLURAL: Record<string, string> = { BATSMAN: 'Batsmen', BOWLER: 'Bowlers', ALL_ROUNDER: 'All-rounders' };

/** AC-DSP-01: "Round 1 · Bowlers · 9 of 16 left". */
export function setProgressText(round: number, sp?: { role?: string | null; left: number; total: number } | null): string {
  if (!sp) return `Round ${round}`;
  return `Round ${round} · ${sp.role ? (ROLE_PLURAL[sp.role] ?? sp.role) : 'Set'} · ${sp.left} of ${sp.total} left`;
}

/** AC-DSP-02/04: banner text, e.g. "Sold – Kings – 950", "Automatic sale – Titans – 500", "Bid undone". */
export function bannerText(e: { type: string; teamName?: string | null; applicantName?: string | null; amount?: number | null }): string {
  const parts = (label: string, ...rest: (string | number | null | undefined)[]) =>
    [label, ...rest.filter((x) => x !== null && x !== undefined && x !== '')].join(' – ');
  switch (e.type) {
    case 'SOLD': return parts('Sold', e.teamName, e.amount);
    case 'AUTOMATIC_SALE': return parts('Automatic sale', e.teamName, e.amount);
    case 'BID_UNDONE': return 'Bid undone';
    case 'UNSOLD': return parts('Unsold', e.applicantName);
    case 'TOPUP': return parts('Top-up activated', e.teamName);
    default: return EVENT_LABEL[e.type] ?? e.type;
  }
}
```
